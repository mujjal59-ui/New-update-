# L.X.R Installation Guide & Manual Android-Device Verification Checklist

## Installation (USB / ADB)
```bash
# Install fresh Debug build (note: debug-signed APKs cannot upgrade over release-signed installs!)
adb install -r LxR-Debug.apk

# Install standalone App Builder test app (separate package: com.lxr.testapp.taskvault)
adb install -r SmartTaskVault-debug.apk
```

## Manual Android-Device Verification Checklist (Required — Currently `NOT VERIFIED`)

### A. LxR v2.70.6 Core Checks
- [ ] App installs cleanly and launches without crash
- [ ] Home screen, Settings back-stack (1st back exits sub-setting, 2nd back returns Home)
- [ ] About page displays `Version 2.70.6 (build 94)`
- [ ] All 13 personalities and 5 Wife sub-personalities switch cleanly and preserve distinct tone
- [ ] Voice system (`bn-BD`, 11 Gemini TTS options, bracket tag filtering)
- [ ] Dark Mode / System Mode toggles persist across restart
- [ ] Screen reading / Accessibility service detects foreground app & blocks unsafe actions when screen unreadable
- [ ] Internal Terminal runs the 9-command self-test and honestly displays `ANDROID_SH_FALLBACK` (or `PROOT_LINUX_USERSPACE` if provisioned)
- [ ] Upgrade-in-place over previously installed production-signed APK (requires production-signed `LxR-Release.apk`)

### B. `Smart Task Vault` (`com.lxr.testapp.taskvault`) Checks
- [ ] App installs and launches cleanly
- [ ] HomeScreen renders search bar, filter chips (`All`, `Active`, `Done`), FAB (`+`), Settings button
- [ ] Tap `+` → navigates to `EditorScreen`; verify validation rejects `< 2` character title
- [ ] Create record, save → returns to `HomeScreen` and displays record
- [ ] Edit record & toggle completion status → persists in SQLite
- [ ] Delete record via confirmation dialog → removed from list
- [ ] Open `SettingsScreen` → toggle Dark Theme, Show Completed, Default Filter (`SharedPreferences`)
- [ ] Force-stop / kill process and relaunch → verify SQLite records and `SharedPreferences` settings **persist across restart**
- [ ] Check Logcat for zero unhandled exceptions / ANRs
