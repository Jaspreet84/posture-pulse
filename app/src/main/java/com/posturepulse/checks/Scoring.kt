package com.posturepulse.checks

/**
 * Weighted score, 0..100.
 *
 * Each scored check contributes its severity weight: PASS earns all of it, WARN half, FAIL none.
 * INFO, MANUAL and UNKNOWN are left out of both sides, so checks Android hides from apps
 * never pull the score down (or up).
 *
 * Any failed CRITICAL check scales the score into the 0..59 range, so a phone with no screen lock
 * can never look "good" on the strength of everything else. It scales rather than caps, so fixing
 * (or breaking) other things still moves the score while a critical problem remains.
 */
object Scoring {
    private const val CRITICAL_FAIL_SCALE = 0.59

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
        var pct = earned / possible * 100
        if (hasCriticalFail(scored)) pct *= CRITICAL_FAIL_SCALE
        return Math.round(pct).toInt()
    }

    fun hasCriticalFail(findings: List<Finding>): Boolean =
        findings.any { it.severity == Severity.CRITICAL && it.status == Status.FAIL }

    /** Roughly how many points this finding costs the overall score (0 if it isn't scored or passes). */
    fun pointsLost(finding: Finding, all: List<Finding>): Int {
        if (finding.status !in SCORED) return 0
        val possible = all.filter { it.status in SCORED }.sumOf { it.severity.weight }.toDouble()
        if (possible == 0.0) return 0
        val w = finding.severity.weight.toDouble()
        val lost = when (finding.status) {
            Status.WARN -> w / 2
            Status.FAIL -> w
            else -> 0.0
        }
        val scale = if (hasCriticalFail(all)) CRITICAL_FAIL_SCALE else 1.0
        return Math.round(lost / possible * 100 * scale).toInt()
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
