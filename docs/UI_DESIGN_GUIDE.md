# Resilio expressive UI redesign

## Design direction

Resilio remains a native Android application built with Kotlin and Jetpack Compose. The redesigned UI uses a near-black base, layered plum surfaces, lavender highlights, soft gradients, spring motion and large rounded cards. Interactions are designed for touch rather than copying hover-only web effects.

The visual reference was the public [Petal Android repository](https://github.com/shreyagarwal72/petal) (reviewed at commit `ba73380`). Petal is a Jetpack Compose / Material 3 Expressive Android application and is licensed under GPL-3.0. It was cloned for design inspection. Resilio uses its general design direction (spring motion, shape hierarchy, restrained dark surfaces and clear touch targets); Petal source files were not copied into Resilio.

[ReactBits](https://reactbits.dev/) is a React component library. Its components are not directly Android-compatible, so the requested patterns below were reimplemented as Kotlin/Compose components. ReactBits' Particle Chart is listed as a Pro component; Resilio uses an independently implemented native particle/dot chart rather than importing that React component.

## Component mapping

| Requested reference | Resilio implementation | Screen / behaviour |
|---|---|---|
| Magic Bento | `DashboardBento.kt` | Home screen: large screen-time card with smaller sleep and stress cards |
| Counter | `AnimatedCounter` and animated Home metric content | Rolls values when counts change, including recorded app count and task progress |
| Particle Chart | `ParticleBarChart` | Insights: animated dot/particle bars for recorded screen-time totals |
| Rubber Segment | `RubberSegmentedControl` | Insights: Daily, Weekly and Monthly range selection |
| Spring Check | `SpringCheckRow` | To-do: spring check state, tick and strike-through for completed practices/tasks |
| Swipe Row | `SwipeRevealRow` | To-do: swipe left to reveal an explicit Delete action |
| Dodge Field | `DodgeScheduleBadge` | To-do: future schedule status gently nudges on touch; it is informational, not a dodging action button |
| Fuse Button | `FuseUndoBar` | To-do: five-second undo window with a shrinking progress fuse after completion |

The reusable native components live in `app/src/main/java/com/team/wellbeing/ui/components/ExpressiveComponents.kt`. The Home Bento layout is in `DashboardBento.kt`.

## Analytics windows and data integrity

- Android usage history is collected for up to 30 completed days plus the current partial day.
- The Insights chart retains up to 30 dated records.
- The existing averages, higher/lower-use comparisons, recommendations and personal baseline retain their 14-day analysis policy.
- Monthly charts group available dated records into consecutive groups of up to seven records and show their average. Missing dates are not treated as zero.
- Daily view displays the latest recorded day; Weekly displays up to seven daily records.
- The Kotlin on-device AI advisor remains a transparent rule-based expert system. The separate Plan A Ridge Regression research model is not connected to the runtime; the card does not invent confidence scores or imply a generative model is running.

## Verification

The redesign was compiled and tested with:

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew assembleDebugAndroidTest
```

The JVM unit tests pass and the debug/instrumentation APKs compile. A live-device interaction/visual check still needs to be performed on a connected Android device or emulator.
