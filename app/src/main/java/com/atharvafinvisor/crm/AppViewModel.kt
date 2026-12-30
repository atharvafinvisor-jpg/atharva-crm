package com.atharvafinvisor.crm

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.AggregateSource
import android.graphics.Bitmap
import kotlin.math.roundToLong
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class CallForm(
    val connected: Boolean,
    val disp: String,
    val interest: String,
    val followUp: String,
    val followUpTime: String,
    val remark: String,
    val durationSec: Long,
    val recLink: String,
    val stageOverride: String,
    val product: String = ""
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val regs = mutableListOf<ListenerRegistration>()
    private var listeningFor: String? = "-"

    var uid by mutableStateOf(auth.currentUser?.uid)
        private set
    var email by mutableStateOf(auth.currentUser?.email ?: "")
        private set
    var profile by mutableStateOf<Map<String, Any?>?>(null)
        private set
    var profileLoaded by mutableStateOf(false)
        private set
    var leads by mutableStateOf<List<Lead>>(emptyList())
    private var appInfoSent = false
        private set
    var leadsLoaded by mutableStateOf(false)
        private set
    var todayCalls by mutableStateOf<List<Map<String, Any?>>>(emptyList())
        private set

    var openLeadId by mutableStateOf<String?>(null)
    var outcome by mutableStateOf<Outcome?>(null)
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var autoDial by mutableStateOf(false)
    var nextCall by mutableStateOf<Lead?>(null)
    var checkingCall by mutableStateOf(false)

    // ---- Admin: team view ----
    data class Member(val id: String, val name: String, val role: String, val mobile: String, val active: Boolean)
    var showTeam by mutableStateOf(false)
    var showAdminWeb by mutableStateOf(false)

    // ---- Attendance ----
    var showAttendance by mutableStateOf(false)
    var showProfile by mutableStateOf(false)
    var showSlips by mutableStateOf(false)
    var mySlips by mutableStateOf<List<Map<String, Any?>>?>(null)
        private set
    fun loadSlips() {
        val u = uid ?: return
        mySlips = null
        viewModelScope.launch {
            mySlips = try {
                db.collection("salarySlips").whereEqualTo("uid", u).get().await().documents
                    .mapNotNull { it.data }.sortedByDescending { (it["month"] as? String) ?: "" }
            } catch (e: Exception) { message = "Salary slips not loaded: " + e.localizedMessage; emptyList() }
        }
    }

    // After a call ends, the telecaller may see that customer's full number (and WhatsApp) for 3 minutes.
    var revealLead by mutableStateOf<String?>(null)
        private set
    var revealUntil by mutableStateOf(0L)
        private set
    // Admin switches (settings/app): hide customer numbers from telecallers, and clear them from the phone's call log.
    var maskNumbers by mutableStateOf(true)
        private set
    var clearCallLog by mutableStateOf(true)
        private set
    var useExotel by mutableStateOf(false)
        private set
    // Google Apps Script web app that saves recordings to the company Google Drive (settings/app.driveUrl).
    private var driveUrl: String = ""
    var exotelState by mutableStateOf<String?>(null)
        private set
    private var exotelReg: ListenerRegistration? = null
    fun setAppFlag(key: String, value: Boolean) = viewModelScope.launch {
        if (!isAdmin) return@launch
        try {
            db.collection("settings").document("app").set(mapOf(key to value), SetOptions.merge()).await()
            message = "Setting saved for all telecallers"
        } catch (e: Exception) { message = "Setting not saved: " + e.localizedMessage }
    }
    fun canSeeNumber(l: Lead): Boolean = isAdmin || !maskNumbers || (l.id == revealLead && System.currentTimeMillis() < revealUntil)
    var offices by mutableStateOf(Attend.DEFAULT_OFFICES)
        private set
    var myAtt by mutableStateOf<Map<String, Any?>?>(null)
        private set
    var myAttHistory by mutableStateOf<List<Map<String, Any?>>>(emptyList())
        private set
    var attBusy by mutableStateOf(false)
        private set
    var team by mutableStateOf<List<Member>>(emptyList())
        private set
    var teamCalls by mutableStateOf<Map<String, List<Map<String, Any?>>>>(emptyMap())
        private set
    var leadCounts by mutableStateOf<Map<String, Long>>(emptyMap())
        private set
    var countsLoading by mutableStateOf(false)
        private set
    private val teamRegs = mutableListOf<ListenerRegistration>()
    private var teamDay = ""

    val name: String get() = (profile?.get("name") as? String).orEmpty().ifEmpty { email }
    val role: String get() = (profile?.get("role") as? String).orEmpty()
    val approved: Boolean
        get() = isOwnerEmail || (role in C.APPROVED_ROLES && profile?.get("active") != false)
    val isAdmin: Boolean get() = isOwnerEmail || (approved && role in C.ADMIN_ROLES)
    /** Sub-DSA, RSM, ASM, Operation Head, Sales Manager, Team Leader, Partner: manage their own team. */
    val isManager: Boolean get() = !isAdmin && approved && role in C.MGR_ROLES
    var ownerVerified by mutableStateOf(false)
        private set
    private val isOwnerEmail get() = ownerVerified && email.equals(BuildConfig.ADMIN_EMAIL, ignoreCase = true)

    init {
        auth.addAuthStateListener { a ->
            val u = a.currentUser?.uid
            uid = u
            email = a.currentUser?.email ?: ""
            if (u != listeningFor) listen(u)
        }
    }

    private fun listen(u: String?) {
        listeningFor = u
        regs.forEach { it.remove() }
        regs.clear()
        teamRegs.forEach { it.remove() }; teamRegs.clear(); teamDay = ""
        showTeam = false; showAdminWeb = false; showAttendance = false; showProfile = false; showSlips = false; mySlips = null; myAtt = null; myAttHistory = emptyList(); team = emptyList(); teamCalls = emptyMap(); leadCounts = emptyMap()
        profile = null; profileLoaded = false; leads = emptyList(); leadsLoaded = false; todayCalls = emptyList()
        if (u == null) return
        ownerVerified = false
        if (email.equals(BuildConfig.ADMIN_EMAIL, ignoreCase = true)) viewModelScope.launch {
            try {
                auth.currentUser?.reload()?.await()
                auth.currentUser?.getIdToken(true)?.await()
                ownerVerified = auth.currentUser?.isEmailVerified == true
                if (ownerVerified && regs.size == 1) listenWork(u)
            } catch (_: Exception) { }
        }
        regs += db.collection("users").document(u).addSnapshotListener { s, e ->
            if (e == null) {
                profile = s?.data
                profileLoaded = true
                if (approved && regs.size == 1) listenWork(u)
            } else {
                profileLoaded = true
                message = "Profile did not load: " + e.localizedMessage
            }
        }
    }

    private fun listenWork(u: String) {
        regs += db.collection("leads").whereEqualTo("assignedTo", u).addSnapshotListener { s, e ->
            if (e != null) { message = "Leads did not load: " + e.localizedMessage; return@addSnapshotListener }
            leads = s?.documents?.map { Lead(it.id, it.data ?: emptyMap()) } ?: emptyList()
            leadsLoaded = true
            syncWa()
        }
        regs += db.collection("settings").document("app").addSnapshotListener { s, e ->
            if (e != null) return@addSnapshotListener
            maskNumbers = s?.getBoolean("maskNumbers") ?: true
            clearCallLog = s?.getBoolean("clearCallLog") ?: true
            useExotel = s?.getBoolean("exotel") ?: false
            driveUrl = s?.getString("driveUrl").orEmpty()
            recAutoClean = s?.getBoolean("recAutoClean") ?: true
            recDropNotInt = s?.getBoolean("recDropNotInt") ?: true
        }
        regs += db.collection("settings").document("offices").addSnapshotListener { s, e ->
            if (e != null) return@addSnapshotListener
            @Suppress("UNCHECKED_CAST")
            val list = (s?.get("list") as? List<*>)?.mapNotNull { it as? Map<String, Any?> }?.mapNotNull {
                val lat = (it["lat"] as? Number)?.toDouble() ?: return@mapNotNull null
                val lng = (it["lng"] as? Number)?.toDouble() ?: return@mapNotNull null
                Office(it["name"] as? String ?: "Office", lat, lng, (it["radius"] as? Number)?.toDouble() ?: 300.0)
            }
            offices = if (list.isNullOrEmpty()) Attend.DEFAULT_OFFICES else list
        }
        regs += db.collection("attendance").document(C.today() + "__" + u).addSnapshotListener { s, e ->
            if (e == null) myAtt = s?.data
        }
        regs += db.collection("attendance").whereEqualTo("uid", u).addSnapshotListener { s, e ->
            if (e == null) myAttHistory = s?.documents?.mapNotNull { it.data }
                ?.sortedByDescending { it["date"] as? String ?: "" }?.take(31) ?: emptyList()
        }
        regs += db.collection("waresp").whereEqualTo("agent", u).whereEqualTo("synced", false).addSnapshotListener { s, e ->
            if (e != null) return@addSnapshotListener
            waPending = s?.documents?.filter { it.getString("ans") in setOf("yes", "no") }
                ?.map { it.id to (it.data ?: emptyMap()) } ?: emptyList()
            syncWa()
        }
        regs += db.collection("calllog").document(C.today() + "__" + u).addSnapshotListener { s, e ->
            if (e != null) return@addSnapshotListener
            @Suppress("UNCHECKED_CAST")
            todayCalls = (s?.get("entries") as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()
        }
    }

    fun login(em: String, pass: String) = viewModelScope.launch {
        if (em.isBlank() || pass.isBlank()) { message = "Enter email and password"; return@launch }
        busy = true
        try { auth.signInWithEmailAndPassword(cleanEmail(em), pass).await() }
        catch (e: Exception) { message = "Login failed: " + e.localizedMessage }
        busy = false
    }

    fun resetPassword(em: String) = viewModelScope.launch {
        if (em.isBlank() || !em.contains("@")) { message = "Enter your email first, then tap Forgot password"; return@launch }
        busy = true
        try {
            auth.sendPasswordResetEmail(cleanEmail(em)).await()
            message = "Password reset email sent to ${cleanEmail(em)}. Check inbox and spam."
        } catch (e: Exception) { message = "Could not send reset email: " + e.localizedMessage }
        busy = false
    }

    fun register(nm: String, mobile: String, em: String, pass: String) = viewModelScope.launch {
        if (nm.isBlank() || em.isBlank() || pass.length < 6) {
            message = "Enter name, email and a password of at least 6 characters"; return@launch
        }
        busy = true
        try {
            val res = auth.createUserWithEmailAndPassword(cleanEmail(em), pass).await()
            val u = res.user?.uid ?: throw IllegalStateException("no user")
            db.collection("users").document(u).set(
                mapOf(
                    "name" to nm.trim(), "mobile" to mobile.filter { it.isDigit() }.takeLast(10),
                    "email" to cleanEmail(em), "role" to "pending",
                    "active" to true, "createdAt" to System.currentTimeMillis(), "tl" to ""
                )
            ).await()
            try { res.user?.sendEmailVerification()?.await() } catch (_: Exception) { }
        } catch (e: Exception) {
            message = "Registration failed: " + e.localizedMessage
        }
        busy = false
    }

    fun logout() {
        auth.signOut()
        openLeadId = null; outcome = null; nextCall = null
    }

    fun lead(id: String?): Lead? = leads.firstOrNull { it.id == id }

    // ---------- queue ----------
    fun dueFollowUps(): List<Lead> {
        val t = C.today()
        return leads.filter { !it.isClosed && it.nextFU.isNotEmpty() && it.nextFU <= t }
            .sortedWith(compareBy({ it.waAns != "yes" }, { it.nextFU + it.fuTime }))
    }
    // Doctor-loan (DL) leads are called first, then the rest in import order.
    fun fresh(): List<Lead> = leads.filter { it.attempts == 0L && !it.isClosed }
        .sortedWith(compareBy({ !it.product.startsWith("DL") }, { it.createdAt }))
    fun upcoming(): List<Lead> {
        val t = C.today()
        return leads.filter { !it.isClosed && it.stage != "Interested" && it.nextFU > t }.sortedBy { it.nextFU + it.fuTime }
    }
    /** Leads marked Interested stay in their own tab (not in Upcoming). */
    fun interested(): List<Lead> = leads.filter { it.stage == "Interested" }
        .sortedWith(compareBy({ it.nextFU.isEmpty() }, { it.nextFU + it.fuTime }))
    fun all(): List<Lead> = leads.sortedByDescending { it.lastCallAt }
    /** Customers who tapped "Interested" on the WhatsApp link, newest first. */
    fun waInterested(): List<Lead> = leads.filter { it.waAns == "yes" && !it.isClosed }.sortedByDescending { it.waAt }

    // ---------- WhatsApp message with Interested / Not interested links ----------
    private var waPending: List<Pair<String, Map<String, Any?>>> = emptyList()
    private val waSyncing = mutableSetOf<String>()
    /** Set while WhatsApp is open after a save, so auto-dial waits until the telecaller comes back. */
    private var waHoldNextFrom: String? = null
    private var waHold = false

    private fun newToken(): String {
        val r = java.security.SecureRandom()
        val abc = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
        return (1..20).map { abc[r.nextInt(abc.length)] }.joinToString("")
    }

    /** Opens WhatsApp with the message ready for this customer; the telecaller only taps Send. */
    fun sendWhatsApp(ctx: Context, lead: Lead) {
        val u = uid ?: return
        val mob = lead.mobile.filter { it.isDigit() }.takeLast(10)
        if (mob.length != 10) { message = "Customer ka mobile number sahi nahi hai — WhatsApp nahi khula"; return }
        val t = newToken()
        // Not awaited: the write is queued even when offline, so WhatsApp opens at once.
        db.collection("waresp").document(t).set(
            mapOf("agent" to u, "lead" to lead.id, "by" to name, "at" to System.currentTimeMillis(), "synced" to false)
        ).addOnFailureListener { message = "WhatsApp link save nahi hua: " + it.localizedMessage }
        val base = BuildConfig.WEB_URL.ifEmpty { "https://atharvafinvisor-jpg.github.io/atharva-crm/" }.trimEnd('/') + "/r.html?t=" + t
        val cust = lead.name.trim().ifEmpty { "Sir/Madam" }
        val text = "Namaste $cust ji,\nAtharva Finvisor se ${name.trim()} ne aapko loan ke liye call kiya tha.\n\n" +
            "Aapko loan chahiye to neeche ek link dabayein:\n" +
            "✅ Interested: $base&a=y\n" +
            "❌ Not Interested: $base&a=n\n\n" +
            "Baat karni ho to isi number par reply ya call karein.\n" +
            "Hamari website: https://atharvafinvisor.com\n– Sabhi Bank, Sahi Loans"
        try {
            waHold = true
            ctx.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW,
                    Uri.parse("https://wa.me/91$mob?text=" + Uri.encode(text)))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            waHold = false
            message = "WhatsApp nahi khula: " + e.localizedMessage
        }
    }

    /** Copies customers' WhatsApp answers onto their leads (stage, follow-up, history). */
    private fun syncWa() {
        val u = uid ?: return
        waPending.forEach { (t, d) ->
            val lead = lead(d["lead"] as? String) ?: return@forEach
            if (!waSyncing.add(t)) return@forEach
            viewModelScope.launch {
                try {
                    val yes = d["ans"] == "yes"
                    val at = (d["ansAt"] as? Number)?.toLong() ?: System.currentTimeMillis()
                    val keep = lead.stage in C.ADVANCED
                    val h = hashMapOf<String, Any?>(
                        "at" to at, "agent" to u, "conn" to false,
                        "disp" to (if (yes) "WhatsApp: Interested" else "WhatsApp: Not Interested"),
                        "int" to (if (yes) "yes" else "no"),
                        "remark" to "Customer ne WhatsApp link par " + (if (yes) "Interested" else "Not Interested") + " chuna"
                    )
                    val upd = hashMapOf<String, Any?>(
                        "waAns" to (if (yes) "yes" else "no"), "waAt" to at,
                        "hist" to (listOf(h) + lead.hist.take(79))
                    )
                    if (!keep) upd["stage"] = if (yes) "Interested" else "Not Interested"
                    if (yes && !keep) { upd["nextFU"] = C.today(); upd["fuTime"] = "" }
                    if (!yes && !keep) { upd["nextFU"] = ""; upd["fuTime"] = "" }
                    db.batch()
                        .update(db.collection("leads").document(lead.id), upd)
                        .update(db.collection("waresp").document(t), "synced", true)
                        .commit().await()
                    if (yes) message = "✅ ${lead.name.ifEmpty { "Customer" }} ne WhatsApp par Interested chuna — 'WhatsApp ✅' tab dekhein"
                } catch (_: Exception) {
                } finally {
                    waSyncing.remove(t)
                }
            }
        }
    }

    fun nextInQueue(exclude: String?): Lead? =
        (dueFollowUps() + fresh()).firstOrNull { it.id != exclude }

    // ---------- calling ----------
    fun call(ctx: Context, lead: Lead) {
        if (useExotel) { exotelCall(lead); return }
        if (!isAdmin && !CallHelper.has(ctx, android.Manifest.permission.WRITE_CALL_LOG)) {
            message = "Allow the Call logs permission for Atharva CRM, then call again"
            try {
                ctx.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:" + ctx.packageName))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {}
            return
        }
        nextCall = null
        outcome = null
        openLeadId = lead.id
        CallHelper.startCall(ctx, lead.id, lead.mobile)
        // Number leaves the phone's call log ~5 min after the call, even if the app is closed.
        if (!isAdmin && clearCallLog) CallLogCleaner.schedule(ctx, lead.mobile)
    }

    /** Exotel click-to-call: Exotel rings this user's mobile, then the customer; the result comes back by webhook. */
    private fun exotelCall(lead: Lead) = viewModelScope.launch {
        nextCall = null
        outcome = null
        openLeadId = lead.id
        exotelState = "Connecting… Exotel will ring your phone first. Pick up to talk to the customer."
        try {
            val r = com.google.firebase.functions.FirebaseFunctions.getInstance("asia-south1")
                .getHttpsCallable("exotelCall").call(mapOf("leadId" to lead.id)).await()
            val sid = (r.getData() as? Map<*, *>)?.get("callSid") as? String ?: throw Exception("no call id")
            exotelReg?.remove()
            exotelReg = db.collection("exotelCalls").document(sid).addSnapshotListener { s, e ->
                if (e != null || s == null || !s.exists()) return@addSnapshotListener
                if (s.getLong("endedAt") != null) {
                    val dur = s.getLong("durationSec") ?: 0L
                    val url = s.getString("recordingUrl").orEmpty()
                    val st = s.getString("status").orEmpty()
                    outcome = Outcome(
                        lead.id, dur > 0, dur, null, null,
                        if (dur > 0) "Exotel call lasted ${fmtDur(dur)}" + (if (url.isNotEmpty()) " · recording saved ✓" else "")
                        else "Call did not connect ($st)",
                        url.ifEmpty { null }
                    )
                    exotelState = null
                    exotelReg?.remove(); exotelReg = null
                } else exotelState = "Call in progress through Exotel…"
            }
        } catch (e: Exception) {
            exotelState = null
            message = "Exotel call failed: " + e.localizedMessage
        }
    }

    /** Called when the app comes back to the front, e.g. after a call ends. */
    fun onResume(ctx: Context) {
        canDeleteRecs = CallHelper.canDeleteSilently(ctx)
        // Safety net: whenever the app opens, remove any CRM customer number from the phone's
        // call log that is older than 5 minutes (in case the 5-minute timer was stopped by the phone).
        if (!isAdmin && clearCallLog && leads.isNotEmpty()) {
            val appCtx = ctx.applicationContext
            val nums = leads.map { it.mobile.filter { c -> c.isDigit() }.takeLast(10) }.filter { it.length == 10 }.toSet()
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                CallHelper.sweepCallLog(appCtx, nums, CallLogCleaner.DELAY_MIN * 60_000L)
            }
        }
        // Tell admin which app version this phone has and whether call-log permission is on.
        uid?.let { u ->
            if (!appInfoSent) {
                appInfoSent = true
                val perm = CallHelper.has(ctx, android.Manifest.permission.WRITE_CALL_LOG)
                db.collection("users").document(u).update(mapOf(
                    "appVersion" to BuildConfig.VERSION_NAME,
                    "callLogPerm" to perm,
                    "appSeenAt" to System.currentTimeMillis()
                ))
            }
        }
        flushPhoneDeletes()
        if (waHold) {
            waHold = false
            val from = waHoldNextFrom
            waHoldNextFrom = null
            if (from != null && autoDial) nextCall = nextInQueue(from)
        }
        val p = CallHelper.pending(ctx) ?: return
        if (checkingCall) return
        if (System.currentTimeMillis() - p.start < 2500) return
        checkingCall = true
        viewModelScope.launch {
            var info: CallInfo? = null
            repeat(6) {
                if (info == null) {
                    info = CallHelper.findCall(ctx, p.mobile, p.start)
                    if (info == null) delay(1500)
                }
            }
            var rec: Recording? = null
            val talked = (info?.durationSec ?: 0L) > 0L
            if (talked) {
                repeat(5) {
                    if (rec == null) {
                        rec = CallHelper.findRecording(ctx, p.start, p.mobile)
                        if (rec == null) delay(1500)
                    }
                }
            }
            CallHelper.clearPending(ctx)
            revealLead = p.leadId
            revealUntil = System.currentTimeMillis() + 3 * 60_000L
            val revealed = p.leadId
            viewModelScope.launch { delay(3 * 60_000L); if (revealLead == revealed) { revealLead = null; revealUntil = 0L } }
            // Call is over: the number is removed from the phone's call log 5 minutes from now.
            if (!isAdmin && clearCallLog) CallLogCleaner.schedule(ctx, p.mobile)
            val note = when {
                info == null -> "Call not found in the call log — choose the outcome yourself"
                !talked -> "Call did not connect"
                rec == null -> "Call lasted ${fmtDur(info!!.durationSec)} · recording file not found"
                else -> "Call lasted ${fmtDur(info!!.durationSec)} · recording found ✓"
            }
            openLeadId = p.leadId
            outcome = Outcome(
                p.leadId, if (info == null) null else talked, info?.durationSec ?: 0L,
                rec?.uri?.toString(), rec?.name, note
            )
            checkingCall = false
            rec?.let { r -> autoUpload(p.leadId, r, p.start) }
        }
    }

    // ---------- phone copy of recordings: deleted once safely saved to Drive ----------
    /** Recordings already in Drive whose phone copy still has to be removed. */
    private val toDeleteOnPhone = mutableListOf<Uri>()
    /** System delete request for MainActivity to launch (no prompt when "Media management" is allowed). */
    var deleteRequest by mutableStateOf<android.content.IntentSender?>(null)
    var canDeleteRecs by mutableStateOf(true)

    private fun deletePhoneCopy(uri: Uri) {
        synchronized(toDeleteOnPhone) { if (uri !in toDeleteOnPhone) toDeleteOnPhone.add(uri) }
        flushPhoneDeletes()
    }

    fun flushPhoneDeletes() {
        if (deleteRequest != null) return
        val list = synchronized(toDeleteOnPhone) { toDeleteOnPhone.toList() }
        if (list.isEmpty()) return
        val ctx = getApplication<Application>()
        val req = try { CallHelper.deleteRecordings(ctx, list) } catch (_: Exception) { null }
        if (req == null) synchronized(toDeleteOnPhone) { toDeleteOnPhone.removeAll(list) }
        else deleteRequest = req
    }

    /** Called by MainActivity once the system delete request finishes. */
    fun onDeleteResult(ok: Boolean) {
        deleteRequest = null
        synchronized(toDeleteOnPhone) { toDeleteOnPhone.clear() }
        if (!ok) message = "Recording Drive mein save hai; phone se delete karne ke liye Allow dabayein"
    }

    // Recording uploads started automatically when a call ends, by lead id — saveCall waits for these instead of uploading again.
    private val pendingRec = mutableMapOf<String, kotlinx.coroutines.Deferred<String?>>()

    private fun recFileName(leadId: String, recName: String?, at: Long): Pair<String, String> {
        val ext = recName?.substringAfterLast('.', "m4a")?.take(5) ?: "m4a"
        val l = leads.firstOrNull { it.id == leadId }
        val nm = (l?.name ?: "").ifEmpty { "lead" }
        val tail = (l?.mobile ?: leadId).takeLast(4)
        val stamp = java.text.SimpleDateFormat("dd-MM-yyyy_HH-mm", java.util.Locale.US).format(java.util.Date(at))
        return "${nm}_${tail}_$stamp.$ext" to ext
    }

    /** Uploads the recording to Drive as soon as the call ends, so it is kept even if the telecaller never taps Save. */
    private fun autoUpload(leadId: String, r: Recording, at: Long) {
        val u = uid ?: return
        if (!driveUrl.startsWith("https://")) return
        val job = viewModelScope.async {
            try {
                val (fname, ext) = recFileName(leadId, r.name, at)
                val url = uploadToDrive(r.uri, fname, ext, leadId)
                deletePhoneCopy(r.uri)
                db.collection("calllog").document(C.today() + "__" + u).set(
                    hashMapOf("date" to C.today(), "agent" to u,
                        "recs" to FieldValue.arrayUnion(hashMapOf("at" to at, "lead" to leadId, "name" to fname, "url" to url))),
                    SetOptions.merge()
                ).await()
                val o = outcome
                if (o != null && o.leadId == leadId && o.recUrl.isNullOrEmpty())
                    outcome = o.copy(recUrl = url, note = o.note.replace("recording found ✓", "recording saved to Drive ✓"))
                url
            } catch (e: Exception) { null }
        }
        pendingRec[leadId] = job
    }

    /** Sends the recording to the Apps Script web app, which saves it in the company Google Drive and returns its link. */
    private suspend fun uploadToDrive(uri: Uri, fname: String, ext: String, leadId: String): String {
        val ctx = getApplication<Application>()
        val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw Exception("file not readable")
        }
        if (bytes.size > 30 * 1024 * 1024) throw Exception("file too large")
        val mime = when (ext.lowercase()) { "mp3" -> "audio/mpeg"; "amr" -> "audio/amr"; "wav" -> "audio/wav"; "aac" -> "audio/aac"; "ogg" -> "audio/ogg"; else -> "audio/mp4" }
        val j = driveCall(org.json.JSONObject().apply {
            put("action", "upload"); put("name", fname); put("mime", mime); put("lead", leadId); put("who", name)
            put("data", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP))
        })
        return j.getString("url")
    }

    /** Posts one request to the Drive recordings web app (adds the sign-in token) and returns its JSON reply. */
    private suspend fun driveCall(req: org.json.JSONObject): org.json.JSONObject {
        if (!driveUrl.startsWith("https://")) throw Exception("Drive recording link not set")
        val token = auth.currentUser?.getIdToken(false)?.await()?.token ?: throw Exception("not signed in")
        req.put("idToken", token)
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val body = req.toString().toByteArray()
            var c = (java.net.URL(driveUrl).openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"; doOutput = true; instanceFollowRedirects = false
                connectTimeout = 20000; readTimeout = 300000
                setRequestProperty("Content-Type", "application/json")
            }
            c.outputStream.use { it.write(body) }
            var hops = 0
            while (c.responseCode in 300..399 && hops++ < 5) {   // Apps Script answers a POST with a redirect to its result
                val loc = c.getHeaderField("Location") ?: break
                c.disconnect()
                c = (java.net.URL(loc).openConnection() as java.net.HttpURLConnection).apply {
                    instanceFollowRedirects = false; connectTimeout = 20000; readTimeout = 60000
                }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            c.disconnect()
            val j = try { org.json.JSONObject(text) } catch (_: Exception) { throw Exception("server reply $code") }
            if (!j.optBoolean("ok")) throw Exception(j.optString("error", "request refused"))
            j
        }
    }

    // ---- Admin: recording storage ----
    var recAutoClean by mutableStateOf(true)
        private set
    var recDropNotInt by mutableStateOf(true)
        private set
    var driveInfo by mutableStateOf<String?>(null)
        private set
    var driveBusy by mutableStateOf(false)
        private set

    fun loadDriveStatus() = viewModelScope.launch {
        if (!isAdmin || driveBusy) return@launch
        driveBusy = true
        try {
            val j = driveCall(org.json.JSONObject().put("action", "status"))
            val mb = j.optLong("recBytes") / 1048576
            driveInfo = "Drive ${j.optDouble("usedPct")}% full · ${j.optInt("files")} recordings (${mb} MB) · ${j.optInt("kept")} kept as Interested/Follow-up"
        } catch (e: Exception) {
            driveInfo = "Drive status not available: " + e.localizedMessage
        } finally { driveBusy = false }
    }

    fun cleanDriveNow() = viewModelScope.launch {
        if (!isAdmin || driveBusy) return@launch
        driveBusy = true
        driveInfo = "Cleaning… this can take a few minutes"
        try {
            val j = driveCall(org.json.JSONObject().put("action", "clean"))
            message = "Deleted ${j.optInt("deleted")} recordings, freed ${j.optInt("freedMB")} MB"
            driveBusy = false
            loadDriveStatus()
        } catch (e: Exception) {
            driveInfo = "Clean failed: " + e.localizedMessage
            driveBusy = false
        }
    }

    fun saveCall(lead: Lead, f: CallForm, onDone: () -> Unit) = viewModelScope.launch {
        val u = uid ?: return@launch
        val d = C.disp(f.disp) ?: run { message = "Choose the call outcome"; return@launch }
        busy = true
        try {
            val at = System.currentTimeMillis()
            var rec: Map<String, Any>? = null
            if (f.recLink.startsWith("https://")) rec = mapOf("url" to f.recLink)
            val o = outcome
            if (rec == null && o != null && o.leadId == lead.id) {
                val done = pendingRec.remove(lead.id)?.let { j ->
                    if (!j.isCompleted) message = "Saving the recording to Drive…"
                    j.await()
                }
                val url = done ?: o.recUrl
                if (!url.isNullOrEmpty()) rec = mapOf("url" to url, "src" to "drive")
            }
            if (rec == null && o != null && o.leadId == lead.id && o.recordingUri != null) {
                val (fname, ext) = recFileName(lead.id, o.recordingName, at)
                if (driveUrl.startsWith("https://")) {
                    try {
                        val url = uploadToDrive(Uri.parse(o.recordingUri), fname, ext, lead.id)
                        rec = mapOf("url" to url, "name" to fname, "src" to "drive")
                        deletePhoneCopy(Uri.parse(o.recordingUri))
                    } catch (e: Exception) {
                        message = "Recording upload to Drive failed (${e.localizedMessage}) — call saved without recording"
                    }
                } else {
                    try {
                        val ref = FirebaseStorage.getInstance().reference
                            .child("recordings/$u/${lead.id}_$at.$ext")
                        ref.putFile(Uri.parse(o.recordingUri)).await()
                        rec = mapOf("url" to ref.downloadUrl.await().toString(), "name" to (o.recordingName ?: ""))
                        deletePhoneCopy(Uri.parse(o.recordingUri))
                    } catch (e: Exception) {
                        message = "Recording upload is not set up yet — call saved without recording"
                    }
                }
            }

            // Tell Drive the outcome: Not-interested recordings are deleted, the rest are labelled for clean-up.
            val recUrl = rec?.get("url") as? String
            if (recUrl != null && recUrl.contains("drive.google.com") && driveUrl.startsWith("https://")) {
                try {
                    val t = driveCall(org.json.JSONObject().put("action", "tag").put("url", recUrl).put("disp", d.key))
                    if (t.optBoolean("deleted")) rec = null
                } catch (_: Exception) { }
            }

            var stage = f.stageOverride.ifEmpty { lead.stage }
            if (f.stageOverride.isEmpty()) {
                if (d.stage.isNotEmpty() && lead.stage !in C.ADVANCED) stage = d.stage
                else if (f.connected && stage == "New") stage = "Contacted"
            }
            val closed = stage in C.CLOSED
            val t = C.today()
            val interest = if (f.connected) f.interest else ""
            val durMin = Math.round(f.durationSec / 6.0) / 10.0

            val entry = hashMapOf<String, Any?>(
                "at" to at, "lead" to lead.id, "name" to lead.name, "mobile" to lead.mobile,
                "product" to f.product.ifEmpty { lead.product }, "conn" to f.connected, "disp" to f.disp,
                "int" to interest, "fu" to f.followUp, "rec" to (rec != null), "durSec" to f.durationSec
            )
            db.collection("calllog").document(t + "__" + u).set(
                mapOf("date" to t, "agent" to u, "entries" to FieldValue.arrayUnion(entry)),
                SetOptions.merge()
            ).await()

            val h = hashMapOf<String, Any?>(
                "at" to at, "agent" to u, "conn" to f.connected, "disp" to f.disp, "int" to interest,
                "remark" to f.remark, "fu" to f.followUp, "ft" to f.followUpTime,
                "dur" to (if (f.durationSec > 0) durMin else 0), "durSec" to f.durationSec
            )
            if (rec != null) h["rec"] = rec
            val upd = hashMapOf<String, Any?>(
                "stage" to stage, "lastDisp" to f.disp, "lastCallAt" to at, "lastCallBy" to u,
                "nextFU" to (if (closed) "" else f.followUp), "fuTime" to (if (closed) "" else f.followUpTime),
                "attempts" to FieldValue.increment(1), "hist" to (listOf(h) + lead.hist.take(79))
            )
            if (f.product.isNotEmpty() && f.product != lead.product) upd["product"] = f.product
            if (stage == "Login" && lead.s("loginDate").isEmpty()) upd["loginDate"] = t
            db.collection("leads").document(lead.id).update(upd).await()

            outcome = null
            message = "Call saved ✓"
            onDone()
            if (autoDial) { if (waHold) waHoldNextFrom = lead.id else nextCall = nextInQueue(lead.id) }
        } catch (e: Exception) {
            message = "Not saved: " + e.localizedMessage
        }
        busy = false
    }

    /** Check in or out ("in" / "out") with a selfie and the phone's location. */
    fun markAttendance(ctx: Context, kind: String, selfie: Bitmap) = viewModelScope.launch {
        val u = uid ?: return@launch
        attBusy = true
        try {
            val loc = Attend.currentLocation(ctx)
            if (loc == null) {
                message = "Location not found. Turn on Location (GPS) and try again."
                return@launch
            }
            val near = Attend.nearest(loc, offices)
            val dist = near?.second ?: -1.0
            val ok = near != null && dist <= near.first.radius
            val entry = mapOf(
                "at" to System.currentTimeMillis(), "lat" to loc.latitude, "lng" to loc.longitude,
                "acc" to loc.accuracy.toDouble(), "office" to (near?.first?.name ?: ""),
                "dist" to dist.roundToLong(), "inOffice" to ok, "mock" to Attend.isMock(loc),
                "photo" to Attend.toBase64(selfie)
            )
            val t = C.today()
            db.collection("attendance").document(t + "__" + u)
                .set(mapOf("uid" to u, "name" to name, "date" to t, kind to entry), SetOptions.merge()).await()
            val what = if (kind == "in") "Checked in" else "Checked out"
            message = if (ok) "$what at ${near!!.first.name}"
            else "$what, but you are ${dist.roundToLong()} m away from ${near?.first?.name ?: "the office"}"
        } catch (e: Exception) {
            message = "Attendance not saved: " + e.localizedMessage
        } finally {
            attBusy = false
        }
    }

    fun prof(k: String): String = (profile?.get(k) as? String).orEmpty()

    /** Employee updates their own mobile, home address and photo. Code, role and office are set by the admin. */
    fun saveProfile(mobile: String, address: String, photo: Bitmap?) = viewModelScope.launch {
        val u = uid ?: return@launch
        val m = mobile.filter { it.isDigit() }.takeLast(10)
        if (isAdmin && m.length != 10) { message = "Enter a 10-digit mobile number"; return@launch }
        attBusy = true
        try {
            // Only the admin may change a mobile number; telecallers save address and photo only.
            val upd = mutableMapOf<String, Any>("address" to address.trim())
            if (isAdmin) upd["mobile"] = m
            if (photo != null) upd["photo"] = Attend.toBase64(photo, 320)
            db.collection("users").document(u).update(upd).await()
            message = "Profile saved"
        } catch (e: Exception) {
            message = "Profile not saved: " + e.localizedMessage
        } finally {
            attBusy = false
        }
    }

    /** Admin: save the phone's current position as an office location. */
    fun setOfficeHere(ctx: Context, officeName: String) = viewModelScope.launch {
        if (!isAdmin) return@launch
        attBusy = true
        try {
            val loc = Attend.currentLocation(ctx)
            if (loc == null) { message = "Location not found. Turn on Location (GPS) and try again."; return@launch }
            val list = offices.filter { it.name != officeName } + Office(officeName, loc.latitude, loc.longitude, 300.0)
            db.collection("settings").document("offices").set(
                mapOf("list" to list.map { mapOf("name" to it.name, "lat" to it.lat, "lng" to it.lng, "radius" to it.radius) })
            ).await()
            message = "$officeName location saved (accuracy about ${loc.accuracy.toInt()} m)"
        } catch (e: Exception) {
            message = "Office not saved: " + e.localizedMessage
        } finally {
            attBusy = false
        }
    }

    /** Admin: change a team member's name. */
    fun setMemberName(id: String, newName: String, onDone: () -> Unit) = viewModelScope.launch {
        if (!isAdmin) return@launch
        val n = newName.trim().replace(Regex("\\s+"), " ")
        if (n.length < 2) { message = "Enter the name"; return@launch }
        try {
            db.collection("users").document(id).update("name", n).await()
            message = "Name updated"
            onDone()
        } catch (e: Exception) {
            message = "Not saved: " + e.localizedMessage
        }
    }

    /** Admin: change a team member's mobile number. */
    fun setMemberMobile(id: String, mobile: String, onDone: () -> Unit) = viewModelScope.launch {
        if (!isAdmin) return@launch
        val m = mobile.filter { it.isDigit() }.takeLast(10)
        if (m.length != 10) { message = "Enter a 10-digit mobile number"; return@launch }
        try {
            db.collection("users").document(id).update("mobile", m).await()
            message = "Mobile number updated"
            onDone()
        } catch (e: Exception) {
            message = "Not saved: " + e.localizedMessage
        }
    }

    fun openTeam() {
        if (!isAdmin) return
        showTeam = true
        val t = C.today()
        if (teamDay != t) {
            teamRegs.forEach { it.remove() }; teamRegs.clear(); teamDay = t
            teamRegs += db.collection("users").addSnapshotListener { s, e ->
                if (e != null) { message = "Team did not load: " + e.localizedMessage; return@addSnapshotListener }
                team = s?.documents?.map {
                    Member(
                        it.id, it.getString("name").orEmpty().ifEmpty { it.getString("email").orEmpty() },
                        it.getString("role").orEmpty(), it.getString("mobile").orEmpty(), it.getBoolean("active") != false
                    )
                }?.sortedWith(compareBy({ it.role == "pending" }, { it.name.lowercase() })) ?: emptyList()
                refreshCounts()
            }
            teamRegs += db.collection("calllog").whereEqualTo("date", t).addSnapshotListener { s, e ->
                if (e != null) return@addSnapshotListener
                val m = mutableMapOf<String, List<Map<String, Any?>>>()
                s?.documents?.forEach { d ->
                    val agent = d.getString("agent") ?: d.id.substringAfter("__")
                    @Suppress("UNCHECKED_CAST")
                    m[agent] = (d.get("entries") as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()
                }
                teamCalls = m
            }
        } else refreshCounts()
    }

    /** Number of leads with each member, plus unallotted ("") — uses cheap count queries. */
    fun refreshCounts() = viewModelScope.launch {
        if (!isAdmin || countsLoading) return@launch
        countsLoading = true
        try {
            val out = mutableMapOf<String, Long>()
            (team.map { it.id } + "").forEach { id ->
                out[id] = db.collection("leads").whereEqualTo("assignedTo", id).count()
                    .get(AggregateSource.SERVER).await().count
            }
            leadCounts = out
        } catch (e: Exception) {
            message = "Lead counts did not load: " + e.localizedMessage
        }
        countsLoading = false
    }

    override fun onCleared() {
        teamRegs.forEach { it.remove() }
        regs.forEach { it.remove() }
        super.onCleared()
    }

    companion object {
        /** Strips spaces and invisible characters keyboards sometimes insert, and lower-cases. */
        fun cleanEmail(s: String): String = s.lowercase().filter { it.isLetterOrDigit() && it.code < 128 || it in "@._+-" }
        fun fmtDur(sec: Long): String = if (sec < 60) "${sec}s" else "${sec / 60}m ${sec % 60}s"
    }
}
