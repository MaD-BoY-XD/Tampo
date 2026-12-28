<div align="center">

# Tampo

### Namaz and daily work, on the same schedule.

An offline Android app for prayer times, jamat alarms, daily planning and Islamic tools.

[**Download the latest APK**](https://github.com/MaD-BoY-XD/Tampo/releases/latest) ·
[All releases](https://github.com/MaD-BoY-XD/Tampo/releases)

<p>
  <img src="https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white" alt="Android">
  <img src="https://img.shields.io/badge/Minimum%20Android-8.0%20(API%2026)-brightgreen" alt="Android 8.0+">
  <a href="https://github.com/MaD-BoY-XD/Tampo/releases/latest"><img src="https://img.shields.io/github/v/release/MaD-BoY-XD/Tampo?display_name=tag" alt="Latest release"></a>
  <a href="LICENSE"><img src="https://img.shields.io/github/license/MaD-BoY-XD/Tampo" alt="MIT License"></a>
  <a href="https://github.com/MaD-BoY-XD/Tampo/stargazers"><img src="https://img.shields.io/github/stars/MaD-BoY-XD/Tampo" alt="GitHub stars"></a>
</p>

</div>

---

## About Tampo

Tampo brings your five daily prayers, congregation (jamat) alarms and everyday planning together in one offline Android app. Choose a home layout that suits you, personalise its appearance, and keep your routine organised without an online account.

## Features

### Prayer and Islamic tools
- Daily prayer timetable with location and calculation settings.
- Separate jamat alarms, including a Friday schedule.
- Custom Azan sounds and missed-prayer (qaza) tracking.
- Hijri calendar, Qibla compass and Tasbih counter.
- Alarm health screen with a 60-second test.

### Daily planning
- Tasks, habits, reminders and private notes.
- Weekly progress reports.
- Voice commands, including Urdu and Roman Urdu.

### Personalisation
- Four home layouts: **Mihrab, Agenda, Orbit and Mosaic**.
- Light, dark, pure-black and system appearance options.
- Accent colours, app icons and home-screen widgets.
- English, Urdu, Arabic and additional language options.
- Right-to-left interface support for Urdu and Arabic.

## Privacy

- **Offline-first:** Tampo does not request Android's internet permission.
- **Private notes:** notes can be protected using your device's screen lock.
- **Encrypted backups:** password-protected backups are available for planner data, including tasks, habits, notes and reminders.
- Tampo does not provide online account sync or cloud backup.

## Install

1. Open the [latest release](https://github.com/MaD-BoY-XD/Tampo/releases/latest).
2. Download the APK asset.
3. Open the APK on your Android device and follow Android's installation prompt.
4. Allow the notification and alarm permissions requested by Android.
5. Open **Settings → Alarms → Alarm health** and run **Test in 60 s**.

**Compatibility:** Android 8.0 (API 26) or later.

> **Build note:** The published build may be a debug/test build. A differently signed build may not install as an update. Export a backup and keep a record of your prayer and jamat settings before changing builds.

## Alarm reliability

Some Android manufacturers restrict background activity to save battery. If alarms are delayed:

- Check that Tampo is allowed to run without battery restrictions.
- Confirm notification and alarm permissions are enabled.
- After restarting your phone, unlock it once so scheduled alarms can be restored.
- Run **Alarm health → Test in 60 s** to check your device.

Exact settings vary by phone manufacturer and Android version.

## Build from source

**Requirements**
- JDK 17
- Android SDK 35
- Android Studio or a compatible Gradle environment

Clone the repository:

```bash
git clone https://github.com/MaD-BoY-XD/Tampo.git
cd Tampo
./gradlew assembleDebug
```

On Windows:

```bat
gradlew.bat assembleDebug
```

The debug APK is generated in:

```text
app/build/outputs/apk/debug/
```

## Contributing

Bug reports and practical suggestions are welcome. Please include your Android version, device model, Tampo version, steps to reproduce the issue and relevant logs or screenshots. Remove personal information from logs before sharing.

## License

Tampo is open source under the [MIT License](LICENSE).

---

<div align="center">

**Tampo by UmerAsif**

*Your prayers. Your routine. One place.*

</div>
