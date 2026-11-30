package com.team.wellbeing.ai

/** Knowledge representation: every fact is a named proposition. P_* facts are derived by rules. */
enum class Fact {
    LateNightHigh, LateNightNotHigh,
    SleepShort, SleepAdequate, SleepQualityPoor,
    StressHigh, StressNotHigh,
    HighUsage, UsageNotHigh,
    PurposeMostlyStudy, PurposeNotMostlyStudy,
    // derived patterns
    P_LateNightShortSleep, P_LateNightShortSleepStress,
    P_HighUsageStudy, P_HighUsageNonStudy, FlaggedLateNightUse
}

/** Project-defined thresholds (NOT clinical). Show them in the UI as "project-defined". */
data class Thresholds(
    val lateNightHighMin: Int = 60,       // >= this many late-night minutes
    val highUsageHours: Double = 6.0,     // >= this many total hours
    val stressHigh: Int = 7,              // >= 7 on the 1..10 scale
    val sleepQualityPoorMax: Int = 2,     // <= 2 on the 1..5 scale
    val minReductionStepMin: Int = 5      // smallest reduction worth suggesting
)

/** A Horn-clause rule: IF all conditions hold THEN derive one new fact. */
data class Rule(
    val id: String,
    val ifAll: Set<Fact>,
    val then: Fact,
    val evidence: (AdviceInput) -> String   // prints the real numbers in the explanation trace
)

private fun fmt(d: Double?) = d?.let { String.format("%.1f", it) } ?: "n/a"

val defaultRules: List<Rule> = listOf(
    Rule("R1", setOf(Fact.LateNightHigh, Fact.SleepShort), Fact.P_LateNightShortSleep) {
        "late-night use ${it.lateNightMinutes} min, sleep ${fmt(it.sleepHours)} h (target ${fmt(it.constraints.sleepTargetHours)} h)"
    },
    // Chained rule: its condition is a fact derived by R1 (this is what makes it forward chaining).
    Rule("R2", setOf(Fact.P_LateNightShortSleep, Fact.StressHigh), Fact.P_LateNightShortSleepStress) {
        "R1 pattern plus self-reported stress ${it.stress}/10"
    },
    Rule("R3", setOf(Fact.HighUsage, Fact.PurposeMostlyStudy), Fact.P_HighUsageStudy) {
        "screen time ${fmt(it.screenTimeHours)} h, purpose marked study"
    },
    Rule("R4", setOf(Fact.HighUsage, Fact.PurposeNotMostlyStudy), Fact.P_HighUsageNonStudy) {
        "screen time ${fmt(it.screenTimeHours)} h, purpose ${it.mainPurpose}"
    }
)

/** Turns raw inputs into base facts. A missing/invalid input creates NEITHER fact of its pair. */
internal fun deriveBaseFacts(
    inp: AdviceInput, th: Thresholds, trace: MutableList<String>
): MutableSet<Fact> {
    val f = mutableSetOf<Fact>()
    fun add(fact: Fact, why: String) { f += fact; trace += "FACT ${fact.name}: $why" }

    inp.lateNightMinutes?.let {
        if (it >= th.lateNightHighMin) add(Fact.LateNightHigh, "late-night $it min >= ${th.lateNightHighMin}")
        else add(Fact.LateNightNotHigh, "late-night $it min < ${th.lateNightHighMin}")
    }
    inp.sleepHours?.let {
        val t = inp.constraints.sleepTargetHours
        if (it < t) add(Fact.SleepShort, "sleep ${fmt(it)} h < target ${fmt(t)} h")
        else add(Fact.SleepAdequate, "sleep ${fmt(it)} h >= target ${fmt(t)} h")
    }
    inp.sleepQuality?.let {
        if (it <= th.sleepQualityPoorMax) add(Fact.SleepQualityPoor, "sleep quality $it/5")
    }
    inp.stress?.let {
        if (it >= th.stressHigh) add(Fact.StressHigh, "stress $it/10 >= ${th.stressHigh}")
        else add(Fact.StressNotHigh, "stress $it/10 < ${th.stressHigh}")
    }
    inp.flaggedLateNightMinutes?.let {
        if (it > 0) add(Fact.FlaggedLateNightUse, "$it late-night minutes were reviewed as unintentional or non-productive")
    }
    inp.screenTimeHours?.let {
        if (it >= th.highUsageHours) add(Fact.HighUsage, "screen time ${fmt(it)} h >= ${th.highUsageHours} h")
        else add(Fact.UsageNotHigh, "screen time ${fmt(it)} h < ${th.highUsageHours} h")
    }
    when (inp.mainPurpose) {
        Purpose.STUDY -> add(Fact.PurposeMostlyStudy, "user marked purpose as study/classes")
        Purpose.MIXED, Purpose.LEISURE -> add(Fact.PurposeNotMostlyStudy, "user marked purpose as ${inp.mainPurpose}")
        Purpose.UNKNOWN -> {}
    }
    return f
}

/** Rejects physically impossible values instead of reasoning on them. */
internal fun sanitize(inp: AdviceInput, trace: MutableList<String>): AdviceInput {
    fun <T : Comparable<T>> ok(name: String, v: T?, lo: T, hi: T): T? =
        if (v != null && (v < lo || v > hi)) { trace += "IGNORED invalid $name=$v (allowed $lo..$hi)"; null } else v
    return inp.copy(
        screenTimeHours = ok("screenTimeHours", inp.screenTimeHours, 0.0, 24.0),
        lateNightMinutes = ok("lateNightMinutes", inp.lateNightMinutes, 0, 960),
        sleepHours = ok("sleepHours", inp.sleepHours, 0.0, 24.0),
        sleepQuality = ok("sleepQuality", inp.sleepQuality, 1, 5),
        stress = ok("stress", inp.stress, 1, 10),
        flaggedLateNightMinutes = ok("flaggedLateNightMinutes", inp.flaggedLateNightMinutes, 0, 390)
    )
}
