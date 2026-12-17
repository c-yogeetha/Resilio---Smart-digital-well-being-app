package com.team.wellbeing.data

/**
 * A persisted total is written only when the current collection has enough evidence
 * to improve it. A partial observation is a lower bound, never a replacement for
 * a complete observation.
 */
internal enum class UsageMergeAction {
    WRITE,
    KEEP,
    NO_OP
}

internal data class UsageMergeDecision(
    val action: UsageMergeAction,
    val snapshot: DailyUsageSnapshot? = null
)

/**
 * Pure merge policy for one local calendar day.
 *
 * [incoming] is null when Android returned no events or its query was unavailable.
 * In either case the existing value must be left untouched.
 */
internal fun mergeUsage(
    existing: DailyUsageSnapshot?,
    incoming: DailyUsageSnapshot?,
    isToday: Boolean,
    isFullyCovered: Boolean
): UsageMergeDecision {
    if (incoming == null) return UsageMergeDecision(UsageMergeAction.NO_OP)

    if (isToday) {
        return UsageMergeDecision(
            UsageMergeAction.WRITE,
            incoming.copy(observationStatus = UsageObservationStatus.PARTIAL)
        )
    }

    if (isFullyCovered) {
        val complete = incoming.copy(observationStatus = UsageObservationStatus.COMPLETE)
        val existingIsCurrentComplete =
            existing?.observationStatus == UsageObservationStatus.COMPLETE &&
                existing.collectorVersion >= complete.collectorVersion
        return if (existingIsCurrentComplete) {
            UsageMergeDecision(UsageMergeAction.KEEP)
        } else {
            UsageMergeDecision(UsageMergeAction.WRITE, complete)
        }
    }

    // Incomplete event coverage cannot invalidate a known complete day.
    if (existing?.observationStatus == UsageObservationStatus.COMPLETE) {
        return UsageMergeDecision(UsageMergeAction.KEEP)
    }

    val partial = incoming.copy(observationStatus = UsageObservationStatus.PARTIAL)
    // PARTIAL and LEGACY_UNVERIFIED values are lower bounds. Keep the larger one.
    return if (existing != null && existing.totalForegroundMillis >= partial.totalForegroundMillis) {
        UsageMergeDecision(UsageMergeAction.KEEP)
    } else {
        UsageMergeDecision(UsageMergeAction.WRITE, partial)
    }
}
