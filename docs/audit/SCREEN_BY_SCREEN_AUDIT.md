# Screen-by-Screen Internal Audit Scorecard

> Note: Scores (1–5) are an internal static audit measure based on source inspection and Robolectric tests, **not** validated end-user satisfaction metrics.

| Group | Screens | Key Improvements Verified | Static Score |
| --- | --- | --- | --- |
| Auth (01–11) | Splash, Onboarding, Login, Email Verify, Help/Forgot, Invitation, Registration, Pending, Rejected, Suspended, Session Expired | Tokenized colors in Splash; Credential Manager Google Sign-In + invitation SHA-256 hash; clear status badges & recovery actions | 4.3 / 5 |
| Core (12–17) | Home Dashboard, Area Selection, Record Search, Record Details, Record Management, Statistics | `SectionHeader`, Local DB Health badge, `SearchField` with Clear icon, maskedDisplay fix, end-to-end editing with cancel, `VIEWER` hides admin tiles | 4.4 / 5 |
| PDF & Docs (18–24) | Import Center, Processing, Preview, Review, History, PDF Viewer, Document Generator | `FilePickerCard` with 25 MB limit, `ProcessingStatusCard` with live Cancel, Inspection summary card, A–J regression suite, A4 PDF with Hind Siliguri | 4.3 / 5 |
| Backup & AI (25–29) | Backup, Restore, AI Assistant & Banner Studio, Settings, About, Privacy | Android Keystore AES-256-GCM + SHA-256 9-step restore; `gemini-4-carbon` / `gemini-helium` / `gemini-3.5-flash-lite` / `gemini-nano-banana-3` (1K/2K/4K); ThemeMode switcher | 4.2 / 5 |
| Admin (30–40) | Admin Dashboard, User Mgmt, Invitations, Pending Requests, User Profile, Role Mgmt, Permission Matrix, Audit Log, Suspend, Revoke | `AppConfirmationDialog` + `DestructiveButton` on Suspend/Revoke; online-only admin listeners; zero-trust `firestore.rules` | 4.4 / 5 |

## Adaptive Shell (`AppRoot.kt`)
- Compact (`< 840.dp`): `NavigationBar` + scrollable `ModalNavigationDrawer` with `UserAvatar`.
- Expanded (`>= 840.dp`): `NavigationRail` + `TopAppBar` + `WindowInsets.safeDrawing`.
