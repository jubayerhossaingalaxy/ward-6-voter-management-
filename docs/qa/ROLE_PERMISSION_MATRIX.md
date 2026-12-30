# Role-Permission Matrix Report

**Project:** ৬ নং ওয়ার্ড ভোটার অনুসন্ধান  
**Source of Truth:** `app/src/main/java/com/example/domain/model/RbacModels.kt` (`ROLE_PERMISSIONS`) and `RbacEvaluator.kt`  
**Automated Verification:** `MasterRbacAndSecurityTest.rbacMatrix_allFiveRolesAcrossAll23PermissionsAndStatuses` (`PASS`, 23 permissions × 5 roles × 6 states verified)

## Permission Counts
- `SUPER_ADMIN`: **23 / 23**
- `ADMIN`: **21 / 23** (excludes `DELETE_RECORD`, `REVOKE_USERS`)
- `MANAGER`: **12 / 23**
- `DATA_ENTRY`: **7 / 23**
- `VIEWER`: **4 / 23**

## Active + Online Matrix

| # | Permission | SUPER_ADMIN | ADMIN | MANAGER | DATA_ENTRY | VIEWER | Online-Only? |
| --- | --- | :---: | :---: | :---: | :---: | :---: | :---: |
| 1 | `VIEW_DASHBOARD` | ALLOWED | ALLOWED | ALLOWED | ALLOWED | ALLOWED | No |
| 2 | `VIEW_RECORDS` | ALLOWED | ALLOWED | ALLOWED | ALLOWED | ALLOWED | No |
| 3 | `SEARCH_RECORDS` | ALLOWED | ALLOWED | ALLOWED | ALLOWED | ALLOWED | No |
| 4 | `MANAGE_AREAS` | ALLOWED | ALLOWED | ALLOWED | DENIED | DENIED | No |
| 5 | `CREATE_RECORD` | ALLOWED | ALLOWED | ALLOWED | ALLOWED | DENIED | No |
| 6 | `EDIT_RECORD` | ALLOWED | ALLOWED | ALLOWED | DENIED | DENIED | No |
| 7 | `DELETE_RECORD` | ALLOWED | DENIED | DENIED | DENIED | DENIED | No |
| 8 | `IMPORT_PDF` | ALLOWED | ALLOWED | ALLOWED | ALLOWED | DENIED | No |
| 9 | `REVIEW_IMPORTS` | ALLOWED | ALLOWED | ALLOWED | DENIED | DENIED | No |
| 10 | `GENERATE_DOCUMENTS` | ALLOWED | ALLOWED | ALLOWED | ALLOWED | DENIED | No |
| 11 | `VIEW_STATISTICS` | ALLOWED | ALLOWED | ALLOWED | DENIED | ALLOWED | No |
| 12 | `MANAGE_BACKUP` | ALLOWED | ALLOWED | DENIED | DENIED | DENIED | No |
| 13 | `USE_AI_TOOLS` | ALLOWED | ALLOWED | ALLOWED | ALLOWED | DENIED | Yes (`isOnline`) |
| 14 | `VIEW_ADMIN_DASHBOARD` | ALLOWED | ALLOWED | DENIED | DENIED | DENIED | Yes (`requiresOnline`) |
| 15 | `MANAGE_USERS` | ALLOWED | ALLOWED | DENIED | DENIED | DENIED | Yes |
| 16 | `MANAGE_INVITATIONS` | ALLOWED | ALLOWED | DENIED | DENIED | DENIED | Yes |
| 17 | `APPROVE_REQUESTS` | ALLOWED | ALLOWED | DENIED | DENIED | DENIED | Yes |
| 18 | `ASSIGN_ROLES` | ALLOWED | ALLOWED* | DENIED | DENIED | DENIED | Yes |
| 19 | `MANAGE_PERMISSIONS` | ALLOWED | ALLOWED | DENIED | DENIED | DENIED | Yes |
| 20 | `VIEW_AUDIT_LOGS` | ALLOWED | ALLOWED | DENIED | DENIED | DENIED | Yes |
| 21 | `SUSPEND_USERS` | ALLOWED | ALLOWED* | DENIED | DENIED | DENIED | Yes |
| 22 | `REVOKE_USERS` | ALLOWED | DENIED | DENIED | DENIED | DENIED | Yes |
| 23 | `MANAGE_SETTINGS` | ALLOWED | ALLOWED | ALLOWED | DENIED | DENIED | No |

*\*`ADMIN` cannot modify `SUPER_ADMIN` accounts, cannot assign `SUPER_ADMIN`, cannot touch the bootstrap owner (`jubayerhossaingalaxy@gmail.com`), and cannot act on themselves.*

## Lifecycle & Connectivity Matrix (All 5 Roles)

| Test ID | Feature | State Tested | Expected Result | Actual Result | Environment | Evidence | Status |
| --- | --- | --- | --- | --- | --- | --- | --- |
| MTX-01 | All 23 permissions | `UNAUTHORIZED` (`profile == null` or `role == null`) | DENIED | DENIED for all 23 | JVM / Robolectric | `MasterRbacAndSecurityTest.kt` | `PASS` |
| MTX-02 | All 23 permissions | `OFFLINE` with `requiresFreshOnlineAuth = true` | DENIED | DENIED for all 23 | JVM / Robolectric | `MasterRbacAndSecurityTest.kt` | `PASS` |
| MTX-03 | Local read/search | `OFFLINE` with `requiresFreshOnlineAuth = false` | ALLOWED only if role grants permission | Verified (`ADMIN` `SEARCH_RECORDS` allowed offline) | JVM / Robolectric | `RbacAndPdfEngineTest.kt` | `PASS` |
| MTX-04 | All 23 permissions | `PENDING` | DENIED | DENIED for all 23 | JVM / Robolectric | `MasterRbacAndSecurityTest.kt` | `PASS` |
| MTX-05 | All 23 permissions | `REJECTED` | DENIED | DENIED for all 23 | JVM / Robolectric | `MasterRbacAndSecurityTest.kt` | `PASS` |
| MTX-06 | All 23 permissions | `SUSPENDED` | DENIED | DENIED for all 23 | JVM / Robolectric + Emulator | `MasterRbacAndSecurityTest.kt`, `firestore.test.js` #08 | `PASS` |
| MTX-07 | All 23 permissions | `REVOKED` | DENIED | DENIED for all 23 | JVM / Robolectric + Emulator | `MasterRbacAndSecurityTest.kt`, `firestore.test.js` #08 | `PASS` |
