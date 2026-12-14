/**
 * Exotel click-to-call for Atharva CRM.
 *
 * exotelCall  – called from the app. Exotel rings the telecaller's own mobile first, then the
 *               customer, showing the company ExoPhone. The customer's number never reaches the phone.
 * exotelStatus – Exotel calls this when the call ends; duration and recording link are saved
 *               to exotelCalls/{CallSid}, which the app is listening to.
 *
 * Secrets (set once with: firebase functions:secrets:set NAME):
 *   EXOTEL_SID, EXOTEL_KEY, EXOTEL_TOKEN
 * Plain settings live in Firestore settings/exotel: { subdomain: "api.exotel.com", exophone: "080XXXXXXXX" }
 */
const { onCall, onRequest, HttpsError } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const admin = require("firebase-admin");

admin.initializeApp();
const db = admin.firestore();

const EXOTEL_SID = defineSecret("EXOTEL_SID");
const EXOTEL_KEY = defineSecret("EXOTEL_KEY");
const EXOTEL_TOKEN = defineSecret("EXOTEL_TOKEN");

const REGION = "asia-south1";
const ADMIN_EMAIL = "atharvafinvisor@gmail.com";
const ROLES_OK = ["Admin", "Team Leader", "Telecaller", "Sub-DSA"];
const mob10 = (s) => String(s || "").replace(/\D/g, "").slice(-10);

exports.exotelCall = onCall(
  { region: REGION, secrets: [EXOTEL_SID, EXOTEL_KEY, EXOTEL_TOKEN] },
  async (req) => {
    if (!req.auth) throw new HttpsError("unauthenticated", "Please log in again");
    const uid = req.auth.uid;
    const leadId = String((req.data && req.data.leadId) || "");
    if (!leadId) throw new HttpsError("invalid-argument", "Lead missing");

    const [userSnap, leadSnap, cfgSnap] = await Promise.all([
      db.doc(`users/${uid}`).get(),
      db.doc(`leads/${leadId}`).get(),
      db.doc("settings/exotel").get(),
    ]);
    const user = userSnap.data() || {};
    const owner = req.auth.token.email === ADMIN_EMAIL && req.auth.token.email_verified;
    if (!owner && (user.active === false || !ROLES_OK.includes(user.role)))
      throw new HttpsError("permission-denied", "Your account is not approved");
    if (!leadSnap.exists) throw new HttpsError("not-found", "Lead not found");
    const lead = leadSnap.data();
    const isAdmin = owner || ["Admin", "Team Leader"].includes(user.role);
    if (!isAdmin && lead.assignedTo !== uid) throw new HttpsError("permission-denied", "This lead is not yours");

    const agent = mob10(user.mobile);
    if (agent.length !== 10) throw new HttpsError("failed-precondition", "Add your mobile number in My profile first");
    const customer = mob10(lead.mobile);
    if (customer.length !== 10) throw new HttpsError("failed-precondition", "Customer mobile number is not valid");

    const cfg = cfgSnap.data() || {};
    const subdomain = cfg.subdomain || "api.exotel.com";
    const exophone = String(cfg.exophone || "");
    if (!exophone) throw new HttpsError("failed-precondition", "ExoPhone not set in settings/exotel");

    const sid = EXOTEL_SID.value();
    const statusUrl = `https://${REGION}-${process.env.GCLOUD_PROJECT}.cloudfunctions.net/exotelStatus`;
    const body = new URLSearchParams({
      From: "0" + agent,
      To: "0" + customer,
      CallerId: exophone,
      Record: "true",
      StatusCallback: statusUrl,
      "StatusCallbackEvents[0]": "terminal",
      CustomField: `${leadId}|${uid}`,
    });
    const auth = Buffer.from(`${EXOTEL_KEY.value()}:${EXOTEL_TOKEN.value()}`).toString("base64");
    const r = await fetch(`https://${subdomain}/v1/Accounts/${sid}/Calls/connect.json`, {
      method: "POST",
      headers: { Authorization: `Basic ${auth}`, "Content-Type": "application/x-www-form-urlencoded" },
      body,
    });
    const j = await r.json().catch(() => ({}));
    const callSid = j && j.Call && j.Call.Sid;
    if (!r.ok || !callSid) {
      const msg = (j && j.RestException && j.RestException.Message) || `Exotel error ${r.status}`;
      throw new HttpsError("internal", msg);
    }
    await db.doc(`exotelCalls/${callSid}`).set({
      uid, leadId, status: "queued", startedAt: Date.now(),
    });
    return { callSid };
  }
);

exports.exotelStatus = onRequest({ region: REGION }, async (req, res) => {
  const b = Object.assign({}, req.query || {}, req.body || {});
  const callSid = String(b.CallSid || "");
  if (!callSid) { res.status(400).send("CallSid missing"); return; }
  const ref = db.doc(`exotelCalls/${callSid}`);
  const snap = await ref.get();
  if (!snap.exists) { res.status(404).send("unknown call"); return; } // only calls we started
  const dur = parseInt(b.ConversationDuration || b.DialCallDuration || "0", 10) || 0;
  await ref.set({
    status: String(b.Status || b.CallStatus || "completed"),
    durationSec: dur,
    recordingUrl: String(b.RecordingUrl || ""),
    endedAt: Date.now(),
  }, { merge: true });
  res.status(200).send("ok");
});
