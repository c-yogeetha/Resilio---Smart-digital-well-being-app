package com.team.wellbeing.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsageMergePolicyTest {
    private fun snapshot(
        millis: Long,
        status: UsageObservationStatus = UsageObservationStatus.PARTIAL,
        version: Int = 1,
        date: String = "2026-12-15"
    ) = DailyUsageSnapshot(
        dateKey = date,
        totalForegroundMillis = millis,
        appsWithUsage = 2,
        sampledAtMillis = 100L,
        observationStatus = status,
        collectorVersion = version
    )

    @Test
    fun nullIncomingDoesNotCreateOrReplaceAnObservation() {
        assertEquals(
            UsageMergeDecision(UsageMergeAction.NO_OP),
            mergeUsage(existing = null, incoming = null, isToday = false, isFullyCovered = true)
        )
        val existing = snapshot(3_600_000L, UsageObservationStatus.COMPLETE)
        val decision = mergeUsage(existing, null, isToday = false, isFullyCovered = false)
        assertEquals(UsageMergeAction.NO_OP, decision.action)
        assertNull(decision.snapshot)
    }

    @Test
    fun fullyCoveredPastDayInsertsCompleteWhenNoRowExists() {
        val decision = mergeUsage(null, snapshot(2_000L), isToday = false, isFullyCovered = true)
        assertEquals(UsageMergeAction.WRITE, decision.action)
        assertEquals(UsageObservationStatus.COMPLETE, decision.snapshot?.observationStatus)
    }

    @Test
    fun fullyCoveredPastDayReplacesPartialObservation() {
        val existing = snapshot(4_000L, UsageObservationStatus.PARTIAL)
        val decision = mergeUsage(existing, snapshot(3_000L), isToday = false, isFullyCovered = true)
        assertEquals(UsageMergeAction.WRITE, decision.action)
        assertEquals(UsageObservationStatus.COMPLETE, decision.snapshot?.observationStatus)
        assertEquals(3_000L, decision.snapshot?.totalForegroundMillis)
    }

    @Test
    fun fullyCoveredPastDayReplacesCompleteFromOlderCollectorVersion() {
        val existing = snapshot(4_000L, UsageObservationStatus.COMPLETE, version = 1)
        val decision = mergeUsage(existing, snapshot(3_000L, version = 2), isToday = false, isFullyCovered = true)
        assertEquals(UsageMergeAction.WRITE, decision.action)
        assertEquals(2, decision.snapshot?.collectorVersion)
        assertEquals(UsageObservationStatus.COMPLETE, decision.snapshot?.observationStatus)
    }

    @Test
    fun fullyCoveredPastDayKeepsCompleteFromSameOrNewerCollectorVersion() {
        val existing = snapshot(4_000L, UsageObservationStatus.COMPLETE, version = 2)
        val decision = mergeUsage(existing, snapshot(3_000L, version = 2), isToday = false, isFullyCovered = true)
        assertEquals(UsageMergeAction.KEEP, decision.action)
        assertNull(decision.snapshot)
    }

    @Test
    fun incompleteCoverageNeverReplacesCompleteObservation() {
        val existing = snapshot(4_000L, UsageObservationStatus.COMPLETE)
        val decision = mergeUsage(existing, snapshot(8_000L), isToday = false, isFullyCovered = false)
        assertEquals(UsageMergeAction.KEEP, decision.action)
        assertNull(decision.snapshot)
    }

    @Test
    fun incompleteCoverageInsertsPartialWhenNoRowExists() {
        val decision = mergeUsage(null, snapshot(2_000L), isToday = false, isFullyCovered = false)
        assertEquals(UsageMergeAction.WRITE, decision.action)
        assertEquals(UsageObservationStatus.PARTIAL, decision.snapshot?.observationStatus)
    }

    @Test
    fun incompleteCoverageKeepsLargerPartialTotal() {
        val existing = snapshot(5_000L, UsageObservationStatus.PARTIAL)
        val decision = mergeUsage(existing, snapshot(4_000L), isToday = false, isFullyCovered = false)
        assertEquals(UsageMergeAction.KEEP, decision.action)
    }

    @Test
    fun incompleteCoverageReplacesPartialOnlyWhenNewLowerBoundIsLarger() {
        val existing = snapshot(4_000L, UsageObservationStatus.PARTIAL)
        val decision = mergeUsage(existing, snapshot(5_000L), isToday = false, isFullyCovered = false)
        assertEquals(UsageMergeAction.WRITE, decision.action)
        assertEquals(5_000L, decision.snapshot?.totalForegroundMillis)
        assertEquals(UsageObservationStatus.PARTIAL, decision.snapshot?.observationStatus)
    }

    @Test
    fun todayAlwaysUpsertsAsPartial() {
        val existing = snapshot(5_000L, UsageObservationStatus.COMPLETE)
        val decision = mergeUsage(existing, snapshot(1_000L), isToday = true, isFullyCovered = true)
        assertEquals(UsageMergeAction.WRITE, decision.action)
        assertEquals(UsageObservationStatus.PARTIAL, decision.snapshot?.observationStatus)
    }
}
