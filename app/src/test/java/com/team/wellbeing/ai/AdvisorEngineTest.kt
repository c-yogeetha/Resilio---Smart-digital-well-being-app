package com.team.wellbeing.ai

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull

class AdvisorEngineTest {

    // Scenario-1 style base record: high late-night use + short sleep + high stress
    private fun base(
        screen: Double? = 6.2, late: Int? = 85, sleep: Double? = 5.8, quality: Int? = 2, stress: Int? = 7,
        purpose: Purpose = Purpose.LEISURE, k: UserConstraints = UserConstraints()
    ) = AdviceInput(screen, late, sleep, quality, stress, purpose, "TEST", k)

    private fun AdviceOutput.traceHas(s: String) = trace.any { it.contains(s) }

    @Test fun s1_highLateNightAndShortSleep_recommendsReduction() {
        val out = advise(base())
        assertEquals(Status.OK, out.status)
        assertEquals("C1", out.recommendation!!.id)
        assertEquals(15, out.recommendation!!.reductionMin)
        assertTrue(out.traceHas("RULE R1 fired"))
        assertTrue(out.traceHas("RULE R2 fired"))
        assertTrue(out.insights.any { it.contains("stress") })
        assertTrue(out.recommendation!!.explanation.contains("85"))        // real numbers shown
        assertTrue(out.recommendation!!.explanation.contains("not proof"))  // association wording
    }

    @Test fun s2_highUsageStudy_noReduction() {
        val out = advise(base(screen = 7.5, late = 20, sleep = 7.5, quality = 4, stress = 4, purpose = Purpose.STUDY))
        assertEquals("C3", out.recommendation!!.id)
        assertEquals(0, out.recommendation!!.reductionMin)
        assertTrue(out.traceHas("RULE R3 fired"))
        assertFalse(out.traceHas("RULE R1 fired"))
    }

    @Test fun s3_normalUsageAdequateSleep_noPattern() {
        val out = advise(base(screen = 3.0, late = 10, sleep = 8.0, quality = 4, stress = 3, purpose = Purpose.MIXED))
        assertEquals("C6", out.recommendation!!.id)
        assertEquals(0, out.recommendation!!.reductionMin)
        assertTrue(out.insights.first().contains("No pattern"))
    }

    @Test fun s4_neverExceedsUserMaximumAndUsesFiveMinuteSteps() {
        fun red(max: Int) = advise(base(k = UserConstraints(maxReductionMin = max))).recommendation!!.reductionMin
        assertEquals(15, red(15))
        assertEquals(10, red(10))
        assertEquals(20, red(20))
        assertEquals(5, red(7))      // 7 -> floor to 5
        for (m in 5..40) assertTrue(red(m) <= m && red(m) % 5 == 0)
    }

    @Test fun s4b_reductionLimitedByObservedLateNightMinutes() {
        val out = advise(base(late = 62, k = UserConstraints(maxReductionMin = 30)))  // only 62 min observed
        assertEquals(30, out.recommendation!!.reductionMin)
        val out2 = advise(base(late = 62, k = UserConstraints(maxReductionMin = 90)))
        assertEquals(60, out2.recommendation!!.reductionMin)                          // floor5(min(90,62))
    }

    @Test fun s4c_limitBelowMinimumStep_c1RejectedAndFallbackShown() {
        val out = advise(base(k = UserConstraints(maxReductionMin = 3)))
        assertEquals("C2", out.recommendation!!.id)
        assertEquals(0, out.recommendation!!.reductionMin)
        assertTrue(out.rejected.any { it.candidateId == "C1" })
    }

    @Test fun s5_studyUseProtected_c1RejectedWithReason() {
        val out = advise(base(purpose = Purpose.STUDY))
        assertEquals("C2", out.recommendation!!.id)
        val r = out.rejected.first { it.candidateId == "C1" }
        assertTrue(r.reason.contains("study"))
        // user turns protection off -> reduction allowed again
        val off = advise(base(purpose = Purpose.STUDY, k = UserConstraints(protectStudyUse = false)))
        assertEquals("C1", off.recommendation!!.id)
    }

    @Test fun s6a_missingSleep_noSleepRuleAndNoFabrication() {
        val out = advise(base(sleep = null, stress = 5, screen = 3.0))
        assertEquals(Status.INSUFFICIENT_DATA, out.status)
        assertEquals("C0", out.recommendation!!.id)
        assertTrue(out.missingInputs.contains("sleep hours"))
        assertFalse(out.traceHas("RULE R1 fired"))
    }

    @Test fun s6b_missingSleepButHighStress_stillGivesNeutralStressNote() {
        val out = advise(base(sleep = null, stress = 9))
        assertEquals(Status.OK, out.status)
        assertEquals("C5", out.recommendation!!.id)
        assertTrue(out.missingInputs.contains("sleep hours"))
    }

    @Test fun s6c_missingStress_r2CannotFire() {
        val out = advise(base(stress = null))
        assertTrue(out.traceHas("RULE R1 fired"))
        assertFalse(out.traceHas("RULE R2 fired"))
        assertEquals("C1", out.recommendation!!.id)
    }

    @Test fun s7_highNonStudyUsage_observationOnly() {
        val out = advise(base(screen = 8.0, late = 10, sleep = 7.5, quality = 4, stress = 4, purpose = Purpose.LEISURE))
        assertEquals("C4", out.recommendation!!.id)
        assertEquals(0, out.recommendation!!.reductionMin)
    }

    @Test fun s8_shortSleepButLowLateNight_noCausalClaimEitherWay() {
        val out = advise(base(screen = 3.0, late = 10, sleep = 5.0, quality = 3, stress = 4, purpose = Purpose.MIXED))
        assertEquals("C2", out.recommendation!!.id)
        val e = out.recommendation!!.explanation
        assertTrue(e.contains("does not show"))
        assertFalse(e.contains("unrelated"))
        assertFalse(e.contains("not caused"))
    }

    @Test fun invalidValuesAreTreatedAsMissing() {
        val out = advise(base(stress = 11, sleep = -2.0))
        assertTrue(out.missingInputs.containsAll(listOf("stress rating", "sleep hours")))
        assertTrue(out.traceHas("IGNORED invalid"))
    }

    @Test fun forwardChainingDoesNotDependOnRuleOrder() {
        val a = advise(base(), rules = defaultRules)
        val b = advise(base(), rules = defaultRules.reversed())
        assertEquals(a.recommendation!!.id, b.recommendation!!.id)
        assertTrue(b.traceHas("RULE R2 fired"))
    }

    @Test fun everyOutputCarriesDisclaimerAndExplanation() {
        val inputs = listOf(base(), base(sleep = null), base(screen = 8.0, purpose = Purpose.STUDY))
        for (i in inputs) {
            val o = advise(i)
            assertEquals(DISCLAIMER, o.disclaimer)
            assertNotNull(o.recommendation)
            assertTrue(o.recommendation!!.explanation.isNotBlank())
            assertTrue(o.trace.isNotEmpty())
        }
    }
}
