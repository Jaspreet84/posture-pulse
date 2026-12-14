package com.posturepulse.checks

/**
 * Things that matter a lot but that Android deliberately hides from ordinary apps.
 * We're upfront about it: these never affect the score, and each one links to where the user can look.
 */
object ManualChecks {
    fun all(): List<Finding> = listOf(
        Finding(
            id = "play_protect",
            category = Category.APPS,
            title = "Google Play Protect",
            status = Status.MANUAL,
            severity = Severity.HIGH,
            summary = "Apps can't read whether Play Protect is on",
            guidance = "Play Protect scans apps for malware, including ones you sideload. Open it and make sure " +
                "\"Scan apps with Play Protect\" is on, then tap Scan. While you're in the Play Store, also turn on " +
                "automatic app updates (Profile > Settings > Network preferences).",
            fix = Links.playProtect,
        ),
        Finding(
            id = "find_my_device",
            category = Category.ACCOUNT,
            title = "Find My Device / theft protection",
            status = Status.MANUAL,
            severity = Severity.MEDIUM,
            summary = "Apps can't read whether Find My Device is on",
            guidance = "Find My Device lets you locate, lock or erase a lost phone. On Android 15+ also switch on " +
                "Theft Detection Lock and Offline Device Lock under Settings > Google > Theft protection.",
            fix = Links.findMyDevice,
        ),
        Finding(
            id = "google_account",
            category = Category.ACCOUNT,
            title = "Google account security",
            status = Status.MANUAL,
            severity = Severity.HIGH,
            summary = "Run Google's Security Checkup (opens in your browser)",
            guidance = "Your Google account unlocks your backups, passwords and Find My Device. Turn on 2-Step " +
                "Verification (a passkey or authenticator app beats SMS), review signed-in devices and remove " +
                "third-party apps you no longer use. This app never sees your account; the link just opens your browser.",
            fix = Links.googleSecurityCheckup,
        ),
        Finding(
            id = "backup",
            category = Category.ACCOUNT,
            title = "Backup",
            status = Status.MANUAL,
            severity = Severity.LOW,
            summary = "Apps can't read whether backup is on",
            guidance = "A current backup means a lost or wiped phone costs you hardware, not your photos and " +
                "messages. Check that Google One / device backup ran recently.",
            fix = Links.backup,
        ),
        Finding(
            id = "sim_lock",
            category = Category.LOCK,
            title = "SIM PIN",
            status = Status.MANUAL,
            severity = Severity.LOW,
            summary = "Apps can't read whether your SIM is PIN-locked",
            guidance = "A SIM PIN stops a thief moving your SIM to another phone to receive your SMS login codes. " +
                "It's usually under Security > More security settings > SIM card lock. Have your carrier's PUK " +
                "handy before turning it on.",
            fix = Links.simLock,
        ),
    )
}
