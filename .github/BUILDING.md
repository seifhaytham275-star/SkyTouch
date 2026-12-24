# SkyDive build verification

The Android workflow uses JDK 17 and Gradle 8.9. It runs `:app:testDebugUnitTest` before `:app:assembleDebug`, then publishes the debug APK as the `SkyDive-debug-apk` artifact.

For the Windows companion, run `python -m compileall -q SkyTouch-Windows` and `PYTHONPATH=SkyTouch-Windows python -m unittest discover -s SkyTouch-Windows/tests -v`.

The Android application ID (`com.skytouch`) and repository name (`SkyTouch`) are compatibility identifiers and should not be renamed as part of display-brand updates.