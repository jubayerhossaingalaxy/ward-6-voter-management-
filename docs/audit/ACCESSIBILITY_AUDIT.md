# Accessibility & Design System Audit

## Design Token Coverage
- **Color Tokens (`ui/theme/Color.kt`, `ui/theme/Tokens.kt`):** Brand Emerald palette (`#064E3B`, `#10B981`, `#34D399`), Light/Dark neutrals, hero gradients, and theme-aware `WardSemanticColors`. Zero raw hex color literals remain in screen composables (`AuthScreens`, `DashboardScreen`, `DesignSystem`, `Theme`).
- **Typography (`ui/theme/Type.kt`):** Bundled `Hind Siliguri` (Bengali Unicode conjuncts, kar/fola, numerals) + `JetBrains Mono` (`labelSmall`), scaled via `sp`. **Correction (2026-12-31):** until that date the bundled `hind_siliguri.ttf` was a Latin-only subset with **no Bengali glyphs** (text rendered via the system fallback); it has been replaced with the genuine OFL font (92 Bengali code points). `JetBrains Mono` is used for Latin labels/digits only.
- **Large font scale (2026-12-31):** dense Bengali screens are exercised at 200 % font scale in Robolectric (`LargeFontScaleRenderTest`, 3/3); physical clipping/overlap remains a device check.
- **Spacing / Radius / Elevation / Motion / Icon Size (`Tokens.kt`):** Centralized `AppSpacing` (4dp/8dp grid, `minTouchTarget = 48.dp`), `AppRadius`, `AppElevation`, `AppMotion`, `AppIconSize`.
- **Iconography (`AppIcons.kt`):** Single cohesive Material 3 Rounded icon family mapped centrally.

## Accessibility Checklist (WCAG 2.2 Principles & Android Guidance)
- **Contrast:** Verified programmatically via `DesignTokensAndContrastTest` — all Light & Dark body text, hero primary text, and semantic badge pairs exceed `>= 4.5:1`.
- **Non-Color Status Indicators:** Every `StatusBadge` and `OfflineBanner` pairs color with an icon and descriptive Bengali text.
- **Touch Targets:** Primary buttons, chips, icon buttons, and destructive actions enforce `>= 48.dp` height/interactive bounds.
- **Screen Reader Semantics:** Added `heading()` on `SectionHeader`, `SectionCard`, and `EmeraldHeroBanner` titles; `LiveRegionMode.Polite` on `OfflineBanner`, `ProcessingStatusCard`, `LoadingStateView`, `ErrorStateView`, and `SuccessStateView`; `mergeDescendants = true` on `StatusBadge` and `MetricCard`.
- **Not Yet Verified on Device:** Physical TalkBack speech cadence for Bengali names and multi-window focus traversal remain visually/audibly unverified due to lack of an attached emulator.
