# SkyDive

SkyDive is a personal, local-first task assistant with an Android floating voice interface and a Windows desktop companion. The GitHub repository remains `SkyTouch` and the Android application ID remains `com.skytouch` so existing installs and update paths are preserved.

## Android

- Native Kotlin + Jetpack Compose; Android API 26+; target SDK 35; JDK 17.
- A compact, draggable, light-blue floating control panel with voice input, audio-level waveform, text commands, Back/Home/Cancel controls, and persistent notification.
- English and Arabic local commands for launching apps, navigation, searching, task cancellation, and showing/hiding the panel.
- Screen-aware, multi-step AI planner with bounded execution, failure recovery, and duplicate-action protection.
- Android Accessibility integration for visible UI structure, clicking, ordinary text entry, and scrolling. Passwords and editable field contents are excluded from model context.
- Explicit user confirmation for sensitive or irreversible actions; app installation always remains in Android/Google Play UI.
- HTTPS document/media downloads and local PDF creation.
- Gemini model discovery and Flash-model selection, plus OpenAI-compatible endpoints. API credentials are encrypted locally.
- Optional long-term preferences and completed-task memory, stored locally and controlled by a setting.

## Windows

The `SkyTouch-Windows` directory contains the Windows desktop companion. It uses UI Automation, screen capture, a bounded observe-plan-act-verify loop, Gemini/OpenAI-compatible endpoints, and Arabic/English speech output.

## Setup

### Android

1. Install the debug APK and open SkyDive.
2. Add a Gemini API key or configure an OpenAI-compatible endpoint in AI configuration.
3. Enable SkyDive under Android Accessibility settings.
4. Grant Display over other apps to use the floating panel.
5. Grant microphone permission only if voice input is wanted.
6. Start the floating panel. The panel can remain active while switching between apps.

### Windows

See [`SkyTouch-Windows/README.md`](SkyTouch-Windows/README.md) for Python setup and configuration. API keys are stored in the local `config.json`; keep that file private and do not commit it.

## Build and test

```bash
gradle --no-daemon :app:testDebugUnitTest :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions runs the Android unit tests before assembling the debug APK and uploads the `SkyDive-debug-apk` artifact.

For Windows syntax validation:

```bash
python -m compileall -q SkyTouch-Windows
```

## Platform and safety boundaries

SkyDive is a user-authorized assistant, not unrestricted remote control. Android requires the user to grant Accessibility, overlay, and microphone permissions. Apps with limited accessibility metadata may not expose enough information to automate reliably. It cannot silently grant permissions, bypass authentication, or silently install APKs. Sending, publishing, purchasing, payments, transfers, calling, deleting, and account/security changes require explicit user control or confirmation. Review text before submitting it. Cloud planning can transmit visible screen context to the configured provider; do not use it on private screens.

## Compatibility identifiers

- Display name: `SkyDive`
- Android application ID: `com.skytouch` (preserved for compatibility)
- GitHub repository: `seifhaytham275-star/SkyTouch` (preserved as requested)
- Minimum Android: 8.0 / API 26
- Target Android: API 35
- JVM target: 17
