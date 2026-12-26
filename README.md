# Tampo 4.3

Tampo by UmerAsif brings Namaz, jamat times, tasks, habits, reminders, notes and Tasbih together on Android. The app works offline. Its manifest requests no internet access. The microphone is optional.

## 4.3

- **Setup guide and Alarm health are cleaner.** Alarm health now shows a progress ring ("2 to fix"), one short row per check with a Fix button only when something is missing, a "Next alarm" tile, Test and Re-plan buttons, and everything optional under "More options". The setup guide text was cut down to a line per step.
- **New app icon set (12).** The old simple icons are gone. Kept: Mihrab, Night dome, Qibla compass, Khatam star, Lantern, Fajr sunrise. New time-management icons: Clock, Focus timer, Checklist, Planner, Hourglass, Habit rings. Mihrab is the new default.
- Phones that had an old icon selected switch to Mihrab automatically. Hidden stand-in launcher entries for the old icons stay in the manifest so an update can never leave a phone without an app icon.

## 4.2

- **Mosque picture:** the picture is back, now on the Prayer screen (the Next prayer card), and it follows your accent colour. Home stays clean.
- **Six new app icons** (Settings > App icon): Mihrab, Night dome, Qibla compass, Khatam star, Lantern and Fajr sunrise. Each is an adaptive icon with its own artwork, and also works as a themed (single colour) icon on Android 13 and newer. Aurora is still the default; the 12 earlier icons are unchanged.

## 4.1.1

- Fixed the two compile errors found by the first real build: a missing microphone icon import and missing commas in the Urdu voice rules.

## 4.1 changes (compiled once, still not fully tested)

- **Home:** the mosque picture is gone. The Mihrab layout now opens with a clean prayer card: next prayer, countdown, the five prayers (tap to mark prayed) and the next jamat. Home no longer looks like a prayer-only app.
- **Colours:** every layout now follows the accent colour you pick, including backgrounds, text and the Orbit and Mosaic cards. Jade keeps each layout's original palette.
- **Menu:** the side menu is full screen, with a round crescent emblem, big tiles and a close button.
- **Qibla:** a new dial with N, E, S and W, a dashed line to a Kaaba marker, and a green glow when you face the Qibla. The sensor and direction maths are unchanged.
- **Hijri calendar:** a month grid in the Prayer screen with the Gregorian day under each date, month arrows, and Friday highlighted. It honours the Hijri date correction setting.
- **Widgets (Scene look):** a mosque silhouette on the horizon (lit windows at dusk and night) and a small mosque behind the prayer tick bar.
- **Voice assistant:** new commands: "I prayed Fajr", "how many prayers today", "which way is Qibla", "what is the Hijri date", plus Urdu and Roman Urdu phrases for them, and a time-aware greeting.
- **Notifications:** brand colour, the crescent emblem as the large icon and clearer text.
- **Microphone:** the top-bar microphone is now a gradient button and an unused floating microphone button was removed.
- Notes are unchanged: they still use the phone lock, with no per-note passwords.

## Try it without changing your current Tampo

The separate **Tampo Preview** APK installs under `com.personal.assistant.preview` on Android 8.0 or later. It starts with a new, empty database and its own preferences, widget entries and alarms. It uses a test signing key. Try sample data first and avoid enabling duplicate alarms in both copies. Changes in the preview do not transfer to your existing installation.

For a real in-place update, keep the original installed. Export an encrypted backup from the old app, keep the password separately and note your prayer and jamat settings. Build the normal package `com.personal.assistant` with the **same signing key as your installed app**. Version 4.0 uses version code 14 and preserves the version 2 Room schema. The original signing key is not in this project. If Android rejects an update with a signature error, keep your existing installation until you have the right key and a verified backup. Uninstalling or clearing data can lose local records and encryption keys.

## Set up a day

