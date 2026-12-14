# Posture Pulse

An Android app that audits your phone's security and privacy posture **on the device**, gives it a score out of 100, and tells you how to fix each finding with a button that jumps straight to the right Settings screen.

- **No root, no ADB, no account.** Install the APK and open it.
- **No network.** The app has no `INTERNET` permission (CI fails the build if one sneaks in). Nothing is collected or sent anywhere.
- **Honest about blind spots.** Some important settings (Play Protect, Find My Device, your Google account) can't be read by any ordinary app. Those show as *Check yourself* with a link, and never count toward the score.

## Install

1. Open the latest [Build APK](../../actions/workflows/build.yml) run (or a [Release](../../releases)) and download `posture-pulse.apk`.
2. On the phone, open the file and allow your browser/file manager to *install unknown apps* when asked.
3. Turn that permission back off afterwards. Posture Pulse will remind you if you forget.

Requires Android 8.0 (API 26) or newer.

## What it checks

| Area | Check | How it's read |
|---|---|---|
| Screen lock | PIN/pattern/password set | `KeyguardManager.isDeviceSecure` |
| | Strong biometric enrolled (info) | `BiometricManager` |
| | Screen timeout | `Settings.System.SCREEN_OFF_TIMEOUT` |
| | Sensitive notifications on lock screen | `Settings.Secure` (best effort) |
| Device | Android version | `Build.VERSION.SDK_INT` |
| | Security patch age | `Build.VERSION.SECURITY_PATCH` |
| | Storage encryption | `DevicePolicyManager.storageEncryptionStatus` |
| | Root hints | `su` paths, test-keys, root manager apps |
| | Bootloader / verified boot | `ro.boot.verifiedbootstate` |
| Debugging | Developer options, USB debugging, wireless debugging | `Settings.Global` |
| Apps & special access | Accessibility services | `AccessibilityManager` |
| | Notification access | `NotificationManagerCompat` |
| | Device admin apps | `DevicePolicyManager.activeAdmins` |
| | Install unknown apps | App-ops per app |
| | Apps installed outside an app store | Installer package |
| | Display over other apps, usage access, all-files access | App-ops per app |
| Permissions | Location, background location, camera, mic, SMS, call log, contacts, body sensors | Granted runtime permissions of user-installed apps |
| Network | VPN active (info), Private DNS | `ConnectivityManager` |
| Check yourself | Play Protect, Find My Device / theft protection, Google account Security Checkup, backup, SIM PIN | Not readable by apps; deep link only |

## Scoring

Each check has a severity weight: Critical 10, High 6, Medium 3, Low 1. A **Good** result earns the full weight, **Improve** earns half, **Fix** earns nothing. *Info*, *Check yourself* and *Not readable* results are excluded from both sides, so the score is the share of points earned out of what could be measured on this phone.

If any **critical** check fails (no screen lock, or patches more than 6 months old), the score is capped at 59 so the phone can never rate as "Good" overall.

Grades: 90+ Strong · 75+ Good · 60+ Fair · 40+ Weak · below 40 At risk.

## Build locally

Open the project in Android Studio (Ladybug or newer), or:

```sh
./gradlew assembleDebug   # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest
```

The release build is currently signed with the debug key so CI output installs directly. Set up a real signing key before publishing to Google Play.

## Permissions used

- `ACCESS_NETWORK_STATE` (normal, install-time): only to see whether a VPN or Private DNS is active.
- `QUERY_ALL_PACKAGES`: to see which installed apps hold risky permissions or special access. Google Play allows this for device-security apps but requires a declaration.

That's it. No runtime permission prompts.
