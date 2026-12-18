# SkyTouch

SkyTouch is a native Kotlin/Jetpack Compose Android app for user-controlled phone navigation with Arabic and English text/voice commands.

## Current capabilities

- Android 8.0+ (API 26+) project; compile/target SDK 35.
- Dark Compose settings screen.
- Encrypted local provider settings using AndroidX Security Crypto.
- Optional Gemini and OpenAI-compatible API configuration.
- Arabic/English local command routing for Back, Home, Recents, Stop and launching apps.
- Accessibility-service global navigation actions.
- Permission-gated floating controls with a persistent notification and Stop button.
- Voice recognition component with partial and final transcript callbacks.
- GitHub Actions debug APK build.

## Privacy and safety

SkyTouch does not capture screenshots, scrape arbitrary app content, or autonomously send messages, place calls, make purchases, delete content, or change security settings. Sensitive operations remain under the user's direct control. AI configuration is optional; local navigation commands do not require an API key.

The floating service requires the user to grant Android's "Display over other apps" permission. Global navigation requires the user to enable SkyTouch in Accessibility settings. Microphone permission is requested only when voice input is used.

## Build

1. Install Android Studio (Ladybug or newer) and Android SDK Platform 35.
2. Open this repository as a project.
3. Use JDK 17 and allow Gradle sync to finish.
4. Build **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

Or from a machine with Gradle and Android SDK configured:

```bash
gradle --no-daemon :app:assembleDebug
```

APK output:

```
app/build/outputs/apk/debug/app-debug.apk
```

## GitHub Actions

Every push to `main`, pull request to `main`, or manual workflow dispatch runs the Android build. Download the `SkyTouch-debug-apk` artifact from the completed workflow run.

## Install on Samsung Galaxy A22

Download the debug APK, open it on the phone, and approve Android's package-install prompt. Then open SkyTouch and grant only the permissions you intend to use. Samsung settings labels can vary slightly by One UI version.

## Defaults

- Package: `com.skytouch`
- Minimum Android: 8.0 (API 26)
- Target Android: API 35
- JVM target: 17
- Default language: automatic
- Maximum planned steps: 12
