# Workspace Scanner

Offline document scanner for Android: scan to PDF, convert images to Word/Excel/PowerPoint, English + Indonesian UI, zero watermarks. See `SPEC.md` for the full specification.

## Build the APK

### Option A: Android Studio (easiest)
1. Install Android Studio (Ladybug or newer) with the Android SDK 35.
2. **File → Open** this folder. Let Gradle sync (downloads dependencies; Studio generates the wrapper).
3. **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
4. APK: `app/build/outputs/apk/debug/app-debug.apk`. Copy it to the phone and install it (allow "install unknown apps").

### Option B: command line
Requirements: JDK 17, Android SDK (platform 35, build-tools), Gradle 8.9.
```bash
export ANDROID_HOME=$HOME/Android/Sdk
gradle wrapper --gradle-version 8.9        # once; creates ./gradlew
./gradlew :app:testDebugUnitTest           # unit tests (naming, structurer, writers)
./gradlew :app:assembleDebug               # → app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease             # → app/build/outputs/apk/release/app-release.apk
```
The release build is minified. Without a keystore it is signed with the debug key (installable, not Play-Store ready). To sign with your own key:
```bash
keytool -genkeypair -v -keystore ws.jks -alias ws -keyalg RSA -keysize 2048 -validity 10000
export WS_KEYSTORE=$PWD/ws.jks WS_KEYSTORE_PASSWORD=... WS_KEY_ALIAS=ws WS_KEY_PASSWORD=...
./gradlew :app:assembleRelease
```

### Option C: GitHub Actions (no local setup)
Push the folder to a GitHub repo; `.github/workflows/build-apk.yml` runs the tests, builds debug + release APKs and uploads them as the `WorkspaceScanner-apk` artifact.

## Notes
- ABIs: the build includes `arm64-v8a` and `armeabi-v7a` (OpenCV is native). Add `"x86_64"` in `app/build.gradle.kts` to run on a PC emulator. Expect an APK of roughly 40–60 MB.
- Required permission: `CAMERA` (requested at first scan). No storage or internet permission.
- First thing to test on a device: Onboarding language tap (UI should switch instantly), then scan → edit → export PDF, then image → Word.

## Libraries
CameraX 1.3.4 · OpenCV 4.9.0 · ML Kit text-recognition 16.0.1 · Compose BOM 2024.10.01 · Navigation-Compose 2.8.2 · AppCompat 1.7.0 (locale switching) · ExifInterface 1.3.7 · kotlinx-coroutines 1.8.1 (+play-services for `Task.await`). PDF/DOCX/XLSX/PPTX writers are in `core/` with no dependencies.
