# Firestore Security Rules Test Report

**Project:** ৬ নং ওয়ার্ড ভোটার অনুসন্ধান  
**Database ID:** `ai-studio-android-f68351c2-7f45-4f7e-9980-60c2535a17fe`  
**Rules File:** `firestore.rules` (300 lines)  
**Test Suite:** `firestore.test.js` (10 test groups)  
**Emulator Host:** `127.0.0.1:8085` (Node v22.24.0, OpenJDK 21.0.13.1, Firebase Emulator running)  
**Rules Deployment:** `deploy_firebase` -> `Firestore rules deploy completed` (2026-12-30)

## Execution Summary
- **Command:** `FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js`
- **Result:** `tests 10 | pass 10 | fail 0 | skipped 0 | duration_ms 3222.87`

## Detailed Test Results

| Test ID | Feature | Test Description | Expected Result | Actual Result | Environment | Evidence | Failure Details | Fix Implemented | Retest Result |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| FS-01 | Unauthenticated Access | Read/write `users`, `invitations`, `registrationRequests`, `auditLogs` without auth | `PERMISSION_DENIED` | Denied | Firestore Emulator | `firestore.test.js` #01 | None | None required | `PASS` |
| FS-02 | Unverified Email | Requests with `email_verified: false` | `PERMISSION_DENIED` | Denied | Firestore Emulator | `firestore.test.js` #02 | None | None required | `PASS` |
| FS-03 | Cross-User Isolation | Non-admin reading another user's profile or request | `PERMISSION_DENIED` | Denied | Firestore Emulator | `firestore.test.js` #03 | None | None required | `PASS` |
| FS-04 | Self-Privilege Escalation | User updating own `role`, `status`, `permissionVersion`, or extra fields | `PERMISSION_DENIED` | Denied | Firestore Emulator | `firestore.test.js` #04 | None | Strict field allowlist enforced | `PASS` |
| FS-05 | Non-Admin Write Denial | `VIEWER`, `DATA_ENTRY`, `MANAGER` attempting admin writes or role assignment | `PERMISSION_DENIED` | Denied | Firestore Emulator | `firestore.test.js` #05 | None | None required | `PASS` |
| FS-06 | Delegated `ADMIN` Bounds | `ADMIN` manages lower roles with monotonic `permissionVersion`, blocked from `SUPER_ADMIN` or owner | Valid lower-role update allowed; rollback/owner/`SUPER_ADMIN` denied | All assertions passed | Firestore Emulator | `firestore.test.js` #06 (`211.89ms`) | Prior rules lacked monotonic `permissionVersion` | Added `permissionVersion` monotonicity (`>=`, and `>` on role/status change) | `PASS` |
| FS-07 | Bootstrap Owner Protection | Second `SUPER_ADMIN` attempts to update or delete `jubayerhossaingalaxy@gmail.com` | `PERMISSION_DENIED` | Update and delete denied | Firestore Emulator | `firestore.test.js` #07 (`171.51ms`) | Prior rules did not shield bootstrap owner from peer `SUPER_ADMIN` | Added `isOwnerEmail(email)` protection in `firestore.rules` | `PASS` |
| FS-08 | Suspended/Revoked Enforcement | `SUSPENDED` or `REVOKED` admin attempts admin write | `PERMISSION_DENIED` | Denied | Firestore Emulator | `firestore.test.js` #08 (`199.86ms`) | None | None required | `PASS` |
| FS-09 | Invitation Integrity & Redemption | Pre-expired create, wrong email, replay, forged batch, role mismatch, `SUPER_ADMIN` redemption forgery | All invalid attempts `PERMISSION_DENIED` | All invalid attempts denied | Firestore Emulator | `firestore.test.js` #09 (`410.21ms`) | **CRITICAL:** Prior rules lacked `getAfter(...)` invitation validation on `registrationRequests/{uid}` create and self-approval check on update | Added `getAfter(...)` cross-doc check, `expiresAt > request.time`, `requestedRole == assignedRole`, `requestedRole != 'SUPER_ADMIN'`, and `request.auth.uid != uid` | `PASS` |
| FS-10 | Audit Log Spoofing & Immutability | Non-admin spoofing arbitrary action; anyone updating/deleting audit logs | `PERMISSION_DENIED` | Spoofing, update, and delete denied | Firestore Emulator | `firestore.test.js` #10 (`169.77ms`) | Prior rules allowed broader non-admin `auditLogs` create | Restricted non-admin create strictly to `action == 'REGISTRATION_SUBMITTED' && targetUid == request.auth.uid && result == 'SUCCESS'` | `PASS` |

## Architectural Boundaries (No Cloud Functions / No Storage)
- Custom Auth claims cannot be minted server-side; rules rely on `users/{uid}` document lookups and email-verified bootstrap owner check.
- Real-time revocation is enforced on all Firestore server operations immediately, but **cannot** remotely wipe an already-cached local Room session on an offline device until reconnection.
- No Firebase Storage rules exist because PDFs and encrypted backups remain strictly local-only.
