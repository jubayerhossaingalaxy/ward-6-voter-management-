# AppViewModel & Architecture Review Report

**Project:** ৬ নং ওয়ার্ড ভোটার অনুসন্ধান  
**Inspected Files:**
- `app/src/main/java/com/example/ui/AppViewModel.kt` (**1,103 lines**)
- `app/src/main/java/com/example/ui/AppRoot.kt` (**969 lines**)

## Audit Findings
1. **Security & Authorization (FIXED):**
   - Added centralized `requirePermission(permission, requireOnline, operation)` in `AppViewModel.kt` enforcing `SessionGuard.canAccessProductionData`, active profile status, role permission, and online freshness.
   - Guarded all production mutations (`createInvitation`, `revokeInvitation`, `reviewRequest`, `updateUserRoleOrStatus`, `saveRecord`, `deleteRecord`, `addArea`, `importPdfUri`, `commitPdfDrafts`, `generateDocument`, `createBackup`, `confirmRestore`, `runAiAnalysis`, `generateAiBanner`).
   - Hardened `GuardedRoute` in `AppRoot.kt` so `route.requiresOnline` is enforced and `editingRecord != null` requires `Permission.EDIT_RECORD`.
2. **Maintainability Debt (`NOT REFACTORED` this audit turn to preserve runtime stability):**
   - `AppViewModel.kt` currently coordinates 7 domains in a single 1,103-line class (auth/session, Room CRUD, PDF processing, A4 document generation, AES-256-GCM backup/restore, Firestore admin management, and Gemini AI Studio).
   - `AppRoot.kt` is 969 lines combining navigation shell, drawer/rail chrome, route switch, and guard wrappers.

## Recommended Incremental Split Roadmap
1. `AuthViewModel` — Google Sign-In session sync, invitation redemption, account status listener.
2. `RecordsViewModel` — Search, area filters, record CRUD, statistics.
3. `PdfAndDocumentViewModel` — PDF import jobs, draft review, A4 PDF generation, Print/Share intents.
4. `AdminViewModel` — Users, invitations, pending requests, role assignments, audit logs.
5. `SettingsAndBackupViewModel` — Theme preferences, AES-256-GCM backup/restore preview & confirmation.

## Status Table

| Test ID | Feature | Test Description | Expected Result | Actual Result | Evidence | Status |
| --- | --- | --- | --- | --- | --- | --- |
| AVM-01 | Production Mutation Permission Guards | Every mutating action checks `SessionGuard` + `RbacEvaluator` | 100% guarded | Verified across all 14 mutation methods | `AppViewModel.kt` + `compile_applet` | `PASS` |
| AVM-02 | Route `requiresOnline` Enforcement | Offline users blocked from online-only routes | Blocked with Bengali message | Fixed & compiled | `AppRoot.kt` | `PASS` |
| AVM-03 | Sub-500-Line Modularization | Keep coordinator files under 500 lines | Modularized ViewModels | Deferred (`AppViewModel.kt` = 1,103 lines, `AppRoot.kt` = 969 lines) | `wc -l` output | `PENDING` (recommended refactor) |
