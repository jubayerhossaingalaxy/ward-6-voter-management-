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
| OCR Language Models | APK assets `tessdata/ben.traineddata`, `tessdata/eng.traineddata` → `filesDir/tessdata` | Static open (Tesseract) models; no personal data; OCR runs on-device |
| Rejected Registration Requests | Cloud Firestore `registrationRequests/{uid}` | Deletable only by an active `SUPER_ADMIN` (`firestore.rules`); every purge writes an immutable `REJECTED_REQUEST_PURGED` audit event |

## Key Mitigations
1. **Privilege Escalation Prevention:** `firestore.rules` blocks self-role elevation, blocks `ADMIN` from creating/promoting/demoting `SUPER_ADMIN`, and restricts owner bootstrap to `jubayerhossaingalaxy@gmail.com` with `email_verified == true`.
2. **Invitation Replay Protection:** Atomic Firestore transaction marks `status = REDEEMED` and binds `redeemedBy = request.auth.uid` on first use.
3. **Default-Deny Client Guards:** `AppRoot` checks `RbacEvaluator.hasPermission(...)` before rendering every protected route and attaches admin Firestore listeners **only** when `status == ACTIVE` and role is `ADMIN` or `SUPER_ADMIN`.
4. **Session Isolation:** `key(state.profile.uid)` wraps the authenticated UI tree to prevent stale state leakage across account switches; sign-out cancels listeners and clears Credential Manager state.
5. **App Check Protection:** `configureAppCheck(this, intent)` runs first in `MainActivity.onCreate()` before any Firebase AI/Auth/Firestore call.
6. **Zero Hardcoded Secrets:** No `GEMINI_API_KEY` or service credentials are stored in source control.
7. **Bounded Offline Window (`OfflineProfilePolicy`, added 2026-12-31):** A cached profile is honoured offline only for 7 days after its last online verification; a stale, missing or clock-rolled-back cache fails closed to `SessionError`, and `AppViewModel` re-verifies automatically when connectivity returns. Instant revocation while offline remains impossible without Cloud Functions (forbidden) — see `docs/qa/FINAL_RBAC_AUDIT.md` RBAC-09.
8. **OCR Draft Integrity:** On-device OCR output is only ever a *draft* flagged "OCR খসড়া — ম্যানুয়াল যাচাই প্রয়োজন"; it never fills a reference number, and committing drafts requires `REVIEW_IMPORTS`. If the engine is unavailable the page reports zero drafts instead of inventing records.
9. **Trained-Data Provenance:** `ben.traineddata` (tesseract-ocr/tessdata_fast, SHA-256 `31163084c279aaebd376216f0c3d5c17ad4b5fee8db49dae79c20000b5de5964`) and `eng.traineddata` (tesseract-ocr/tessdata_fast, SHA-256 `7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2`) are bundled from the official tesseract-ocr repositories; the Tesseract 5.5.1 binary comes from `cz.adaptech.tesseract4android:4.9.0` (JitPack, Apache-2.0).
