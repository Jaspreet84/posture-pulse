package com.posturepulse.checks

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationManagerCompat

/** Checks about installed apps: special access, sideloading and risky runtime permissions. */
class AppChecks(private val ctx: Context) {

    private val pm: PackageManager = ctx.packageManager
    private val self = ctx.packageName

    /** Every installed package with permission info, minus this app. */
    private val packages: List<PackageInfo> by lazy {
        @Suppress("DEPRECATION")
        runCatching { pm.getInstalledPackages(PackageManager.GET_PERMISSIONS) }
            .getOrDefault(emptyList())
            .filter { it.packageName != self && it.applicationInfo != null }
    }

    /** Apps the user installed. Preinstalled system apps (and their updates) are left out. */
    private val userApps: List<PackageInfo> by lazy {
        packages.filter { !isSystem(it.applicationInfo!!) }
    }

    fun all(): List<Finding> = listOfNotNull(
        accessibilityServices(),
        notificationListeners(),
        deviceAdmins(),
        unknownSources(),
        sideloadedApps(),
        specialAccess(
            id = "overlay", op = "android:system_alert_window", title = "Display over other apps",
            severity = Severity.MEDIUM, warnAbove = 2, fix = Links.overlay,
            guidance = "Apps that draw over other apps can fake login screens or hide what you're really tapping " +
                "(a classic banking-malware trick). Only chat heads, screen dimmers and similar tools need it.",
        ),
        specialAccess(
            id = "usage_access", op = "android:get_usage_stats", title = "Usage access",
            severity = Severity.MEDIUM, warnAbove = 2, fix = Links.usageAccess,
            guidance = "Usage access reveals which apps you open and when. Keep it for screen-time or battery tools " +
                "you trust; remove it from anything else.",
        ),
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) specialAccess(
            id = "all_files", op = "android:manage_external_storage", title = "All-files access",
            severity = Severity.MEDIUM, warnAbove = 2, fix = Links.allFiles,
            guidance = "All-files access lets an app read every photo, download and document on shared storage. " +
                "File managers and backup tools need it; most other apps don't.",
        ) else null,
    ) + permissionChecks()

    // ---- Special access ----------------------------------------------------------------------

    private fun accessibilityServices(): Finding {
        val am = ctx.getSystemService(AccessibilityManager::class.java)
        val services = runCatching {
            am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).orEmpty()
        }.getOrDefault(emptyList())
        val thirdParty = services.mapNotNull { it.resolveInfo?.serviceInfo }
            .filter { !isSystem(it.applicationInfo) }
            .map { AppRef(label(it.applicationInfo), it.packageName, it.loadLabel(pm).toString()) }
            .distinctBy { it.packageName }
        return Finding(
            id = "accessibility",
            category = Category.APPS,
            title = "Accessibility services",
            status = if (thirdParty.isEmpty()) Status.PASS else Status.WARN,
            severity = Severity.HIGH,
            summary = if (thirdParty.isEmpty()) "No third-party accessibility services are on"
            else "${thirdParty.size} third-party app(s) can read and control your screen",
            guidance = "An accessibility service can see everything on screen (including passwords as you type) and " +
                "tap buttons for you. It's the #1 permission abused by Android banking trojans. Keep it only for " +
                "apps you truly rely on, such as password managers or genuine assistive tools.",
            fix = Links.accessibility,
            apps = thirdParty,
        )
    }

    private fun notificationListeners(): Finding {
        val pkgs = runCatching { NotificationManagerCompat.getEnabledListenerPackages(ctx) }.getOrNull()
            ?: return Finding(
                "notification_access", Category.APPS, "Notification access", Status.UNKNOWN, Severity.HIGH,
                "Could not read which apps have notification access", NOTIF_GUIDANCE, Links.notificationAccess,
            )
        val apps = pkgs.mapNotNull { appInfo(it) }.filter { !isSystem(it) }.map { AppRef(label(it), it.packageName) }
        return Finding(
            id = "notification_access",
            category = Category.APPS,
            title = "Notification access",
            status = when {
                apps.isEmpty() -> Status.PASS
                apps.size <= 2 -> Status.WARN
                else -> Status.FAIL
            },
            severity = Severity.HIGH,
            summary = if (apps.isEmpty()) "No third-party apps read your notifications"
            else "${apps.size} app(s) can read all your notifications",
            guidance = NOTIF_GUIDANCE,
            fix = Links.notificationAccess,
            apps = apps,
        )
    }

    private fun deviceAdmins(): Finding {
        val dpm = ctx.getSystemService(DevicePolicyManager::class.java)
        val admins = runCatching { dpm?.activeAdmins.orEmpty() }.getOrDefault(emptyList())
        val apps = admins.mapNotNull { appInfo(it.packageName) }
            .filter { !isSystem(it) }
            .map { AppRef(label(it), it.packageName) }
            .distinctBy { it.packageName }
        return Finding(
            id = "device_admin",
            category = Category.APPS,
            title = "Device admin apps",
            status = if (apps.isEmpty()) Status.PASS else Status.WARN,
            severity = Severity.MEDIUM,
            summary = if (apps.isEmpty()) "No third-party device admin apps"
            else "${apps.size} third-party app(s) have device admin rights",
            guidance = "Device admin apps can lock or wipe the phone and are hard to uninstall. Work profiles and " +
                "Find My Device legitimately use it; anything you don't recognise should be deactivated and removed.",
            fix = Links.deviceAdmin,
            apps = apps,
        )
    }

    private fun unknownSources(): Finding {
        // Include preinstalled apps too: Files by Google, Chrome and OEM file managers ship as system apps,
        // and they are exactly the ones people switch this on for. Skip the app stores and the system
        // package installer, which install apps by design.
        val candidates = packages.filter {
            it.requests(Manifest.permission.REQUEST_INSTALL_PACKAGES) && it.packageName !in INSTALLER_EXEMPT
        }
        var readFailed = false
        val allowed = candidates.filter { p ->
            when (appOpMode("android:request_install_packages", p)) {
                AppOpsManager.MODE_ALLOWED -> true
                null -> { readFailed = true; false }
                else -> false
            }
        }.map { AppRef(label(it.applicationInfo!!), it.packageName) }
        val status = when {
            allowed.isNotEmpty() -> if (allowed.size == 1) Status.WARN else Status.FAIL
            readFailed -> Status.UNKNOWN
            else -> Status.PASS
        }
        return Finding(
            id = "unknown_sources",
            category = Category.APPS,
            title = "Install unknown apps",
            status = status,
            severity = Severity.HIGH,
            summary = when {
                allowed.isNotEmpty() -> "${allowed.size} app(s) may install other apps"
                readFailed -> "Couldn't read this; ${candidates.size} app(s) could ask for it"
                else -> "No apps are allowed to install other apps"
            },
            guidance = "Apps with this access (browsers, messengers, file managers) can install new apps, which is " +
                "how most Android malware arrives. Switch it off after you've finished sideloading something.",
            fix = Links.unknownSources,
            apps = allowed,
        )
    }

    private fun sideloadedApps(): Finding {
        val sideloaded = userApps.filter { installer(it.packageName) !in TRUSTED_STORES }
            .map { AppRef(label(it.applicationInfo!!), it.packageName, installer(it.packageName)?.let { i -> "via $i" } ?: "unknown source") }
        return Finding(
            id = "sideloaded",
            category = Category.APPS,
            title = "Apps from outside an app store",
            status = when {
                sideloaded.isEmpty() -> Status.PASS
                sideloaded.size <= 3 -> Status.WARN
                else -> Status.FAIL
            },
            severity = Severity.MEDIUM,
            summary = if (sideloaded.isEmpty()) "Every app came from a recognised app store"
            else "${sideloaded.size} app(s) were installed from outside an app store",
            guidance = "Apps installed from websites, chats or files skip store review. That's fine for tools you " +
                "deliberately chose (including this one), but remove any you don't recognise. Tap an app to open its " +
                "settings and uninstall it.",
            fix = Links.apps,
            apps = sideloaded,
        )
    }

    private fun specialAccess(
        id: String, op: String, title: String, severity: Severity, warnAbove: Int, fix: FixAction, guidance: String,
    ): Finding {
        var readFailed = false
        val apps = userApps.filter { p ->
            when (appOpMode(op, p)) {
                AppOpsManager.MODE_ALLOWED -> true
                null -> { readFailed = true; false }
                else -> false
            }
        }.map { AppRef(label(it.applicationInfo!!), it.packageName) }
        val status = when {
            readFailed && apps.isEmpty() -> Status.UNKNOWN
            apps.size > maxOf(warnAbove * 2, warnAbove + 1) -> Status.FAIL
            apps.size > warnAbove -> Status.WARN
            else -> Status.PASS
        }
        return Finding(
            id = id, category = Category.APPS, title = title, status = status, severity = severity,
            summary = if (status == Status.UNKNOWN) "Android didn't let this app read this"
            else "${apps.size} app(s) have this access",
            guidance = guidance, fix = fix, apps = apps,
        )
    }

    // ---- Runtime permissions -----------------------------------------------------------------

    private data class PermGroup(
        val id: String,
        val title: String,
        val perms: List<String>,
        val severity: Severity,
        /** More apps than this → WARN; more than twice this → FAIL. */
        val warnAbove: Int,
        val guidance: String,
        val exclude: Set<String> = emptySet(),
    )

    private fun permissionChecks(): List<Finding> {
        val defaultSms = runCatching { Telephony.Sms.getDefaultSmsPackage(ctx) }.getOrNull()
        val groups = buildList {
            add(PermGroup("perm_location", "Location", listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                Severity.MEDIUM, 8, "Location history reveals where you live, work and sleep. Prefer \"Only while using the app\" and \"Approximate\" where offered."))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(PermGroup("perm_bg_location", "Background location", listOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION),
                    Severity.HIGH, 1, "\"Allow all the time\" lets an app track you even when you're not using it. Very few apps need it (family-safety, fitness tracking, smart-home geofencing)."))
            }
            add(PermGroup("perm_camera", "Camera", listOf(Manifest.permission.CAMERA),
                Severity.MEDIUM, 6, "Camera access should be limited to apps whose main job involves taking pictures or video calls."))
            add(PermGroup("perm_microphone", "Microphone", listOf(Manifest.permission.RECORD_AUDIO),
                Severity.MEDIUM, 5, "Microphone access should be limited to calling, voice-note and recording apps."))
            add(PermGroup("perm_sms", "SMS", listOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS, Manifest.permission.SEND_SMS),
                Severity.HIGH, 0, "Apps that read SMS can grab one-time login codes and send premium-rate texts. Only your default messaging app should have it.",
                exclude = setOfNotNull(defaultSms)))
            add(PermGroup("perm_call_log", "Call logs", listOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG),
                Severity.MEDIUM, 1, "Call logs show who you talk to and when. Only dialer and caller-ID apps need them."))
            add(PermGroup("perm_contacts", "Contacts", listOf(Manifest.permission.READ_CONTACTS),
                Severity.MEDIUM, 8, "Contacts access uploads other people's details, not just yours. Limit it to messaging and calling apps."))
            add(PermGroup("perm_sensors", "Body sensors", listOf(Manifest.permission.BODY_SENSORS),
                Severity.LOW, 2, "Body sensor data (heart rate, etc.) is health data. Keep it to fitness apps you trust."))
        }
        return groups.map { g ->
            val apps = userApps.filter { p -> p.packageName !in g.exclude && g.perms.any { p.granted(it) } }
                .map { AppRef(label(it.applicationInfo!!), it.packageName) }
                .sortedBy { it.label.lowercase() }
            val status = when {
                apps.size > maxOf(g.warnAbove * 2, g.warnAbove + 1) -> Status.FAIL
                apps.size > g.warnAbove -> Status.WARN
                else -> Status.PASS
            }
            Finding(
                id = g.id, category = Category.PERMISSIONS, title = "${g.title} permission",
                status = status, severity = g.severity,
                summary = if (apps.isEmpty()) "No installed apps have ${g.title.lowercase()} access"
                else "${apps.size} installed app(s) have ${g.title.lowercase()} access",
                guidance = g.guidance + " Tap an app below to change its permissions.",
                fix = Links.permissions, apps = apps,
            )
        }
    }

    // ---- Helpers -----------------------------------------------------------------------------

    private fun PackageInfo.requests(perm: String) = requestedPermissions?.contains(perm) == true

    private fun PackageInfo.granted(perm: String): Boolean {
        val perms = requestedPermissions ?: return false
        val flags = requestedPermissionsFlags ?: return false
        val i = perms.indexOf(perm)
        return i >= 0 && i < flags.size && (flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
    }

    /** Returns the app-op mode for another app, or null if Android refused to tell us. */
    private fun appOpMode(op: String, p: PackageInfo): Int? {
        val aom = ctx.getSystemService(AppOpsManager::class.java) ?: return null
        val uid = p.applicationInfo!!.uid
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) aom.unsafeCheckOpNoThrow(op, uid, p.packageName)
            else @Suppress("DEPRECATION") aom.checkOpNoThrow(op, uid, p.packageName)
        } catch (e: Exception) {
            null
        }
    }

    private fun installer(pkg: String): String? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) pm.getInstallSourceInfo(pkg).installingPackageName
        else @Suppress("DEPRECATION") pm.getInstallerPackageName(pkg)
    } catch (e: Exception) {
        null
    }

    private fun appInfo(pkg: String): ApplicationInfo? =
        runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()

    private fun label(ai: ApplicationInfo): String = runCatching { ai.loadLabel(pm).toString() }.getOrDefault(ai.packageName)

    private fun isSystem(ai: ApplicationInfo): Boolean =
        (ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0

    companion object {
        private const val NOTIF_GUIDANCE =
            "Notification access lets an app read every notification, including message text and one-time login " +
                "codes, and dismiss them before you see them. Keep it only for smartwatch, automation or password " +
                "manager apps you trust."

        /** Apps whose whole job is installing apps; having install access is expected for them. */
        val INSTALLER_EXEMPT: Set<String> by lazy {
            TRUSTED_STORES + setOf(
                "com.android.packageinstaller",
                "com.google.android.packageinstaller",
                "com.android.shell",
            )
        }

        val TRUSTED_STORES = setOf(
            "com.android.vending",            // Google Play
            "com.google.android.feedback",    // Play (legacy)
            "com.sec.android.app.samsungapps",// Galaxy Store
            "com.amazon.venezia",             // Amazon Appstore
            "com.huawei.appmarket",           // AppGallery
            "com.xiaomi.market", "com.xiaomi.mipicks",
            "com.heytap.market", "com.oppo.market", "com.bbk.appstore", "com.vivo.appstore",
            "org.fdroid.fdroid", "com.aurora.store",
            "com.google.android.apps.work.clouddpc", // managed Play / work profile
        )
    }
}
