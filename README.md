# Tampo

**Prayer times, jamat alarms and daily planning in one offline Android app.**

Version 4.3 · Android 8.0+ · By UmerAsif

[**⬇ Download the latest APK**](../../releases/latest)

---

## Features

**Prayer**
- Daily prayer times with city, calculation method and Asr settings
- A separate alarm for each jamat time, with Friday set on its own
- Custom Azan sound, missed prayer (qaza) tracking and Tasbih
- Hijri calendar and Qibla compass

**Planning**
- Tasks, habits, reminders and notes
- Weekly report
- Voice commands, including Urdu and Roman Urdu

**Personalisation**
- Four home layouts, accent colours and light, dark or pure black themes
- 12 app icons and 5 home-screen widgets
- Interface in English, Urdu, Hindi, Arabic, Chinese, Spanish and French (some labels remain in English)

## Privacy

- No internet permission, so the app cannot send your data online
- Private notes use your phone's screen lock (on by default)
- Encrypted, password-protected backup of tasks, habits, notes and reminders

## Install

1. Download the APK from the [Releases page](../../releases/latest).
2. Open the file and allow **Install unknown apps** if Android asks.
3. Follow the setup guide and allow notifications and alarms.
4. Run **Test in 60 s** under Settings → Alarms → Alarm health.

The microphone is optional and only needed for voice features.

## Reliable alarms

Some phones stop apps in the background. If alarms arrive late, turn off battery restrictions for Tampo. After restarting your phone, unlock it once so alarms can be restored.

## Please note

This is a **debug (test) build**. A newer version may not install over it. Before updating, export a backup and write down your prayer and jamat settings, as the backup does not include all of them.

## Build from source

Requires JDK 17 and Android SDK 35.

```bash
./gradlew assembleDebug
```

The APK is created in `app/build/outputs/apk/debug/`.
