# Resilio native Compose UI redesign

## Design intent

The UI is a native Kotlin + Jetpack Compose application using the existing Material 3 dependency. The redesign prioritizes readable data, a clear content hierarchy, comfortable touch targets and consistent surfaces over decorative motion. The palette follows the device's light/dark setting: warm off-white and lavender in light mode; near-black and plum with lavender accents in dark mode.

The home screen now uses one prominent screen-time card with two equal supporting metric cards. Insights places the screen-time history near the top instead of burying it beneath summary cards. The To-do screen retains its focus timer, practice tracking and task scheduling while adopting Material 3 controls.

## Source research and reuse

The requested sources were inspected before implementation:

1. **[Compose Playground](https://corvidlabs.github.io/compose-playground/)** — cloned and inspected the Kotlin source in [`catalog/groups`](https://github.com/CorvidLabs/compose-playground/tree/main/app/src/main/java/com/corvidlabs/composeplayground/catalog/groups), including `GraphicsGroup.kt`, `NavigationGroup.kt`, `GesturesGroup.kt` and `ListsGroup.kt`. Used as a reference for native Compose composition, navigation and gesture patterns; no source was copied wholesale.
2. **[Composables](https://composables.com/)** — used as a component/API discovery reference. The app does not import a third-party component library from this site.
3. **[Android Compose components](https://developer.android.com/develop/ui/compose/components)** — Material 3 is the implementation source for the app's navigation, chips, checkboxes, cards and swipe interaction. The actual AndroidX implementations were inspected: [`NavigationBar.kt`](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/NavigationBar.kt), [`Chip.kt`](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Chip.kt), [`Checkbox.kt`](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/Checkbox.kt) and [`SwipeToDismissBox.kt`](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/SwipeToDismissBox.kt).
4. **[Android Compose samples](https://github.com/android/compose-samples)** — cloned and reviewed the [Jetsnack](https://github.com/android/compose-samples/tree/main/Jetsnack) card, scaffold, grid, swipe-dismiss and theme implementations. Used for architectural/design reference only; no sample screen or business logic was copied into Resilio.

No new runtime UI library or chart dependency was added. Existing Material 3 and Material Icons Extended dependencies are reused.

## Component mapping

| UI area | Native implementation | Behaviour |
|---|---|---|
| Home overview | `DashboardBento.kt` using Material 3 `Card` and `Surface` | Screen time is the primary metric; sleep and stress are equal supporting cards; the main card opens the existing usage details flow |
| Bottom navigation | Material 3 `NavigationBar` and `NavigationBarItem` | Five destinations retain the existing selected-tab state and callbacks |
| Analytics range | Material 3 `FilterChip` | Daily, Weekly and Monthly selection retains the existing range state and chart aggregation |
| Screen-time history | `ScreenTimeBarChart` in `ExpressiveComponents.kt` | Native Compose bars, axis labels and Canvas grid lines; tapping a bar selects its day and updates the value summary |
| Check-in trends | Existing native Compose trend rows | Sleep and stress remain based on saved check-in records |
| Completed practice/task | Material 3 `Checkbox` with existing strikethrough treatment | Uses the existing completion callbacks and persistence |
| Swipe action | Material 3 `SwipeToDismissBox` | Swipe-to-delete calls the existing delete callback; only the end-to-start direction is enabled |
| Scheduled task | `DodgeScheduleBadge` | Shows the existing scheduled/later state and start availability; does not change alarm scheduling rules |
| Undo | `FuseUndoBar` | Preserves the existing five-second undo callback and countdown display |
| Advisor | Theme-aware Material 3 `Surface` | Keeps the on-device rule-engine explanation, evidence context and non-medical disclaimer; no fake model confidence is shown |

## Chart design and data integrity

The previous dot/particle bar chart has been removed. It did not communicate magnitude or comparisons clearly. The replacement is a conventional bar chart with:

- a labelled vertical scale and subtle horizontal grid lines;
- consistently sized rounded bars, with the selected day highlighted;
- abbreviated day/date labels and compact duration labels;
- a selected-value readout above the plot;
- tap selection with an accessibility role, click label and content description;
- a no-data state rather than fabricated zero values.

The chart consumes the existing dated usage records. It does not create synthetic values or treat missing dates as zero.

The existing data-window policy is unchanged:

- usage history can retain up to 30 completed days plus today's partial day;
- the Insights chart uses the available records within that 30-day history;
- the Insights analyzer, independent sleep/stress comparisons and personal baseline use a rolling 30-calendar-day window; per-metric baselines still require five valid observations;
- Monthly groups available records into consecutive groups of up to seven and averages those records; it does not infer missing dates.

The Kotlin on-device advisor remains a transparent rule-based expert system. Ask Resilio is an optional user-configured BYOK assistant that explains an aggregate snapshot after consent; it does not replace the rule engine. The separate Plan A Ridge Regression research model is not connected to runtime inference.

## Theme and accessibility

- `ResilioTheme` follows `isSystemInDarkTheme()` and defines explicit light and dark Material 3 color schemes.
- Existing shared Resilio component colors now resolve through `MaterialTheme.colorScheme` rather than fixed dark-only values.
- Navigation, range chips, checkboxes and swipe-to-dismiss use Material 3 controls with their native semantics.
- The chart exposes selection through button semantics and a spoken description for each day.
- No new runtime dependency was introduced for charts, gestures or animation.

## Host-side visual verification

This project now has Android Gradle Plugin Compose screenshot tests using the host-side Compose preview renderer. This is useful for repeatable visual regression checks without requiring a connected phone or booted emulator.

Eight reference screenshots cover:

- Home overview in light and dark themes;
- full Insights screen in light and dark themes;
- isolated screen-time chart in light and dark themes;
- To-do screen in light and dark themes.

Run the screenshot comparison:

```bash
./gradlew testDebugScreenshotTestDefaultTestSuite
```

When intentionally changing the approved visual baseline:

```bash
./gradlew updateDebugScreenshotTestDefaultTestSuite
```

The screenshot test suite is currently an experimental Android Gradle Plugin feature; its version is pinned in `app/build.gradle.kts`. Screenshot tests render Compose previews on the host. They are not a substitute for a live emulator/device test of system bars, real font scaling, alarms or physical gesture feel.

The build environment did not expose `/dev/kvm`, so the Android emulator could not be booted reliably in this container. The project was instead compiled and the actual Compose screens/components were rendered and compared through the screenshot test suite.

## Validation commands

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebugAndroidTest
./gradlew testDebugScreenshotTestDefaultTestSuite
```

`assembleDebugAndroidTest` compiles the instrumentation APK. It does not claim that instrumentation tests were executed on a live Android device.
