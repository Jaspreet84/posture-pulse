package com.posturepulse.checks

import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Checks about the device itself: lock, OS, patches, encryption, debugging, integrity, network. */
class DeviceChecks(private val ctx: Context, private val today: LocalDate = LocalDate.now()) {

    fun all(): List<Finding> = listOfNotNull(
        screenLock(),
        biometrics(),
        lockTimeout(),
        lockScreenNotifications(),
        osVersion(),
        patchLevel(),
        encryption(),
        developerOptions(),
        usbDebugging(),
        wirelessDebugging(),
        rootHints(),
        verifiedBoot(),
        vpn(),
        privateDns(),
    )

    private fun screenLock(): Finding {
        val km = ctx.getSystemService(KeyguardManager::class.java)
        val secure = km?.isDeviceSecure == true
        return Finding(
            id = "screen_lock",
            category = Category.LOCK,
            title = "Screen lock",
            status = if (secure) Status.PASS else Status.FAIL,
            severity = Severity.CRITICAL,
            summary = if (secure) "A PIN, pattern or password protects this phone" else "No secure screen lock is set",
            guidance = "Without a PIN, pattern or password anyone who picks up the phone can read your messages, " +
                "open your email and reset your accounts. A screen lock also switches on the strongest form of " +
                "storage encryption. Use a 6+ digit PIN or a password; avoid simple patterns.",
            fix = Links.screenLock,
        )
    }

    private fun biometrics(): Finding {
        val result = try {
            BiometricManager.from(ctx).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        } catch (e: Exception) {
            null
        }
        val (status, summary) = when (result) {
            BiometricManager.BIOMETRIC_SUCCESS -> Status.PASS to "Strong biometric unlock is set up"
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> Status.INFO to "Biometric hardware present but nothing enrolled"
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> Status.INFO to "No strong biometric hardware available"
            null -> Status.UNKNOWN to "Could not read biometric status"
            else -> Status.INFO to "Biometric unlock not available right now"
        }
        return Finding(
            id = "biometrics",
            category = Category.LOCK,
            title = "Fingerprint / face unlock",
            status = status,
            severity = Severity.LOW,
            summary = summary,
            guidance = "Biometrics don't replace your PIN, but they make a long PIN painless to live with, " +
                "which is the real security win. This is informational and doesn't change your score.",
            fix = Links.biometrics,
        )
    }

