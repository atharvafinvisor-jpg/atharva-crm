# Atharva Finvisor CRM

Telecalling CRM for Atharva Finvisor (loan DSA): an Android app for telecallers and an admin website, both on one Firebase project.

## What is in here

| Folder | What it is |
|---|---|
| `app/` | Android app (Kotlin, Jetpack Compose). Login, calling queue, SIM call, call duration from the call log, recording upload, auto-dial, call outcome. |
| `web/` | Admin website: dashboard, data import and allotment, follow-ups, login/approval/disbursal, team approval. Published on GitHub Pages. |
| `firebase/` | Firestore and Storage security rules — paste these into the Firebase console. |
| `.github/workflows/` | `android.yml` builds the APK on every push and attaches it to a Release. `web.yml` publishes `web/` to GitHub Pages. |

## One-time setup

1. **Firebase project** — console.firebase.google.com → Add project.
2. **Android app** in that project, package name `com.atharvafinvisor.crm` → download `google-services.json` → put it in `app/`.
3. **Web app** in that project → copy the `firebaseConfig` values into `web/config.js`.
4. **Authentication** → Sign-in method → enable **Email/Password**.
5. **Firestore Database** → Create database (location: `asia-south1`, Mumbai) → Rules tab → paste `firebase/firestore.rules` → Publish.
6. **Call recordings (optional)** — needs the Blaze plan (free usage quota still applies). Upgrade → Storage → Get started → Rules tab → paste `firebase/storage.rules`.
7. **GitHub secrets** (Settings → Secrets and variables → Actions):
   - `KEYSTORE_B64` — the signing key, base64
   - `KEYSTORE_PASSWORD` — its password

   Keep the same key forever: a different key means phones must uninstall the app before updating.
8. **GitHub Pages** — Settings → Pages → Source: **GitHub Actions**.

## First login

- The owner account is `atharvafinvisor@gmail.com`. Register with it (app or website), open the verification link sent to that inbox, then log in again — it gets full admin rights.
- In the website's **टीम** tab, set your own role to **Admin**.
- Telecallers register themselves in the app; they show up as **pending** in the टीम tab. Set their role to **Telecaller** to approve them.

## How calling works on the phone

1. The telecaller taps **कॉल करें** — the app places the call through the phone's SIM.
2. When the call ends and the app comes back, it reads the phone's call log for that number: talk time > 0 means connected.
3. If the phone's own call recorder saved a file, the app finds the newest audio file saved after the call started (preferring one whose name contains the number) and uploads it to Firebase Storage when the call is saved.
4. The telecaller picks the outcome, follow-up and remark and saves. With **ऑटो-डायल** on, the next lead is dialled after a 5-second countdown.

Call recording must be switched on in the phone's own dialer settings; Android does not let other apps record calls.

## Data

- `users/{uid}` — name, mobile, email, role (`pending`, `Telecaller`, `Team Leader`, `Admin`, `Sub-DSA`), active
- `leads/m{mobile}` — one document per mobile number, so the same number can never be two leads; `assignedTo` holds one user id, so a lead is never with two telecallers
- `calllog/{date}__{uid}` — that telecaller's calls for the day (`entries` array)
