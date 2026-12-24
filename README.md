# Alzahlof TV

**Alzahlof Home Screen and Prayer Times Screensaver for Android TV**  
Designed by **Mohammad Alzahlof** · [www.alzahlof.com](https://www.alzahlof.com)

Alzahlof TV is a landscape Android TV launcher and screensaver made for Sony Android TV / Google TV devices. The interface is in English.

## Features

- Custom home screen with a top bar for weather, date, time, Inputs, network settings, Settings, Control Panel, and Quran.
- Six configurable favorite apps, with the remaining installed apps available by moving down.
- Prayer times for Masjid Annur, Christchurch, read from the Masjidbox page and refreshed while the TV has internet access.
- Full-screen screensaver with the prayer schedule, next-prayer countdown, clock, weather, Islamic content, and shared background settings.
- Built-in Makkah, Madinah, and Al-Aqsa Adhan recordings, with individual prayer switches, a master Adhan switch, and volume controls.
- Audio Quran player with reciter and surah selection, plus playback controls while navigating the TV app.
- TV remote friendly focus and navigation, and a settings panel for home screen, prayer, sound, favorite-app, and screensaver options.
- GitHub release checks at app launch and after TV startup, then about every 12 hours while the TV is available. A notification opens the release page; installation is confirmed on the TV and is not automatic.

Prayer times depend on the Masjidbox page being reachable and keeping a compatible page format. Weather and prayer data require an internet connection. Audio alarms depend on Android TV allowing the app's scheduled background playback.

## Download

Download the latest `PrayerDisplay-AndroidTV.apk` from the repository's **Releases** page. The APK is intended for Sony TVs running Android TV or Google TV; it will not install on Sony televisions that use a different TV operating system.

This release includes update notifications. TVs running an earlier build may need to install this release manually once to get the corrected Masjidbox connection and update checker.

## Install on the TV

### Install with ADB from a computer

1. Enable Developer options and Network debugging / ADB debugging in the TV settings. Connect the computer and TV to the same network.
2. Install Android Platform Tools on the computer and download the APK from **Releases**.
3. In PowerShell or a terminal, go to the folder containing the APK and run:

   ```powershell
   adb connect TV_IP_ADDRESS:5555
   adb install -r .\PrayerDisplay-AndroidTV.apk
   adb shell monkey -p www.alzahlof.com 1
   ```

   Replace `TV_IP_ADDRESS` with the TV's IP address. If the TV displays an authorization prompt, accept it. Some TV models show a different ADB port; use the port shown by the TV.

4. To set the screensaver, open Android TV **Settings → Device Preferences → Screen saver** (wording varies by TV model) and select **Alzahlof - Screensaver** / **Alzahlof - Home Screen**.

### Install from a USB drive

Copy the APK to a USB drive, open it on the TV with a file manager, allow that file manager to install unknown apps if prompted, and choose **Install**. Then select the app as the TV screensaver in Android TV settings.

## Build from source

The `AndroidTV` directory contains the Android app source and bundled assets. On Windows, install Java, Python, and the Android SDK (Android 37 platform and Build Tools 36.0.0), then run:

```powershell
powershell -ExecutionPolicy Bypass -File .\AndroidTV\build.ps1
```

The build script writes `PrayerDisplay-AndroidTV.apk` in the parent project directory. A local debug signing key is created when needed. For a public production update, keep the same signing key for every APK release so Android can install it as an update.

## Using AI for setup and troubleshooting

AI assistants such as ChatGPT or Codex can explain the steps, help find the TV IP address, adapt the ADB commands to your computer, and diagnose copied error messages. Share only the error text and non-sensitive device details. AI is optional: it does not need to run on the TV, and this release does not use AI to fetch prayer times or install updates.

## Version and package

- Version: **1** (Android version code 4)
- Android package: `www.alzahlof.com`
- Minimum Android version: Android 6.0 (API 23)

For future updates, publish a GitHub Release with a higher version tag (for example, `v2`) and attach `PrayerDisplay-AndroidTV.apk`. TVs running this version compare the release tag with their installed app version and notify once for each newer release. The TV needs internet access; update checks use GitHub's public Releases API.

## Credits

Adhan recordings are bundled from [Kiwifu/adhan-mp3](https://github.com/Kiwifu/adhan-mp3). See `AndroidTV/assets/audio/AUDIO-SOURCES.txt` for the source note.

© Mohammad Alzahlof. App branding and design by Mohammad Alzahlof.
