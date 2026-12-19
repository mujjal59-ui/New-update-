# L.X.R Release Signing & Version Increment Guide

## Current Status: `BLOCKED` (Missing Production Keystore)
`app/build.gradle.kts` (`signingConfigs.release`) expects:
- `KEYSTORE_PATH` (defaults to `${rootDir}/my-upload-key.jks`)
- `STORE_PASSWORD`
- `KEY_PASSWORD`
- `keyAlias = "upload"`

None of these credentials are present in the container, and `my-upload-key.jks` does not exist.
Do **NOT** substitute `debug.keystore` for a Production Release and do **NOT** generate an unrelated key (doing so breaks upgrade compatibility over existing installs).

## Version Bump Checklist (Apply Once Authorized Keystore Is Supplied)
1. Confirm existing production certificate SHA-256 fingerprint matches your previously published LxR APK:
   ```bash
   keytool -list -v -keystore "$KEYSTORE_PATH" -alias upload
   ```
2. Update `app/build.gradle.kts`:
   - `versionCode = 95` (incremented from `94`)
   - `versionName = "2.70.7"` (incremented from `"2.70.6"`)
   - Keep `applicationId = "com.aistudio.riyaai.krmxvp"` unchanged!
3. Update `RiyaPersona.kt`, `AboutPage`, and `LxrV276UpdateTest.kt` version assertions to match `2.70.7` / `95`.
4. Build and verify:
   ```bash
   ./gradlew :app:assembleRelease --console=plain
   $ANDROID_SDK_ROOT/build-tools/36.0.0/apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
   sha256sum app/build/outputs/apk/release/app-release.apk
   ```
5. Preserve prior APK in `Apk/backup/` before publishing the new APK.
6. Run the Manual Android-Device Verification Checklist (including upgrade-in-place test over `v2.70.6`) before publishing to GitHub Releases.

## Secrets Security Reminder
- Never commit `my-upload-key.jks`, `keystore.properties`, `.env`, or API keys to Git or handover archives.
- Supply API keys via the **AI Studio Secrets panel** (injected via `.env` / `BuildConfig`).
