# Volta

A free, premium-feeling Android battery monitor. Kotlin + Jetpack Compose, minSdk 26.

## Run it

1. Open this folder in **Android Studio** (Ladybug or newer). Let Gradle sync.
2. Plug in your phone with USB debugging on, press **Run ▶**.

## What's in v0.1

| Area | What it does |
|---|---|
| **Now** | Liquid battery hero, rolling %, time to full / time left, live watts curve, temp · voltage · current, health %, cycles, capacity, unstable-charger warning |
| **History** | Every charge session saved automatically: % gained, duration, avg/peak watts, max temp |
| **Health** | Estimated health ring, cycles, Android's health status, charger ranking by real speed |
| **Alarms** | Charge limit, low battery, high temperature, with iOS-style switches and stepped sliders |
| **Standby** | Pure-black nightstand clock with battery ring and burn-in drift (moon button) |
| **Background** | Foreground service: live notification, session logging, alarms, update checks |
| **Feel** | Spring animations everywhere, crisp haptics (no buzz), floating glass tab bar |

## Updates without the Play Store

Volta checks this repo's **GitHub Releases** every 6 hours. When a newer version exists it
shows a notification and an in-app banner → tap → it downloads the APK → tap → Android's installer updates it.

**One-time setup**

1. Put the code on GitHub as a **public** repo.
2. In `app/build.gradle.kts`, set `UPDATE_REPO` to `"your-username/your-repo"`.
3. Create a release key (keep it safe forever — every update must use the same key):
   ```
   keytool -genkey -v -keystore volta-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias volta
   ```
4. Add two repo secrets (Settings → Secrets and variables → Actions):
   - `KEYSTORE_BASE64` → output of `base64 -i volta-release.jks`
   - `KEYSTORE_PASSWORD` → the keystore password (key alias is `volta`, key password is the same)
5. For local signed builds, create `keystore.properties` in this folder (git-ignored):
   ```
   storeFile=/path/to/volta-release.jks
   storePassword=...
   keyAlias=volta
   keyPassword=...
   ```

**Shipping an update**

```
git tag v0.2.0
git push origin v0.2.0
```
GitHub Actions builds the signed APK and publishes the release. Phones running Volta pick it up.

> Install the first copy from a **release-signed** APK (from a GitHub release), not from Android Studio's debug Run — debug and release keys differ, so a debug install can't be updated by a release APK.

When moving to the Play Store, remove the `INTERNET` and `REQUEST_INSTALL_PACKAGES` permissions and the `update/` package.
