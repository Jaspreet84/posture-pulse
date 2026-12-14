package com.posturepulse.ui

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import com.posturepulse.checks.FixAction

/** Opens the most specific screen that exists on this device, falling back to main Settings. */
fun Context.launchFix(fix: FixAction) {
    val candidates = buildList {
        fix.url?.let { add(Intent(Intent.ACTION_VIEW, Uri.parse(it))) }
        fix.component?.let { (pkg, cls) -> add(Intent().setComponent(ComponentName(pkg, cls))) }
        fix.intentActions.forEach { add(Intent(it)) }
        add(Intent(Settings.ACTION_SETTINGS))
    }
    for (intent in candidates) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (e: ActivityNotFoundException) {
            // try the next one
        } catch (e: SecurityException) {
            // screen exists but isn't exported to us; try the next one
        }
    }
    Toast.makeText(this, "Couldn't open Settings on this device", Toast.LENGTH_SHORT).show()
}

/** Opens Android's "App info" page for a package, where the user can change permissions or uninstall. */
fun Context.openAppInfo(packageName: String) {
    try {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (e: ActivityNotFoundException) {
        launchFix(FixAction("Apps", listOf(Settings.ACTION_APPLICATION_SETTINGS)))
    }
}
