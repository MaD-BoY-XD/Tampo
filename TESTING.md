# Tampo 4.0 verification

26 of 28 passed before database test isolation was adjusted. The notification fallback and populated backup tests hit a stale Robolectric SQLite connection. Debug and Preview APKs compiled. Android Lint reported zero errors and 73 warnings, including dependency and layout suggestions. The preview APK signature was verified. The Room schema matches version 3.9.

The automated tests cover prayer calculations, DST, recurring reminders, duplicate jamat delivery, snooze, stop, screens, note session locking, Tasbih and 50 widget combinations. Robolectric uses Android API 35 with a temporary test key and simulated unlock. Some labels fall back to English.

## Check on your phone

1. Set your city, method and mosque times. Review Settings > Alarms > Alarm health. Tap Test in 60 s and lock the phone. Check sound, vibration and the alarm log.
2. Test a jamat, a reminder and snooze. Repeat after reboot and first unlock. Verify battery settings if late.
3. Test device authentication, background relocking and screenshot protection. Try an encrypted backup with sample records. Import adds records and can create duplicates.
4. Resize each widget on your launcher. Check the microphone and Qibla compass. These hardware checks and an in-place signed upgrade require an actual device.

## 4.1 status

The 4.1 changes were written without a compiler or emulator. They have not been built, linted or run, and the new tests in VoiceUpdateTest have not been executed. Build the Preview APK, run the tests, then check on a phone: the full-screen menu, the Home prayer card in every layout and accent, the Qibla dial, the Hijri calendar and the Scene widgets.
