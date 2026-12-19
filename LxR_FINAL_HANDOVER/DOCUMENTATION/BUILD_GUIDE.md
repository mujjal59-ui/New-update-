# L.X.R Build & Reproducibility Guide

## Environment & Toolchain (Exact Versions Verified)
- **JDK:** OpenJDK `21.0.13.1` (Temurin LTS)
- **Gradle:** `9.3.1` (`gradle/wrapper/gradle-wrapper.properties`)
- **Android Gradle Plugin (AGP):** `9.1.1`
- **Kotlin:** `2.2.10` (`org.jetbrains.kotlin.plugin.compose`)
- **KSP:** `2.3.5`
- **Compose BOM:** `2024.09.00`
- **Firebase BOM:** `34.17.0`
- **compileSdk:** `36` (minorApiLevel 1)
- **minSdk:** `24` (LxR) / `26` (Smart Task Vault test app)
- **targetSdk:** `36`
- **Java Compatibility:** `JavaVersion.VERSION_11`
- **Environment Variable:** `ANDROID_SDK_ROOT` configured (do **not** commit `local.properties`)

## Exact Commands

### Clean Build (only when needed)
```bash
./gradlew clean
```

### Debug APK Build
```bash
./gradlew :app:assembleDebug --console=plain
# Output: app/build/outputs/apk/debug/app-debug.apk
```

### Production Release APK Build (requires authorized keystore)
```bash
export KEYSTORE_PATH=/secure/path/to/my-upload-key.jks
export STORE_PASSWORD='***'
export KEY_PASSWORD='***'
./gradlew :app:assembleRelease --console=plain
# Output: app/build/outputs/apk/release/app-release.apk
```

### Unit / Regression Test Suites
```bash
./gradlew :app:testDebugUnitTest \
  --tests "com.example.LxrAllFixesTest" \
  --tests "com.example.LxrAppBuilderUnitTest" \
  --tests "com.example.LxrV243FullRequirementsTest" \
  --tests "com.example.LxrV270UpdateTest" \
  --tests "com.example.LxrV271UpdateTest" \
  --tests "com.example.LxrV272UpdateTest" \
  --tests "com.example.LxrV275UpdateTest" \
  --tests "com.example.LxrV276UpdateTest" \
  --console=plain
```

### APK Signature Verification
```bash
$ANDROID_SDK_ROOT/build-tools/36.0.0/apksigner verify --verbose --print-certs <path-to-apk>
$ANDROID_SDK_ROOT/build-tools/36.0.0/aapt2 dump badging <path-to-apk> | head -n 10
```

### SHA-256 Verification
```bash
sha256sum <path-to-apk>
```

### Standalone Generated Test App (`Smart Task Vault`)
```bash
gradle -p GeneratedTestApp/smart_task_vault assembleDebug --console=plain
# Missing-keystore guard test (expected exit=1):
gradle -p GeneratedTestApp/smart_task_vault assembleRelease --console=plain
```
