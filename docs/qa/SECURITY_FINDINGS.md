# Security Findings & Remediation Log

**Project:** ৬ নং ওয়ার্ড ভোটার অনুসন্ধান  
**Date:** 2026-12-30  

| Finding ID | Severity | Area | Description | Fix Implemented | Retest Result |
| --- | --- | --- | --- | --- | --- |
| SEC-01 | **CRITICAL** | `firestore.rules` | `registrationRequests/{uid}` create lacked cross-document validation verifying an authentic redeemed invitation matching user email & role. | Added `getAfter(...)` check enforcing `invitedEmail == request.auth.token.email`, `status == 'REDEEMED'`, `redeemedBy == request.auth.uid`, `expiresAt > request.time`, `requestedRole == assignedRole`, and `requestedRole != 'SUPER_ADMIN'`. | `PASS` (`firestore.test.js` #09) |
| SEC-02 | **HIGH** | `firestore.rules` | `registrationRequests/{uid}` update lacked explicit self-approval block and role immutability check. | Added `request.auth.uid != uid`, `requestedRole == existing().requestedRole`, and `existing().requestedRole != 'SUPER_ADMIN' || isActiveSuperAdmin()`. | `PASS` (`firestore.test.js` #09) |
| SEC-03 | **HIGH** | `firestore.rules` | Bootstrap owner (`jubayerhossaingalaxy@gmail.com`) was not shielded from modification/deletion by a second `SUPER_ADMIN`. | Added `isOwnerEmail(email)` helper blocking non-owner updates and all deletions of the bootstrap owner. | `PASS` (`firestore.test.js` #07) |
| SEC-04 | **HIGH** | `AppRoot.kt` | `GuardedRoute` ignored `route.requiresOnline`, permitting offline entry to online-only admin screens. | Passed `requiresFreshOnlineAuth = route.requiresOnline` to `RbacEvaluator.hasPermission` with Bengali offline re-auth message; added `EDIT_RECORD` check when editing existing record. | `PASS` (`compile_applet`) |
| SEC-05 | **HIGH** | `AppViewModel.kt` | Production mutations relied partly on hidden UI buttons instead of uniform ViewModel-layer guards. | Added `requirePermission(permission, requireOnline, operation)` and guarded all 14 production mutations (plus `canModifyUser` / `canReviewRequest`). | `PASS` (`compile_applet`) |
| SEC-06 | **MEDIUM** | `firestore.rules` | `users/{uid}` admin updates allowed `permissionVersion` rollback; pre-expired invitations could be created; non-admin `auditLogs` create lacked strict action/target restrictions. | Enforced monotonic `permissionVersion`, `incoming().expiresAt > request.time`, blocked delegated `ADMIN` from revoking `SUPER_ADMIN` invites, and locked non-admin `auditLogs` create to `REGISTRATION_SUBMITTED` targeting self with `result == 'SUCCESS'`. | `PASS` (`firestore.test.js` #06, #09, #10) |
| SEC-07 | **MEDIUM** | `FirestoreErrorHandler.kt` | Raw email addresses could be logged to Logcat on Firestore errors. | Masked email addresses via `maskEmailForLog(...)` before logging. | `PASS` (static grep check) |
| SEC-08 | **LOW** | `AdminScreens.kt` | `PendingRequestsScreen`, `RoleManagementScreen`, and `AccountActionListScreen` lacked unified owner-protection badge and `canReviewRequest` checks. | Wired `RbacEvaluator.canReviewRequest`, `canModifyUser`, and `isOwnerEmail` into UI with protected-owner badge. | `PASS` (`MasterRbacAndSecurityTest.kt`) |

## Residual Risks (Documented Architectural Limits)
- **Offline Revocation Window:** Without Cloud Functions/custom claims, remotely revoked/suspended users can still read cached local Room data until reconnecting online.
- **Rejected Re-Invitation Cleanup:** Because `registrationRequests/{uid}` is keyed by `uid`, a `SUPER_ADMIN` must delete the rejected doc before issuing a new invite to that UID.
- **Room `insertAll` Conflict Policy:** `AuthorizedRecordDao.insertAll` uses `OnConflictStrategy.REPLACE` (row-ID changes on overwrite). Confirmed no duplicate `serialCode` rows are created.
