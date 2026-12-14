package com.posturepulse.checks

/** Outcome of a single check. */
enum class Status {
    PASS,
    WARN,
    FAIL,
    /** Informational only, never affects the score. */
    INFO,
    /** Android does not let an ordinary app read this. The user must look themselves. */
    MANUAL,
    /** The check tried but the device/OEM blocked the read. */
    UNKNOWN,
}

/** How much a check matters to the overall score. */
enum class Severity(val weight: Int) {
    CRITICAL(10),
    HIGH(6),
    MEDIUM(3),
    LOW(1),
}

enum class Category(val title: String) {
    DEVICE("Device & updates"),
    LOCK("Screen lock & unlock"),
    DEBUG("Developer & debugging"),
    APPS("Apps & special access"),
    PERMISSIONS("App permissions"),
    NETWORK("Network"),
    ACCOUNT("Google account & recovery"),
}

/** A Settings screen (or app screen) the user can jump to to fix a finding. */
data class FixAction(
    val label: String,
    /** Intent actions to try in order; the first one that resolves is used. */
    val intentActions: List<String>,
    /** Optional explicit component (package/class) tried before the actions. */
    val component: Pair<String, String>? = null,
    /** Opens this URL in the browser instead (this app itself never goes online). */
    val url: String? = null,
)

data class AppRef(val label: String, val packageName: String, val detail: String? = null)

data class Finding(
    val id: String,
    val category: Category,
    val title: String,
    val status: Status,
    val severity: Severity,
    /** One-line result, e.g. "Security patch is 212 days old". */
    val summary: String,
    /** Why it matters and what to do, in plain language. */
    val guidance: String,
    val fix: FixAction? = null,
    /** Apps that caused this finding, if any. */
    val apps: List<AppRef> = emptyList(),
)

data class Report(
    val findings: List<Finding>,
    val score: Int,
    val grade: String,
    val scoredCount: Int,
    val manualCount: Int,
    val timestampMillis: Long,
)
