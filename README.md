# Rain Alert

A small Android app that notifies you when rain is expected within the next hour.

- Weather data: [Open-Meteo](https://open-meteo.com) (free, no API key).
- Checks every 15 minutes in the background (Android's minimum for periodic jobs).
- Alerts when the 15-minute forecast shows rain (>= 0.1 mm) in the next 60 minutes, or when the
  hourly chance of rain reaches your chosen level (default 60%). It alerts once per rain event and
  re-arms after the forecast turns dry again. No alert if it is already raining.
- Location: "Use my location" (approximate location) or type coordinates by hand.

## Build

Android Studio: File > Open this folder, then Build > Build APK(s).
Command line (needs the Android SDK): `./gradlew assembleRelease`
APK: `app/build/outputs/apk/release/app-release.apk` (signed with the debug key, installs directly).

GitHub: push this folder to a repo; the included workflow builds the APK and attaches it as an
artifact on the Actions run.

## Tips on the phone
- Allow notifications and location when asked.
- Settings > Apps > Rain Alert > Battery > Unrestricted, so checks are not delayed by battery saving.
