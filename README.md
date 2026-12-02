# REMIND ME (Android)

Android Studio project written in Kotlin.

## What it does
- Lets you save one reminder message.\n- Lets you choose a daily start/end time and active weekdays (including overnight time ranges).
- When enabled, checks every 5 minutes.
- Displays a small movable floating text for up to 12 seconds.
- Attempts to display only while the launcher/home screen is in the foreground; hides it when another app comes forward.
- Uses an ongoing notification while reminders are enabled.

## Build
1. Open this folder in Android Studio (Giraffe or newer).
2. Let Gradle sync and install Android SDK Platform 35 if prompted.
3. Build > Build APK(s).
4. Install the APK on your phone.

## First launch
1. Open REMIND ME and type a message.
2. Tap Save.
3. Tap Permissions. Allow "Display over other apps".
4. In Usage Access settings, enable REMIND ME.
5. Return and tap Start reminders.

## Notes
- Android/phone manufacturers may stop background services due to battery restrictions. If reminders stop, allow background activity / unrestricted battery use for REMIND ME.
- Exact five-minute timing is best-effort; Android can delay background work under Doze or aggressive battery management.
- The floating overlay is a system overlay, but the app checks that the launcher is foreground and removes it when another app opens. Launcher/OS behavior differs by device.
- The service starts showing after the first five-minute interval.
