package com.posturepulse.checks

import android.provider.Settings

/**
 * Deep links into Settings. Many screens have no public intent on every Android version or OEM,
 * so each fix lists fallbacks; the UI launches the first one that works and ends at the main
 * Settings screen if nothing more specific exists.
 */
object Links {
    private const val SECURITY = Settings.ACTION_SECURITY_SETTINGS
    private const val SAFETY_CENTER = "android.settings.SAFETY_CENTER" // API 33+
    private const val PRIVACY = "android.settings.PRIVACY_SETTINGS"

    val screenLock = FixAction(
        "Set up screen lock",
        listOf("android.app.action.SET_NEW_PASSWORD", SECURITY, SAFETY_CENTER),
    )
    val biometrics = FixAction(
        "Add fingerprint or face",
        listOf("android.settings.BIOMETRIC_ENROLL", "android.settings.FINGERPRINT_ENROLL", SECURITY, SAFETY_CENTER),
    )
    val systemUpdate = FixAction(
        "Check for updates",
        listOf("android.settings.SYSTEM_UPDATE_SETTINGS", Settings.ACTION_DEVICE_INFO_SETTINGS),
    )
    val security = FixAction("Open Security settings", listOf(SAFETY_CENTER, SECURITY))
    val developer = FixAction(
        "Open Developer options",
        listOf(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, Settings.ACTION_DEVICE_INFO_SETTINGS),
    )
    val accessibility = FixAction("Review accessibility apps", listOf(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    val notificationAccess = FixAction(
        "Review notification access",
        listOf("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS", "android.settings.NOTIFICATION_SETTINGS"),
    )
    val deviceAdmin = FixAction(
        "Review device admin apps",
        listOf("android.settings.DEVICE_ADMIN_SETTINGS", SECURITY),
        component = "com.android.settings" to "com.android.settings.Settings\$DeviceAdminSettingsActivity",
    )
    val unknownSources = FixAction("Review install-unknown-apps access", listOf(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES))
    val overlay = FixAction("Review display-over-apps access", listOf(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
    val usageAccess = FixAction("Review usage access", listOf(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    val allFiles = FixAction(
        "Review all-files access",
        listOf("android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION", Settings.ACTION_APPLICATION_SETTINGS),
    )
    val permissions = FixAction(
        "Open Permission manager",
        listOf(PRIVACY, SAFETY_CENTER, Settings.ACTION_APPLICATION_SETTINGS),
        component = "com.google.android.permissioncontroller" to
            "com.android.permissioncontroller.permission.ui.ManagePermissionsActivity",
    )
    val apps = FixAction("Open app list", listOf(Settings.ACTION_APPLICATION_SETTINGS))
    val vpn = FixAction("Open VPN settings", listOf(Settings.ACTION_VPN_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS))
    val network = FixAction("Open Network settings", listOf(Settings.ACTION_WIRELESS_SETTINGS))
    val lockScreenDisplay = FixAction(
        "Open lock screen settings",
        listOf("android.settings.LOCK_SCREEN_SETTINGS", "android.settings.NOTIFICATION_SETTINGS", SECURITY),
    )
    val displayTimeout = FixAction("Open Display settings", listOf(Settings.ACTION_DISPLAY_SETTINGS))
    val playProtect = FixAction(
        "Open Play Protect",
        listOf(SECURITY),
        component = "com.google.android.gms" to "com.google.android.gms.security.settings.VerifyAppsSettingsActivity",
    )
    val findMyDevice = FixAction(
        "Open Find My Device settings",
        listOf(SECURITY, SAFETY_CENTER),
        component = "com.google.android.gms" to "com.google.android.gms.mdm.settings.AdmSettingsActivity",
    )
    val googleSecurityCheckup = FixAction(
        "Open Google Security Checkup",
        emptyList(),
        url = "https://myaccount.google.com/security-checkup",
    )
    val backup = FixAction(
        "Open Backup settings",
        listOf("android.settings.PRIVACY_SETTINGS", Settings.ACTION_SETTINGS),
        component = "com.google.android.gms" to "com.google.android.gms.backup.component.BackupSettingsActivity",
    )
    val simLock = FixAction("Open SIM / security settings", listOf(SECURITY))
}