    private fun lockTimeout(): Finding {
        val ms = try {
            Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT)
        } catch (e: Exception) {
            -1
        }
        if (ms <= 0) {
            return Finding(
                "screen_timeout", Category.LOCK, "Screen timeout", Status.UNKNOWN, Severity.LOW,
                "Could not read the screen timeout", "Keep the screen timeout at 1 minute or less.", Links.displayTimeout,
            )
        }
        val secs = ms / 1000
        val status = when {
            secs <= 60 -> Status.PASS
            secs <= 300 -> Status.WARN
            else -> Status.FAIL
        }
        val pretty = if (secs < 60) "$secs seconds" else "${secs / 60} minute${if (secs >= 120) "s" else ""}"
        return Finding(
            id = "screen_timeout",
            category = Category.LOCK,
            title = "Screen timeout",
            status = status,
            severity = Severity.LOW,
            summary = "Screen turns off after $pretty",
            guidance = "A long timeout leaves an unlocked phone on the table. 30 seconds to 1 minute is a good balance.",
            fix = Links.displayTimeout,
        )
    }

    private fun lockScreenNotifications(): Finding {
        // Not a public setting. Some OEMs/versions refuse the read; we report UNKNOWN then.
        val show = try {
            Settings.Secure.getInt(ctx.contentResolver, "lock_screen_show_notifications", -1)
        } catch (e: Exception) {
            -1
        }
        val priv = try {
            Settings.Secure.getInt(ctx.contentResolver, "lock_screen_allow_private_notifications", -1)
        } catch (e: Exception) {
            -1
        }
        val (status, summary) = when {
            show == 0 -> Status.PASS to "Notifications are hidden on the lock screen"
            priv == 0 -> Status.PASS to "Sensitive notification content is hidden on the lock screen"
            priv == 1 -> Status.WARN to "Full notification content (e.g. message text, codes) shows on the lock screen"
            else -> Status.MANUAL to "Android didn't let this app read this setting"
        }
        return Finding(
            id = "lockscreen_notifications",
            category = Category.LOCK,
            title = "Notifications on lock screen",
            status = status,
            severity = Severity.MEDIUM,
            summary = summary,
            guidance = "Message previews on a locked screen can expose one-time codes and private messages to anyone " +
                "nearby, and let a thief complete account resets. Choose \"Hide sensitive content\" or " +
                "\"Don't show notifications\" for the lock screen.",
            fix = Links.lockScreenDisplay,
        )
    }

    private fun osVersion(): Finding {
        val sdk = Build.VERSION.SDK_INT
        val status = when {
            sdk >= LATEST_SDK - 1 -> Status.PASS
            sdk >= LATEST_SDK - 3 -> Status.WARN
            else -> Status.FAIL
        }
        return Finding(
            id = "os_version",
            category = Category.DEVICE,
            title = "Android version",
            status = status,
            severity = Severity.MEDIUM,
            summary = "Android ${Build.VERSION.RELEASE} (API $sdk)",
            guidance = "Newer Android versions add protections older ones can't get from patches alone " +
                "(permission auto-reset, restricted settings for sideloaded apps, theft protection). " +
                "If no upgrade is offered, your phone may be out of support; check the patch level below.",
            fix = Links.systemUpdate,
        )
    }

    private fun patchLevel(): Finding {
        val raw = Build.VERSION.SECURITY_PATCH
        val date = try {
            LocalDate.parse(raw)
        } catch (e: Exception) {
            null
        }
        if (date == null) {
            return Finding(
                "patch_level", Category.DEVICE, "Security patch level", Status.UNKNOWN, Severity.CRITICAL,
                "Patch level not reported (\"$raw\")",
                "Check Settings > About phone > Android version for the security update date.", Links.systemUpdate,
            )
        }
        val age = ChronoUnit.DAYS.between(date, today)
        val status = when {
            age <= 95 -> Status.PASS
            age <= 185 -> Status.WARN
            else -> Status.FAIL
        }
        return Finding(
            id = "patch_level",
            category = Category.DEVICE,
            title = "Security patch level",
            status = status,
            severity = Severity.CRITICAL,
            summary = "Patched $raw ($age days ago)",
            guidance = "Monthly security patches close holes that are actively exploited. More than 3 months behind " +
                "is a warning; more than 6 months usually means the phone no longer gets updates and should be " +
                "replaced for sensitive use such as banking.",
            fix = Links.systemUpdate,
        )
    }

    private fun encryption(): Finding {
        val dpm = ctx.getSystemService(DevicePolicyManager::class.java)
        val s = dpm?.storageEncryptionStatus ?: -1
        val (status, summary) = when (s) {
            DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE,
            DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER -> Status.PASS to "Storage is encrypted"
            DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_DEFAULT_KEY ->
                Status.FAIL to "Encrypted with a default key (no screen lock protecting it)"
            DevicePolicyManager.ENCRYPTION_STATUS_INACTIVE -> Status.FAIL to "Storage is not encrypted"
            DevicePolicyManager.ENCRYPTION_STATUS_UNSUPPORTED -> Status.FAIL to "Device does not support encryption"
            else -> Status.UNKNOWN to "Could not read encryption status"
        }
        return Finding(
            id = "encryption",
            category = Category.DEVICE,
            title = "Storage encryption",
            status = status,
            severity = Severity.HIGH,
            summary = summary,
            guidance = "Encryption keeps your data unreadable if the phone is lost. On modern Android it's always on, " +
                "but it only really protects you once a screen lock is set.",
            fix = Links.security,
        )
    }

    private fun developerOptions(): Finding {
        val on = globalInt(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED) == 1
        return Finding(
            id = "developer_options",
            category = Category.DEBUG,
            title = "Developer options",
            status = if (on) Status.WARN else Status.PASS,
            severity = Severity.LOW,
            summary = if (on) "Developer options are turned on" else "Developer options are off",
            guidance = "Developer options aren't dangerous on their own, but they make it easy to leave risky " +
                "switches (like USB debugging) on. Turn them off at the top of the Developer options screen when " +
                "you don't need them.",
            fix = Links.developer,
        )
    }

    private fun usbDebugging(): Finding {
        val on = globalInt(Settings.Global.ADB_ENABLED) == 1
        return Finding(
            id = "usb_debugging",
            category = Category.DEBUG,
            title = "USB debugging",
            status = if (on) Status.FAIL else Status.PASS,
            severity = Severity.HIGH,
            summary = if (on) "USB debugging is ON" else "USB debugging is off",
            guidance = "With USB debugging on, a computer you've ever authorised (or a malicious charger, if you tap " +
                "\"Allow\") can install apps, copy data and control the phone. Turn it off unless you're actively " +
                "developing.",
            fix = Links.developer,
        )
    }

    private fun wirelessDebugging(): Finding? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val v = globalInt("adb_wifi_enabled")
        if (v == null) return null
        val on = v == 1
        return Finding(
            id = "wireless_debugging",
            category = Category.DEBUG,
            title = "Wireless debugging",
            status = if (on) Status.FAIL else Status.PASS,
            severity = Severity.HIGH,
            summary = if (on) "Wireless debugging is ON" else "Wireless debugging is off",
            guidance = "Wireless debugging exposes the same powerful access as USB debugging to devices on the same " +
                "Wi-Fi network. Turn it off.",
            fix = Links.developer,
        )
    }

    private fun rootHints(): Finding {
        val hints = mutableListOf<String>()
        val suPaths = listOf(
            "/system/bin/su", "/system/xbin/su", "/sbin/su", "/system/su", "/su/bin/su",
            "/data/local/xbin/su", "/data/local/bin/su", "/system/sd/xbin/su", "/data/adb/magisk",
        )
        suPaths.filter { runCatching { File(it).exists() }.getOrDefault(false) }.forEach { hints += "Found $it" }
        if (Build.TAGS?.contains("test-keys") == true) hints += "Firmware is signed with test keys"
        val pm = ctx.packageManager
        ROOT_PACKAGES.forEach { pkg ->
            if (runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess) hints += "Root manager app installed ($pkg)"
        }
        val rooted = hints.isNotEmpty()
        return Finding(
            id = "root",
            category = Category.DEVICE,
            title = "Root access",
            status = if (rooted) Status.FAIL else Status.PASS,
            severity = Severity.HIGH,
            summary = if (rooted) hints.joinToString("; ") else "No signs of root found",
            guidance = "Rooting removes Android's app sandbox guarantees: any app granted root can read every other " +
                "app's data. Banking and payment apps may also stop working. Note: this is a best-effort check; well-" +
                "hidden root can't be detected by an ordinary app, and Google's Play Integrity verdict needs a " +
                "network connection, which this app deliberately doesn't have.",
            fix = Links.security,
        )
    }

    private fun verifiedBoot(): Finding {
        val state = getprop("ro.boot.verifiedbootstate")
        val flashLocked = getprop("ro.boot.flash.locked")
        val (status, summary) = when {
            state == "green" -> Status.PASS to "Bootloader locked, verified boot is green"
            state == "orange" || flashLocked == "0" -> Status.FAIL to "Bootloader is UNLOCKED"
            state == "yellow" -> Status.WARN to "Verified boot is yellow (custom signing key)"
            state == "red" -> Status.FAIL to "Verified boot failed (red)"
            else -> Status.MANUAL to "Android didn't let this app read the bootloader state"
        }
        return Finding(
            id = "verified_boot",
            category = Category.DEVICE,
            title = "Bootloader & verified boot",
            status = status,
            severity = Severity.HIGH,
            summary = summary,
            guidance = "A locked bootloader makes sure the phone only runs software signed by its maker, so a thief " +
                "or attacker can't flash modified firmware to bypass your lock screen. Unless you installed a custom " +
                "ROM on purpose, an unlocked bootloader is a red flag.",
            fix = Links.developer,
        )
    }

    private fun vpn(): Finding {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = runCatching { cm?.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
        val on = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        return Finding(
            id = "vpn",
            category = Category.NETWORK,
            title = "VPN",
            status = Status.INFO,
            severity = Severity.LOW,
            summary = if (on) "A VPN is active" else "No VPN is active",
            guidance = "A VPN sees all your traffic, so it's only as trustworthy as the company running it. Use one on " +
                "public Wi-Fi if you like, from a provider you trust, and remove VPN apps you don't recognise. " +
                "This is informational and doesn't change your score.",
            fix = Links.vpn,
        )
    }

    private fun privateDns(): Finding? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return null
        val active = cm.activeNetwork
            ?: return Finding(
                "private_dns", Category.NETWORK, "Private DNS", Status.UNKNOWN, Severity.LOW,
                "No network connection right now; reconnect and scan again",
                PRIVATE_DNS_GUIDANCE, Links.network,
            )
        val lp = runCatching { cm.getLinkProperties(active) }.getOrNull()
        val on = lp?.isPrivateDnsActive == true
        return Finding(
            id = "private_dns",
            category = Category.NETWORK,
            title = "Private DNS",
            status = if (on) Status.PASS else Status.WARN,
            severity = Severity.LOW,
            summary = if (on) "Private DNS is encrypting lookups" else "Private DNS is off for this connection",
            guidance = PRIVATE_DNS_GUIDANCE,
            fix = Links.network,
        )
    }

    private fun globalInt(key: String): Int? = try {
        Settings.Global.getInt(ctx.contentResolver, key)
    } catch (e: Exception) {
        null
    }

    private fun getprop(key: String): String = try {
        val p = Runtime.getRuntime().exec(arrayOf("getprop", key))
        p.inputStream.bufferedReader().use { it.readText().trim() }.also { p.waitFor() }
    } catch (e: Exception) {
        ""
    }

    companion object {
        /** Newest Android API level this build knows about. Bump when a new Android ships. */
        const val LATEST_SDK = 36

        private const val PRIVATE_DNS_GUIDANCE =
            "Private DNS encrypts the website names your phone looks up, so the Wi-Fi owner or mobile carrier can't " +
                "see or tamper with them. Set it to Automatic at minimum, or a provider hostname such as " +
                "dns.google or one.one.one.one (Settings > Network & internet > Private DNS)."

        val ROOT_PACKAGES = listOf(
            "com.topjohnwu.magisk", "eu.chainfire.supersu", "com.koushikdutta.superuser",
            "com.noshufou.android.su", "me.weishu.kernelsu", "com.thirdparty.superuser",
            "com.kingroot.kinguser", "com.zachspong.temprootremovejb",
        )
    }
}
