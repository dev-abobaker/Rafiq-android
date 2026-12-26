<div align="center">

# Rafiq

**Your companion for prayer, the Quran, and daily remembrance.**

An offline-first Android app for prayer times, adhan, adhkar, the Quran, qibla direction, and reminders.

</div>

---

## Overview

Rafiq is a free and open-source Android application. Anyone may use, study, modify, and share it under the licence stated below.

Prayer times are calculated directly on the device. Core prayer-time functionality works offline.

| Project Detail | Value |
|---|---|
| Package Name | `abobaker.rafiq.premium` |
| Current Version | `2.0.0` |
| Minimum Android | Android 5.0 (API 21) |
| Compile SDK | API 37 |
| Programming Language | Kotlin |
| Runtime Dependencies | AndroidX and Material Components |
| Prayer Time Calculation | On-device, offline |

**Release History**

- **Version 2.0.0:** The second public release. The first public release was 1.0.0.

---

## Contents

- [Building](#building)
- [Release Signing](#release-signing)
- [Files Intentionally Excluded](#files-intentionally-excluded)
- [Included Content and Licences](#included-content-and-licences)
- [Update Mechanism](#update-mechanism)
- [Release Tag Convention](#release-tag-convention)
- [Licence](#licence)

---

## Building

### Requirements

- JDK 17
- Android SDK with Android platform 37 installed

### Build a Release APK

Run the following command from the project root:

```bash
./gradlew assembleRelease
```

### Release Signing

To sign the release build, create a `keystore.properties` file in the project root and configure your own keystore:

```properties
storeFile=/path/to/your.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=YOUR_KEY_ALIAS
keyPassword=YOUR_KEY_PASSWORD
```

If `keystore.properties` is absent, the build produces an **unsigned APK**.

> **Security Note**
>
> This repository does not contain a keystore, signing key, or password. Never commit your personal keystore or signing credentials to source control.

---

## Files Intentionally Excluded

Some assets are deliberately excluded from this source tree because their respective terms do not permit redistribution.

<details>
<summary><strong>🔊 Adhan and Adhkar Recordings</strong></summary>

**Expected location:** `app/src/main/res/raw`

The recordings were made by the reciters and publishers identified in the app and are used for personal listening only.

Before building, either:

- Add your own appropriately licensed audio files using the expected resource names.
- Remove the corresponding resource references from the project.

</details>

<details>
<summary><strong>📖 Uthmanic Hafs Mushaf Font</strong></summary>

**Expected location:** `app/src/main/res/font/uthmanic_hafs.ttf`

This font comes from the King Fahd Glorious Quran Printing Complex (KFGQPC) and is subject to its own terms.

Obtain the font directly from KFGQPC and use it only if your intended use is permitted by those terms.

</details>

<details>
<summary><strong>📄 Madani Mushaf Page Layout</strong></summary>

**Expected location:** `app/src/main/assets/mushaf`

The 604 page files originate from the King Fahd Glorious Quran Printing Complex and are retained for personal use. They are not included in this repository.

</details>

<details>
<summary><strong>📚 Tafsir Texts</strong></summary>

**Expected location:** `app/src/main/assets/tafsir`

The excluded texts are:

- Al-Muyassar, from the King Fahd Glorious Quran Printing Complex.
- Tafsir As-Saadi.

The copies used by the project are for personal use and are not included for redistribution.

</details>

### Building Without the Excluded Assets

The application can still be built and run without these four asset groups. However:

- The printed Mushaf page will not have its page data.
- The tafsir screens will not have their text data.

You must provide your own copies where your intended use and the applicable terms permit.

---

## Included Content and Licences

The following material is included in the repository and remains subject to its stated licence.

| Material | Repository Path | Licence / Terms |
|---|---|---|
| Application source code | `LICENSE` | GNU General Public License v3.0 |
| Quran text and surah, juz, and page indexes | `app/src/main/assets/quran_*.tsv` | Tanzil Project — CC BY 3.0 |
| City names | `app/src/main/assets/cities.tsv` | GeoNames — CC BY 4.0 |
| Readex Pro font | `app/src/main/res/font/readex_pro.ttf` | SIL Open Font Licence 1.1, stated in the font file's own metadata |
| Launcher icon and widget previews | `app/src/main/res` | Created for this project |

The alert tone the app ships (`rafiq_tone`) is Android's own default timer tone, a sound that comes with the operating system and was not made for this project. No audio files are included in this repository; the adhan and adhkar recordings are excluded, as described above.

### Quran Text Attribution

The Quran text and its associated surah, juz, and page lists are sourced from the Tanzil Project. They are reproduced verbatim and without modification under CC BY 3.0.

---

## Update Mechanism

The update checker is implemented in:

```text
core/Updates.kt
```

It queries GitHub for the latest release of the configured repository.

The updater does **not** install anything automatically.

When a newer release is available:

1. The app downloads the release asset.
2. The downloaded APK is handed to Android's package installer.
3. The user chooses whether to proceed with installation.

### Configure Another Repository

To point the update checker at a different repository, change both constants together:

- `REPO`
- `RELEASES_API`

Keep them aligned with the same GitHub repository.

---

## Release Tag Convention

Release tags carry both the application version and the build number.

| Tag | Version | Build |
|---|---|---|
| `v2.0.0-2` | `2.0.0` | `2` |
| `v2.0.0` | `2.0.0` | `0` |

A tag without a hyphen is interpreted as build `0`.

### How Update Comparison Works

The installed version and build pair are read from Android at runtime for this package. The app therefore compares releases against the version actually installed on the device.

A release is considered an update only when:

- Its version is **strictly higher** than the installed version; or
- Its version is the same and its build number is **strictly higher**.

An equal or lower version/build pair is not offered as an update.

### APK Asset Naming

The updater selects the **first release asset** whose filename starts with:

```text
Rafiq-
```

Name the uploaded APK accordingly, for example:

```text
Rafiq-2.0.0.apk
```

> **Important:** Include the build number in every release tag. Otherwise, a rebuild of the same application version will not be offered as an update.

---

## Licence

Rafiq is free software licensed under the **GNU General Public License, version 3 (GPL-3.0)**.

The complete licence text is available in [`LICENSE`](LICENSE).

In short: if you modify this code and distribute your modified version, you must make the corresponding source code available under the same licence.

---

<div align="center">

**Rafiq**

Copyright © 2026 Abobaker Ahmed

</div>
