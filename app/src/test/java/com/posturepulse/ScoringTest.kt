package com.posturepulse

import com.posturepulse.checks.Category
import com.posturepulse.checks.Finding
import com.posturepulse.checks.Scoring
import com.posturepulse.checks.Severity
import com.posturepulse.checks.Status
import org.junit.Assert.assertEquals
import org.junit.Test

class ScoringTest {
    private fun f(status: Status, severity: Severity, id: String = "${status}_${severity}_${Math.random()}") =
        Finding(id, Category.DEVICE, id, status, severity, "", "")

    @Test fun allPassIs100() {
        assertEquals(100, Scoring.score(listOf(f(Status.PASS, Severity.HIGH), f(Status.PASS, Severity.LOW))))
    }

    @Test fun warnEarnsHalf() {
        assertEquals(50, Scoring.score(listOf(f(Status.WARN, Severity.MEDIUM))))
    }

    @Test fun weightsBySeverity() {
        // PASS high (6/6) + FAIL low (0/1) = 6/7 = 86
        assertEquals(86, Scoring.score(listOf(f(Status.PASS, Severity.HIGH), f(Status.FAIL, Severity.LOW))))
    }

    @Test fun manualInfoAndUnknownAreIgnored() {
        val base = listOf(f(Status.PASS, Severity.HIGH))
        val extra = base + f(Status.MANUAL, Severity.CRITICAL) + f(Status.UNKNOWN, Severity.HIGH) + f(Status.INFO, Severity.LOW)
        assertEquals(Scoring.score(base), Scoring.score(extra))
    }

    @Test fun criticalFailCapsScore() {
        val findings = List(20) { f(Status.PASS, Severity.HIGH, "p$it") } + f(Status.FAIL, Severity.CRITICAL)
        assertEquals(59, Scoring.score(findings))
    }

    @Test fun emptyIsZero() {
        assertEquals(0, Scoring.score(emptyList()))
    }

    @Test fun grades() {
        assertEquals("Strong", Scoring.grade(95))
        assertEquals("Good", Scoring.grade(80))
        assertEquals("Fair", Scoring.grade(65))
        assertEquals("Weak", Scoring.grade(45))
        assertEquals("At risk", Scoring.grade(10))
    }
}
