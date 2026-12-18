# SkyTouch

Native Android task agent built with Kotlin and Jetpack Compose. SkyTouch accepts Arabic and English text/voice commands and can plan a bounded sequence of actions on the device.

## Implemented project features

- Android API 26+ project, target SDK 35, JDK 17.
- Local command routing for opening apps, Back, Home, Recents and scrolling.
- Missing-app workflow: suggests the required app, waits for an explicit Install approval, opens its Google Play listing, checks whether installation completed, then attempts to launch the app and resume the task.
- User-enabled Android Accessibility Service for visible UI labels and controls.
- Password values and text currently inside editable fields are excluded from screen context.
- Screen-aware AI planner with a bounded 8-step execution loop.
- Accessibility actions for clicking visible controls, typing ordinary text into the focused non-password field, and scrolling.
- Restricted HTTPS downloads for common documents and media formats; executable/APK downloads are blocked.
- Local PDF generation in Downloads.
- Optional Gemini or OpenAI-compatible planning endpoint.
- Optional ElevenLabs text-to-speech using a configured voice ID and encrypted local API-key storage.
- Floating controls with a persistent notification and Stop control.
- GitHub Actions debug APK build.

## Important limitations

- This is an early Android agent, not a clone of any proprietary product. It does not have unrestricted control of every app or guaranteed sub-500ms response times.
- Current perception uses Android Accessibility UI structure and visible labels, not continuous screenshot/video capture. Apps that expose little accessibility information may not be understood.
- Android permission prompts and user interaction are required. SkyTouch cannot silently grant itself Accessibility, overlay, microphone, or screen-capture permissions. App installation is handled by Google Play or Android's system UI: after approving inside SkyTouch, the user must still confirm installation in the store. SkyTouch does not silently sideload APKs.
- Typing is limited to ordinary text in the currently focused, non-password field. Review text before submitting it.
- Sending messages, publishing, calling, payments, transfers, deletion, authentication secrets, and account/security changes are not automated.
- AI screen context can contain visible labels from the current app and is sent to the configured AI provider when cloud planning is used. Do not enable cloud planning on private screens. Passwords and editable field contents are filtered locally.
- Downloads are restricted to HTTPS and common document/media file extensions. A file extension alone does not guarantee a file is safe.

## Setup

1. Install the APK and open SkyTouch.
2. Configure a Gemini or OpenAI-compatible API endpoint and key for AI planning.
3. Optionally configure an ElevenLabs API key and a voice ID for spoken responses. Choose a voice you are authorized to use.
4. Enable SkyTouch under Android Accessibility settings to allow screen structure reading, clicking, typing, and scrolling.
5. Grant Display over other apps to use the floating control panel.
6. Grant microphone permission only if you want voice input.

API keys are stored using AndroidX EncryptedSharedPreferences. Never commit API keys to the repository.

## Build

Run: gradle --no-daemon :app:assembleDebug

APK output: app/build/outputs/apk/debug/app-debug.apk

GitHub Actions builds the debug APK on pushes to main, pull requests, and manual dispatch. Download the SkyTouch-debug-apk artifact only from a successful completed workflow.

## Defaults

- Application ID: com.skytouch
- Minimum Android: 8.0 (API 26)
- Target Android: API 35
- JVM target: 17