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

## Screenshots

Explore Tampo's interface and its four home-screen layouts.

### Home screen layouts

<table>
  <tr>
    <td align="center"><b>Mihrab</b><br><img src="docs/screenshots/mihrab.png" width="220" alt="Tampo Mihrab layout"></td>
    <td align="center"><b>Agenda</b><br><img src="docs/screenshots/agenda.png" width="220" alt="Tampo Agenda layout"></td>
  </tr>
  <tr>
    <td align="center"><b>Orbit</b><br><img src="docs/screenshots/orbit.png" width="220" alt="Tampo Orbit layout"></td>
    <td align="center"><b>Mosaic</b><br><img src="docs/screenshots/mosaic.png" width="220" alt="Tampo Mosaic layout"></td>
  </tr>
</table>

### Prayer, jamat and alarms

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/prayer.png" width="220" alt="Prayer timetable"><br><b>Prayer timetable</b></td>
    <td align="center"><img src="docs/screenshots/jamat.png" width="220" alt="Jamat schedule"><br><b>Jamat schedule</b></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/alarm-health.png" width="220" alt="Alarm health"><br><b>Alarm health</b></td>
    <td align="center"><img src="docs/screenshots/ringing-alarm.png" width="220" alt="Ringing alarm"><br><b>Ringing alarm</b></td>
  </tr>
</table>

### Planning and daily tools

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/tasks.png" width="220" alt="Tasks"><br><b>Tasks</b></td>
    <td align="center"><img src="docs/screenshots/habits.png" width="220" alt="Habits"><br><b>Habits</b></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/tasbih.png" width="220" alt="Tasbih counter"><br><b>Tasbih counter</b></td>
    <td align="center"><img src="docs/screenshots/prayer-tools.png" width="220" alt="Prayer tools"><br><b>Prayer tools</b></td>
  </tr>
</table>

### Personalisation and privacy

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/appearance.png" width="220" alt="Appearance settings"><br><b>Appearance</b></td>
    <td align="center"><img src="docs/screenshots/urdu-mode.png" width="220" alt="Urdu interface"><br><b>Urdu interface</b></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/arabic-mode.png" width="220" alt="Arabic interface"><br><b>Arabic interface</b></td>
    <td align="center"><img src="docs/screenshots/private-notes.png" width="220" alt="Private notes"><br><b>Private notes</b></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/security.png" width="220" alt="Security settings"><br><b>Security</b></td>
    <td align="center"></td>
  </tr>
</table>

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
