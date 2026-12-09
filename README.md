# NEXOS

NEXOS is an Android home-screen launcher inspired by the iOS 26 Liquid Glass visual language.

## Version 1.0 foundation

- Android HOME launcher entry point
- Installed app discovery and launching
- App search
- Clock and localized date
- Glass-style dock
- Automatic light/dark theme following Android system settings

## Build and publish APK

APK publication is handled by GitHub Actions. Push a version tag such as `v1.0.0` to build the installable APK and attach it to GitHub Releases.

The workflow deliberately does **not** upload APKs as Actions artifacts or commit APK files to the repository. The APK is published only as a GitHub Release asset.

## Android project

- Kotlin
- Jetpack Compose
- Minimum Android version: 8.0 (API 26)
- Package: `ru.nexos.launcher`

## Development signing

The initial release build uses the Android debug signing key so the APK can be installed for testing. Before distribution through an app store, configure a private release keystore and keep its credentials in GitHub Actions secrets.
