<p align="center">
  <img src="docs/header.png" alt="Tampo: prayer times and daily planner for Android" width="100%">
</p>

<p align="center">
  Prayer times, jamat alarms and your daily tasks, habits and notes in one app.<br>
  <b>Everything stays on your phone. Try the Preview build first, it installs next to anything you already have.</b>
</p>

<p align="center">
  <a href="../../releases/latest"><img src="docs/btn-apk.svg" alt="Download APK" width="300"></a>
  &nbsp;
  <a href="../../releases/latest"><img src="docs/btn-preview.svg" alt="Preview build" width="300"></a>
</p>

<p align="center">
  <a href="../../releases">Release notes</a> ·
  <a href="docs/SETUP.md">Setup guide</a> ·
  <a href="docs/TROUBLESHOOTING.md">Troubleshooting</a> ·
  <a href="#privacy">Privacy</a>
</p>

<p align="center">
  <a href="../../actions/workflows/build-apk.yml"><img alt="Build" src="https://img.shields.io/github/actions/workflow/status/MaD-BoY-XD/Tampo/build-apk.yml?style=flat-square&label=build"></a>
  <a href="../../releases/latest"><img alt="Release" src="https://img.shields.io/github/v/release/MaD-BoY-XD/Tampo?style=flat-square&label=release"></a>
  <img alt="Android 8+" src="https://img.shields.io/badge/android-8.0%2B-3DDC84?style=flat-square">
  <img alt="Internet not used" src="https://img.shields.io/badge/internet-not%20used-2DD4A8?style=flat-square">
  <a href="LICENSE"><img alt="License" src="https://img.shields.io/badge/license-MIT-blue?style=flat-square"></a>
</p>

<p align="center">
  <img src="docs/screenshots/overview.png" alt="Tampo screens: Orbit, Agenda and Mosaic home layouts, and the task list" width="100%">
</p>

<p align="center">
  <a href="#get-started">First steps</a> ·
  <a href="#choose-where-to-start">Choose where to start</a> ·
  <a href="docs/SETUP.md">Setup guide</a> ·
  <a href="docs/TROUBLESHOOTING.md">Troubleshooting</a>
</p>

## Get started

1. **Install it.** Download the APK from the [latest release](../../releases/latest) on your phone and open it. Android may ask you to allow installs from your browser. Use the **Preview build** if you want to test without touching an existing Tampo.
2. **Set your city and method.** The setup guide asks once. Prayer times are calculated on your phone, with no internet.
3. **Add your mosque's jamat times.** Optional. Tampo rings at the time you choose.
4. **Fix Alarm health.** In the setup guide, or later in *Settings → Alarm health*, tap **Fix** on anything shown in amber. Then press **Test in 60 s** and lock your phone.
5. **Make it yours.** Pick a layout and colour, add a widget, choose an app icon.

> [!IMPORTANT]
> Android never guarantees alarms on every phone. Xiaomi, Infinix, Tecno, OPPO, Vivo and others stop background apps aggressively. Finish the *Alarm health* checklist, allow Auto-start if your phone has it, and run the test alarm once. [Setup guide for each brand](docs/SETUP.md).

[Alarm did not ring? Check the troubleshooting page.](docs/TROUBLESHOOTING.md)

## Choose where to start

| What you want | Where to start |
|---|---|
| Just the five prayer times | Open the **Prayer** tab. Change the city or method in the setup or in Settings. |
| A jamat alarm for your mosque | **Prayer → Jamat alarms**. Set each time, or use prayer time + 15 minutes. |
| Alarms that ring on time on Xiaomi, Infinix or OPPO | **Settings → Alarm health**, then **Test in 60 s**. |
| To find the Qibla | **Prayer → Qibla**. Hold the phone flat and wait for the green glow. |
| To check a Hijri date | **Prayer → Hijri calendar**. Use the date correction if your moon sighting differs. |
| To plan your day | **Home** shows prayers, habits and tasks in one tick-list. Add items with the plus buttons. |
| Hands-free control | Tap the microphone and say "add task call Ali tomorrow at 5 pm" or "I prayed Fajr". English, Urdu and Roman Urdu work. |
| Private notes | **Notes**. They open only after your fingerprint, face or phone PIN. |
| A backup | **Settings → Your data**. Backups are encrypted with a password you choose. |

## Make it yours

| Layouts | Widgets | App icons |
|---|---|---|
| **Mihrab**, **Agenda**, **Orbit** and **Mosaic**. All follow the colour you choose, in light, dark or black mode. | Five widgets with several looks, including **Scene**, a small sky that follows the prayer of the moment and the season. | Twelve icons: six Islamic designs and six time-management designs. |

<p align="center">
  <img src="docs/icons.png" alt="The twelve Tampo app icons" width="640">
</p>

## What is inside

- **Prayer.** Five calculation methods, Hanafi or standard Asr, per-prayer adjustment, jamat alarms with Friday times, prayer tracking with missed-prayer counting, a Qibla compass and a Hijri calendar.
- **Planner.** Tasks with due dates and priority, habits with streaks, repeating reminders, notes, a Tasbih counter and a weekly report.
- **Voice.** Add tasks, reminders, notes and habits, set jamat times, mark prayers, ask the Qibla or the Hijri date.
- **Reliability.** Exact alarms, recovery after restart, update and time-zone change, and an Alarm health screen with a test button and a log.

## Privacy

Tampo has **no internet permission**, no analytics, no ads and no account. Your location is only used to calculate prayer times and the Qibla and never leaves your phone. Text is encrypted on the device. Backups are encrypted with your own password. If you forget that password, the backup cannot be recovered.

<details>
<summary><b>Build from source</b></summary>

<br>

You need Android Studio, or JDK 17 and Android SDK 35.

```bash
git clone https://github.com/MaD-BoY-XD/Tampo.git
cd Tampo
./gradlew assembleDebug        # debug APK in app/build/outputs/apk/debug/
./gradlew assemblePreview      # preview APK (separate app ID, separate data)
./gradlew testDebugUnitTest    # unit tests
./gradlew lintDebug            # Android lint
```

A GitHub Actions workflow builds the APKs on every push. Push a tag such as `v4.3` and it also publishes a release with the APKs and a `SHA256SUMS.txt` checksum file.

</details>

<details>
<summary><b>Project layout</b></summary>

<br>

```
app/src/main/java/com/personal/assistant/
├── data/      Room database, settings, encryption and backups
├── prayer/    Prayer-time calculation and Qibla
├── notify/    Alarms, reminders, notifications and the ringing screen
├── widget/    Home-screen widgets and the Scene artwork
├── voice/     Voice commands and the speech parser
└── ui/        Compose screens, layouts and components
```

Full version history: [`docs/DEVELOPER-NOTES.md`](docs/DEVELOPER-NOTES.md). Testing guide: [`TESTING.md`](TESTING.md).

</details>

## Contributing

Bug reports, ideas and pull requests are welcome. Read [`CONTRIBUTING.md`](CONTRIBUTING.md) first.

## License

Released under the [MIT License](LICENSE). Copyright © 2026 UmerAsif.
