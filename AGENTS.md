# AGENTS.md — Ward 6 Voter Search (`৬ নং ওয়ার্ড ভোটার অনুসন্ধান`)

## Project Purpose
Native Android (Kotlin + Jetpack Compose + Material 3) local-first administrative record search, Bengali PDF processing, encrypted backup/restore, and minimal RBAC user-management application created by **মোঃ শাকিল**.

## Non-Negotiable Architecture Rules
1. **Local-First Data Boundary**: All voter/administrative records, areas, PDF imports, generated documents, activity logs, and backups live **exclusively** in local Room SQLite (`ward6_local_records.db`). Never write records or PDFs to Firebase.
2. **Minimal Cloud Metadata Only**: Cloud Firestore (`ai-studio-android-f68351c2-7f45-4f7e-9980-60c2535a17fe`) stores **only**:
   - `users/{uid}`
   - `invitations/{codeHash}` (SHA-256 hex ID, never plaintext code)
   - `registrationRequests/{uid}`
   - `auditLogs/{eventId}` (append-only, immutable)
3. **Forbidden Services**: Do not add Firebase Storage, Realtime Database, Cloud Functions, Data Connect, political persuasion tools, or vote-choice tracking.
4. **Authentication**: Uses Google Sign-In via Jetpack `CredentialManager` (`GetSignInWithGoogleOption` interactive + `GetGoogleIdOption` silent). Never use `signInAnonymously()` or hardcoded admin passwords.
5. **AI Routing**: All Gemini calls go through **Firebase AI Logic (`Firebase.ai`) + App Check** (initialized in `MainActivity.onCreate()` before `setContent`). No `GEMINI_API_KEY` in client code.
   - Deep reasoning: `gemini-4-carbon` (`ThinkingLevel.HIGH`, no `maxOutputTokens` cap)
   - General: `gemini-helium` (`ThinkingLevel.LOW`)
   - Fast/failover: `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`)
   - Notice banner image gen: `gemini-nano-banana-3` (1K / 2K / 4K)

## Verification Commands
- Build verification: `compile_applet` (AI Studio) or `./gradlew :app:assembleDebug` (Gradle wrapper, JDK 21, Android SDK platform 37.0; `app/google-services.json` must exist — see `docs/release/KNOWN_LIMITATIONS.md`)
- Unit tests: `./gradlew :app:testDebugUnitTest`
- Android Lint: `./gradlew :app:lintDebug` (report in `app/build/reports/lint-results-debug.txt`; last run 0 errors, 116 documented warnings — `docs/qa/evidence/lint-results-debug.txt`)
- Firestore rules tests: `npm install` once, then `npm run test:rules` (= `firebase emulators:exec --only firestore --project demo-ward6 "node --test firestore.test.js"`, needs Node 20+ and JDK 25+ for the emulator) — or `node --test firestore.test.js` with an emulator already on `127.0.0.1:8085`
- OCR accuracy benchmark (desktop Tesseract 5.5 + the shipped `ben.traineddata`): `python3 tools/ocr_benchmark.py --font app/src/main/res/font/hind_siliguri.ttf --tessdata-dir app/src/main/assets/tessdata --out docs/qa/evidence/ocr_benchmark_results.json`
- Execution log: `docs/qa/EXECUTION_PROGRESS.md` (continuous-execution policy; update after every phase)