1. In **Settings → Prayer times**, choose your city, calculation method and Asr preference. Check the timetable against your mosque. Fine-tune offsets in **Prayer → Tools**. The date on the prayer display follows the chosen city.
2. In **Prayer → Jamat**, set the mosque's actual congregation times and enable each alarm you want. Set Friday separately and choose the advance notice. A warning marks a time earlier than the calculated start. Review this whenever the mosque changes its schedule. Calculated prayer times and congregation times are separate.
3. Open **Settings → Alarms** and review **Alarm health**. Check the notification channel, exact alarms, volume and sound choices. Tap **Test in 60 s**, then lock the phone. Confirm sound, vibration and the available controls. If it arrives late, inspect **Battery and lock screen** and your phone's background restrictions.
4. Add work and study entries under **Tasks**, recurring routines under **Habits** and timed reminders under **Alerts**. Open the menu for the rest of the tools, including Tasbih. Use the microphone or enter a command by hand.
5. Add widgets from your launcher's widget picker. Choose **Settings → Home-screen widgets** for Paper, Gradient, Scene, Glass or Transparent. Resize if the launcher's grid is tight. The tracker toggles individual prayers and the counter updates Tasbih.

## Pick a design

All four layouts share one set of records, prayer settings and alarms. Switch any time in **Settings → Appearance → Layout**. Accent, light, dark, pure black and system options are separate.

| Layout | Best for |
| --- | --- |
| **Mihrab** | The original default design with a mosque illustration, next-prayer countdown, five prayer marks and a checklist |
| **Agenda** | Prayer, jamat and timed work in one chronological list, shown in the prayer city's time zone |
| **Orbit** | A large circular countdown and a compact view of daily progress |
| **Mosaic** | Direct shortcuts to common actions using colored tiles |

## Notes and backups

**Private notes** is on by default, including after an upgrade. Set a PIN, pattern or password on the phone. Opening Notes uses [Android device authentication](https://developer.android.com/identity/sign-in/biometric-auth), with biometrics on supported devices. Leaving Notes or backgrounding Tampo closes that session. The app requests a [secure window](https://developer.android.com/security/fraud-prevention/activities) on sensitive screens. Save your edits before leaving. An interrupted draft is temporary and can be lost when Android ends the process.

Anyone able to authenticate to this phone can unlock Notes. To change protection, authenticate in **Settings → Security → Private notes**. The whole-app lock is a separate option. Sensitive text is stored with Android Keystore encryption. Some metadata such as dates, completion states and preferences stays available to the planner. Backups have a separate password. Enabling notes protection adds device authentication to export and data deletion.

Under **Settings → Your data**, export an encrypted backup of tasks, habits and their logs, notes and reminders. Save the password securely. The backup does not carry all preferences, prayer tracking, jamat settings or active snoozes. Review these separately after a restore. Treat sharing as an explicit release of an unencrypted copy to the chosen app. The phone's speech provider, keyboard, file provider and sharing destinations have their own privacy settings.

## Alarm behavior

- Editing your location or jamat schedule replans alarms. Daily and weekly repeats use calendar days. The app refreshes schedules after relevant system events and checks for recently due reminders on launch. The launch recovery window is two minutes.
- Tampo requests [exact alarm delivery](https://developer.android.com/develop/background-work/services/alarms) when allowed. If restricted, delivery can be late. The app keeps the phone's alarm volume unchanged. A notification provides a fallback when ringing cannot start, subject to notification settings.
- Opening Tampo leaves a ringing alarm active. Use its controls, swipe up to dismiss or snooze for five minutes for jamat or ten minutes for a reminder. Old pending snoozes from 3.9 may need to be recreated after updating.
- After reboot, unlock the phone. After force-stopping Tampo, reopen it and check the next alarm. Test again after changing power or notification settings. The phone must be powered on and permitted to run alarms.

## Build the project

Open this folder in Android Studio with JDK 17, platform SDK 35 and Build Tools 35.0.0. Let the included Gradle 8.13 wrapper download dependencies on first use. The project uses Kotlin, Jetpack Compose, Room and DataStore. Building and testing require downloads even though the installed app is offline.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug assemblePreview
```

On Linux or macOS run `./gradlew` with the same tasks. The preview is under `app/build/outputs/apk/preview/`. The debug build uses the original package name and a development key. For a signed upgrade, generate a signed **release** APK in Android Studio with the original key. Keep that key outside source control.

Review the [exact-alarm permission](https://developer.android.com/reference/android/Manifest.permission#USE_EXACT_ALARM) and foreground service declarations against your distribution channel's current requirements before publishing. This project has not been submitted to an app store.

See [TESTING.md](TESTING.md) for the automated checks, device test plan and remaining limitations.
