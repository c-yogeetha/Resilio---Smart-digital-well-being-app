package com.team.wellbeing.ai

/**
 * Single entry point used by the Android app.
 * collect facts -> forward chain -> constraint-based recommendation -> explanation.
 * Pure Kotlin: no Android imports, so it runs in JVM unit tests.
 */
fun advise(
    rawInput: AdviceInput,
    rules: List<Rule> = defaultRules,
    th: Thresholds = Thresholds()
): AdviceOutput {
    val trace = mutableListOf<String>()
    val input = sanitize(rawInput, trace)

    val missing = buildList {
        if (input.sleepHours == null) add("sleep hours")
        if (input.stress == null) add("stress rating")
        if (input.lateNightMinutes == null) add("late-night phone usage")
        if (input.screenTimeHours == null) add("screen time")
    }

    val facts = deriveBaseFacts(input, th, trace)
    forwardChain(facts, rules, input, trace)

    val insights = buildList {
        if (Fact.P_LateNightShortSleepStress in facts)
            add("Late-night phone use, shorter sleep and higher self-reported stress occurred together in this record.")
        else if (Fact.P_LateNightShortSleep in facts)
            add("Late-night phone use and shorter sleep occurred together in this record.")
        if (Fact.P_HighUsageStudy in facts)
            add("Total phone use is high, but it was marked as mostly study/classes.")
        if (Fact.P_HighUsageNonStudy in facts)
            add("Total phone use is high and not mostly study-related. High usage alone is not treated as harmful.")
        if (Fact.SleepQualityPoor in facts) add("Sleep quality was rated low.")
        if (Fact.FlaggedLateNightUse in facts) add("Some late-night app use was reviewed as unintentional or non-productive, including use that was intentional but not useful.")
    }

    val (rec, rejected) = recommend(Ctx(input, facts, th), trace)

    // Nothing could be concluded AND inputs are missing -> ask for data instead of giving a generic tip.
    if (rec.id == "C6" && missing.isNotEmpty()) {
        trace += "STATUS insufficient data: missing ${missing.joinToString()}"
        return AdviceOutput(
            Status.INSUFFICIENT_DATA, insights,
            Recommendation("C0", "Complete the missing information: ${missing.joinToString()}.", 0,
                "Rules that need this information could not be evaluated, so no recommendation is made."),
            rejected, trace, missing, DISCLAIMER
        )
    }
    val finalInsights = if (insights.isEmpty()) listOf("No pattern was flagged from the information provided.") else insights
    return AdviceOutput(Status.OK, finalInsights, rec, rejected, trace, missing, DISCLAIMER)
}
