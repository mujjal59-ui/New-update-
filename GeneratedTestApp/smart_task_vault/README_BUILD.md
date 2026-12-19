# Smart Task Vault
Package: `com.lxr.testapp.taskvault`
Category: Productivity App (প্রোডাক্টিভিটি ও টু-ডু)
Language: Kotlin + Jetpack Compose
Min SDK: Android 8.0 (API 26)

## Description
Multi-screen persistent task and note manager with SQLite CRUD and settings.

## Termux Free Build Commands
```bash
pkg install -y openjdk-17 gradle aapt2
gradle assembleDebug -Pandroid.aapt2FromMavenOverride=$(command -v aapt2)
```