package com.team.wellbeing.ai

internal sealed class Check {
    data class Ok(val reductionMin: Int) : Check()
    data class Reject(val reason: String) : Check()
}

internal data class Ctx(val input: AdviceInput, val facts: Set<Fact>, val th: Thresholds)

/** A recommendation "frame": slots for what it needs, its priority, its hard constraints and its text. */
internal data class Candidate(
    val id: String,
    val priority: Int,
    val requires: Fact?,                         // null = always applicable
    val check: (Ctx) -> Check,                   // hard constraints (may fix the reduction amount)
    val action: (Ctx, Int) -> String,
    val explain: (Ctx, Int) -> String
)

private fun f1(d: Double?) = d?.let { String.format("%.1f", it) } ?: "n/a"
private fun floorToStep(x: Int, step: Int) = (x / step) * step

internal val candidates: List<Candidate> = listOf(
    Candidate(
        id = "C7", priority = 6, requires = Fact.FlaggedLateNightUse,
        check = { Check.Ok(0) },
        action = { _, _ -> "Review the late-night apps you marked as unintentional or not productive. Try setting a stopping point or replacing that activity with something that supports your priorities." },
        explain = { c, _ ->
            "You reviewed ${c.input.flaggedLateNightMinutes} late-night minutes as unintentional or non-productive. Intentional use can still be flagged when it was not useful to you. This is a reflection prompt, not a judgement about the app or the person."
        }
    ),
    Candidate(
        id = "C1", priority = 5, requires = Fact.P_LateNightShortSleep,
        check = { c ->
            val k = c.input.constraints
            when {
                k.protectStudyUse && c.input.mainPurpose == Purpose.STUDY ->
                    Check.Reject("you marked today's use as study and 'protect study use' is on")
                else -> {
                    val r = floorToStep(minOf(k.maxReductionMin, c.input.lateNightMinutes ?: 0), c.th.minReductionStepMin)
                    if (r < c.th.minReductionStepMin)
                        Check.Reject("your maximum reduction (${k.maxReductionMin} min) allows less than the ${c.th.minReductionStepMin}-minute minimum step")
                    else Check.Ok(r)
                }
            }
        },
        action = { _, r -> "Try reducing non-essential late-night phone use by about $r minutes." },
        explain = { c, r ->
            "Late-night use was ${c.input.lateNightMinutes} min (threshold ${c.th.lateNightHighMin}) and sleep was " +
            "${f1(c.input.sleepHours)} h (your target ${f1(c.input.constraints.sleepTargetHours)} h) in the same record. " +
            "The suggestion is capped at your limit of ${c.input.constraints.maxReductionMin} min, so it is $r min. " +
            "This is an observed association, not proof that phone use caused the shorter sleep."
        }
    ),
    Candidate(
        id = "C2", priority = 3, requires = Fact.SleepShort,
        check = { Check.Ok(0) },
        action = { _, _ -> "Try keeping a consistent bedtime and wake-up time; no change to phone use is suggested." },
        explain = { c, _ ->
            val base = "Sleep was ${f1(c.input.sleepHours)} h, below your target of ${f1(c.input.constraints.sleepTargetHours)} h. "
            if (Fact.P_LateNightShortSleep in c.facts)
                base + "Late-night use was also high, but a phone-use reduction is not suggested within your limits."
            else
                base + "No late-night phone pattern was flagged from the data available. This does not show whether phone use is or is not related to your sleep."
        }
    ),
    Candidate(
        id = "C3", priority = 3, requires = Fact.P_HighUsageStudy,
        check = { Check.Ok(0) },
        action = { _, _ -> "No reduction suggested. Consider short breaks between study or class sessions." },
        explain = { c, _ ->
            "Total phone use was ${f1(c.input.screenTimeHours)} h, but you marked it as mostly study/classes, " +
            "so high usage is not treated as a concern by itself."
        }
    ),
    Candidate(
        id = "C4", priority = 2, requires = Fact.P_HighUsageNonStudy,
        check = { Check.Ok(0) },
        action = { _, _ -> "No reduction suggested from usage alone. Notice whether this time matches how you want to spend it." },
        explain = { c, _ ->
            "Total phone use was ${f1(c.input.screenTimeHours)} h. High usage alone is not treated as harmful; " +
            "keep logging to see whether it appears together with shorter sleep or higher stress."
        }
    ),
    Candidate(
        id = "C5", priority = 3, requires = Fact.StressHigh,
        check = { Check.Ok(0) },
        action = { _, _ -> "Your stress rating is high today. If this keeps up, consider talking to someone you trust or a campus counsellor." },
        explain = { c, _ ->
            "You rated stress ${c.input.stress}/10 (project threshold ${c.th.stressHigh}). This app cannot identify the causes of stress or assess your wellbeing."
        }
    ),
    Candidate(
        id = "C6", priority = 0, requires = null,
        check = { Check.Ok(0) },
        action = { _, _ -> "No pattern flagged. Keep logging daily to build a clearer picture." },
        explain = { _, _ -> "None of the project rules matched the information provided." }
    )
)

/** Constraint-based selection: keep candidates that are applicable AND satisfy hard constraints, take highest priority. */
internal fun recommend(ctx: Ctx, trace: MutableList<String>): Pair<Recommendation, List<Rejected>> {
    data class Feasible(val c: Candidate, val reduction: Int)
    val rejected = mutableListOf<Rejected>()
    val feasible = mutableListOf<Feasible>()
    for (c in candidates) {
        if (c.requires != null && c.requires !in ctx.facts) continue
        when (val chk = c.check(ctx)) {
            is Check.Ok -> feasible += Feasible(c, chk.reductionMin)
            is Check.Reject -> { rejected += Rejected(c.id, chk.reason); trace += "CONSTRAINT rejected ${c.id}: ${chk.reason}" }
        }
    }
    val best = feasible.maxByOrNull { it.c.priority }!!      // C6 is always feasible
    feasible.filter { it !== best && it.c.id != "C6" }
        .forEach { rejected += Rejected(it.c.id, "lower priority (${it.c.priority}) than ${best.c.id} (${best.c.priority})") }
    trace += "SELECT ${best.c.id} (priority ${best.c.priority}, reduction ${best.reduction} min)"
    return Recommendation(best.c.id, best.c.action(ctx, best.reduction), best.reduction, best.c.explain(ctx, best.reduction)) to rejected
}
