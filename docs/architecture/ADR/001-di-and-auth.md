# ADR 001: Manual Dependency Injection & Google Sign-In Authentication

- **Status:** Accepted
- **Date:** 2026-12-30

## Decision 1: Manual `AppContainer` instead of Hilt/Dagger
This project uses a lightweight manual `AppContainer` instantiated lazily inside `WardVoterApp` and injected into `AppViewModel` via `ViewModelProvider.Factory`.

**Rationale:**
- Follows platform-default Android build conventions with zero annotation-processing overhead.
- Avoids KSP / Kotlin `2.4.21` / AGP `9.1.1` metadata version mismatch risks during incremental cloud builds.
- Keeps startup fast and dependency graph explicitly traceable in `core/common/AppContainer.kt`.

## Decision 2: Google Sign-In (Credential Manager) instead of Email/Password
The original specification mentioned Email/Password login. However, this AI Studio Firebase runtime provisions **Google Sign-In via Jetpack Credential Manager** (`GetSignInWithGoogleOption` interactive + `GetGoogleIdOption` silent) exclusively and prohibits unprovisioned Email/Password or anonymous sign-in flows.

**Mitigations:**
- Owner bootstrap (`jubayerhossaingalaxy@gmail.com`) strictly requires `email_verified == true` inside `firestore.rules`.
- New non-owner accounts must redeem a single-use invitation code (stored as SHA-256 hex ID in Firestore) and wait for `ADMIN` / `SUPER_ADMIN` approval before accessing any workspace route.

## Decision 3: Local-Only Records & No Forbidden Cloud Services
- Firebase Storage, Realtime Database, Cloud Functions, and Data Connect are intentionally excluded.
- Voter/administrative records and PDF files remain exclusively inside Room SQLite (`ward6_local_records.db`) and internal app storage (`filesDir/documents`, `filesDir/backups`).
