# Threat Model & Security Controls

## Data Classification
| Asset | Storage Location | Protection |
| --- | --- | --- |
| Administrative/Synthetic Records | Local Room SQLite (`ward6_local_records.db`) | `allowBackup="false"`, masked reference identifiers |
| Imported / Generated PDFs | Local `filesDir/documents`, `cacheDir/pdf_preview` | Scoped internal storage, `FileProvider` read-only grant |
| Manual Backups | Local `filesDir/backups/*.w6bak` | Android Keystore `AES/GCM/NoPadding` + SHA-256 envelope |
| User Roles & Status | Cloud Firestore `users/{uid}` | Zero-trust `firestore.rules`, owner email-verified bootstrap |
| Invitations | Cloud Firestore `invitations/{codeHash}` | SHA-256 hex document ID; plaintext code shown once |
| Audit Logs | Cloud Firestore `auditLogs/{eventId}` | Append-only, immutable (`update, delete: if false`) |

## Key Mitigations
1. **Privilege Escalation Prevention:** `firestore.rules` blocks self-role elevation, blocks `ADMIN` from creating/promoting/demoting `SUPER_ADMIN`, and restricts owner bootstrap to `jubayerhossaingalaxy@gmail.com` with `email_verified == true`.
2. **Invitation Replay Protection:** Atomic Firestore transaction marks `status = REDEEMED` and binds `redeemedBy = request.auth.uid` on first use.
3. **Default-Deny Client Guards:** `AppRoot` checks `RbacEvaluator.hasPermission(...)` before rendering every protected route and attaches admin Firestore listeners **only** when `status == ACTIVE` and role is `ADMIN` or `SUPER_ADMIN`.
4. **Session Isolation:** `key(state.profile.uid)` wraps the authenticated UI tree to prevent stale state leakage across account switches; sign-out cancels listeners and clears Credential Manager state.
5. **App Check Protection:** `configureAppCheck(this, intent)` runs first in `MainActivity.onCreate()` before any Firebase AI/Auth/Firestore call.
6. **Zero Hardcoded Secrets:** No `GEMINI_API_KEY` or service credentials are stored in source control.
