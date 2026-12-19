# L.X.R Project Architecture & Runtime Overview

## Core Application Identity
- **Package / Application ID:** `com.aistudio.riyaai.krmxvp`
- **Version:** `2.70.6` (`versionCode = 94`)
- **Framework:** Kotlin + Jetpack Compose + Material 3 + Coroutines/Flow + Room + DataStore + Firebase AI Logic / Auth / Firestore + CameraX + OkHttp

## Key Subsystems Added / Repaired in Phase 1
- `com.example.builder.LxrInternalRuntimeExecutor`
  - Distinguishes `PROOT_LINUX_USERSPACE`, `ANDROID_SH_FALLBACK`, and `EXTERNAL_TERMUX_BRIDGE`
  - Auto-detects `libproot.so` / `bin/proot` + valid Linux `rootfs`
  - Probes tool availability, checks storage (`StatFs`), redacts secrets, blocks destructive commands, tracks/terminates active processes, supports streaming output
- `com.example.builder.AppMultiScreenPersistentTemplates` & `AppProjectTemplates`
  - Generates real 3-screen Navigation Compose apps (`HomeScreen`, `EditorScreen`, `SettingsScreen`) backed by `SQLiteOpenHelper` v2 (+ `onUpgrade` migration + parameterized CRUD) and `SharedPreferences`
  - Fails release builds loudly (`GradleException`) when `keystore.properties` is missing (zero debug fallback)
- `com.example.builder.AppBuilderModels` & `LxrAppEngineeringQualityGate`
  - 12 strictly independent verification stages (`PROJECT_GENERATED` through `DEVICE_FUNCTIONALITY_VERIFIED`)
  - Detects unsafe debug signing fallbacks, TODO/FIXME/STUB markers, empty `onClick`, mock stubs, hardcoded secrets, and cleartext HTTP
- `com.example.builder.LxrRootCauseRepairEngine`
  - Routes `Unresolved reference: AppCompatActivity` / `NavHost` errors into `DEPENDENCY_RESOLUTION` so missing dependencies are auto-repaired
- `com.example.skills.LxrSecurityApprovalGuard`
  - Secret scanner with negative lookahead excluding dynamic property/env/BuildConfig lookups

## Full Linux Runtime Architecture & Missing Components
- **Current operational mode on devices without PRoot:** `ANDROID_SH_FALLBACK` (`/system/bin/sh`)
- **Missing components for genuine Full Linux userspace (`PROOT_LINUX_USERSPACE`):**
  1. ABI-matched `libproot.so` / executable PRoot binary (`arm64-v8a` / `armeabi-v7a` / `x86_64`) — note GPL-2.0 licensing requirements
  2. Compatible Linux rootfs (`bin/sh` + `etc/os-release` or `etc/alpine-release`) provisioned under `filesDir/lxr_linux_runtime/rootfs/` (~150 MB Alpine or ~450 MB Debian)
  3. On-device verification of `apt`/`apk`/`python3`/`git`/`node` execution and persistent `/root` storage
- **Optional fallback:** External Termux bridge (`termux: ...`) remains optional, never forced for default shell commands.
