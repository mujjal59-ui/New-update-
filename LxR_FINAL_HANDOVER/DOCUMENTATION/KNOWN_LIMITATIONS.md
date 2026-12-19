# Known Limitations & Future Maintenance

## Current Known Limitations (Honest Inventory)
1. **No Production Signing Keystore (`BLOCKED`):** `my-upload-key.jks`, `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` are not present in this environment. Only Debug APKs could be built and signed.
2. **No Full Linux Runtime Provisioned (`BLOCKED` / `NOT VERIFIED`):** No PRoot binary or Linux rootfs is bundled. `ANDROID_SH_FALLBACK` (`/system/bin/sh`) is operational as a fallback, not Full Linux.
3. **No Android Emulator / ADB / Physical Device (`NOT VERIFIED`):** Installation, launch, upgrade-in-place, interactive Navigation Compose, SQLite restart persistence, voice hardware I/O, Accessibility screen reading, and camera tests must be run on a physical Android device or emulator.
4. **No Local Git Repository / GitHub Token / Original Baseline ZIP:** A push to `mujjal59-ui/New-update-` and a file-by-file diff against an external baseline ZIP could not be executed in this container.
5. **Host Tool Probe Caveat:** Robolectric self-test reports host Linux container tools (`python3`, `git`, `apt`, `node`, `gradle`), NOT Android device `/system/bin/sh` tools.
6. **Build Warnings:** Minor Kotlin deprecation/opt-in warnings across legacy/test files and `libandroidx.graphics.path.so` strip notice in `Smart Task Vault`. None block compilation.

## Future Maintenance Roadmap (When Ready)
1. Provision authorized production keystore and bump to `versionCode = 95`, `versionName = "2.70.7"` following `DOCUMENTATION/RELEASE_GUIDE.md`.
2. Execute `DOCUMENTATION/INSTALLATION_GUIDE.md` checklist on a physical Android device.
3. Optionally provision ABI-matched PRoot + Alpine/Debian rootfs under `filesDir/lxr_linux_runtime/` to activate `PROOT_LINUX_USERSPACE` (with GPL-2.0 notices).
4. Consider auditing the 22-agent execution workflow (15 existing agents + 7 GitHub skill modules) in a dedicated future phase.
5. Periodically clean up deprecation warnings (`Locale` constructor, `Icons.AutoMirrored.Filled.OpenInNew`, `ExperimentalCoroutinesApi` opt-ins).
