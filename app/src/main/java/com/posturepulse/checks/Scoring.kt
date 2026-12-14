package com.posturepulse.checks

/**
 * Weighted score, 0..100.
 *
 * Each scored check contributes its severity weight: PASS earns all of it, WARN half, FAIL none.
 * INFO, MANUAL and UNKNOWN are left out of both sides, so checks Android hides from apps
 * never pull the score down (or up). Any failed CRITICAL check caps the score at 59 so a
 * phone with no screen lock can never look "good" on the strength of everything else.
 */
object Scoring {
    private const val CRITICAL_FAIL_CAP = 59

    fun score(findings: List<Finding>): Int {
        val scored = findings.filter { it.status in SCORED }
        if (scored.isEmpty()) return 0
        var earned = 0.0
        var possible = 0.0
        for (f in scored) {
            val w = f.severity.weight.toDouble()
            possible += w
            earned += when (f.status) {
                Status.PASS -> w
                Status.WARN -> w / 2
                else -> 0.0
            }
        }
        var result = Math.round(earned / possible * 100).toInt()
        if (scored.any { it.severity == Severity.CRITICAL && it.status == Status.FAIL }) {
            result = minOf(result, CRITICAL_FAIL_CAP)
        }
        return result
    }

    fun grade(score: Int): String = when {
        score >= 90 -> "Strong"
        score >= 75 -> "Good"
        score >= 60 -> "Fair"
        score >= 40 -> "Weak"
        else -> "At risk"
    }

    fun report(findings: List<Finding>, now: Long = System.currentTimeMillis()): Report {
        val s = score(findings)
        return Report(
            findings = findings,
            score = s,
            grade = grade(s),
            scoredCount = findings.count { it.status in SCORED },
            manualCount = findings.count { it.status == Status.MANUAL },
            timestampMillis = now,
        )
    }

    val SCORED = setOf(Status.PASS, Status.WARN, Status.FAIL)
}
