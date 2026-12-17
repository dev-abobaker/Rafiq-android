# رفيق — Rafiq

Rafiq is an Android app for prayer times, the adhan, adhkar, a Quran mushaf page, the qibla and
reminders. It is free, and it is free software: anyone may use it, study it, change it and share
it under the licence below.

- Package: `abobaker.rafiq.premium`
- Minimum Android: 5.0 (API 21); built against API 37
- Language: Kotlin, no third-party runtime libraries beyond AndroidX and Material Components
- Prayer times are computed on the phone; the app works offline
- Version: 1.0.0 is the first public release; the scheme from here is 1.0.1, 1.1.0 and so on

## Building

You need JDK 17 and an Android SDK with platform 37 installed.

```
./gradlew assembleRelease
```

The release build is signed when a `keystore.properties` sits in the project root with your own
keystore:

```
storeFile=/path/to/your.jks
storePassword=...
keyAlias=your_alias
keyPassword=...
```

Without that file the build produces an unsigned APK. No keystore, no key and no password is part
of this source, and none ever will be.

## What is not in this source tree

Four kinds of file are deliberately left out, because their terms do not let me publish them:

- **The adhan and adhkar recordings** (`app/src/main/res/raw`). They were made by the reciters and
  publishers named in the app and are used here for personal listening only. Add your own files
  under the same names, or remove the references, before you build.
- **The Uthmanic Hafs mushaf font** (`app/src/main/res/font/uthmanic_hafs.ttf`), which comes from
  the King Fahd Glorious Quran Printing Complex and carries its own terms. Obtain it from KFGQPC
  yourself if your use allows it.
- **The Madani mushaf page layout** (`app/src/main/assets/mushaf`), 604 page files from the same
  Complex, held for personal use.
- **The tafsir text** (`app/src/main/assets/tafsir`): Al-Muyassar from the King Fahd Complex and
  As-Saadi. Both are personal-use copies, not for redistribution.

With those four left out the app builds and runs, but the printed mushaf page and the tafsir
screens have no data until you add your own copies.

## What is included, and under what licence

- The code: GNU GPL v3, see `LICENSE`.
- **Quran text and its surah, juz and page lists** (`app/src/main/assets/quran_*.tsv`): the Tanzil
  Project, CC BY 3.0, verbatim and unmodified.
- **City names** (`app/src/main/assets/cities.tsv`): GeoNames, CC BY 4.0.
- **Fonts** in `app/src/main/res/font`: Amiri, Amiri Quran and Readex Pro, all under the SIL Open
  Font Licence 1.1; the Amiri licence text ships in `app/src/main/assets/amiri_ofl.txt`.
- The launcher icon, the widget previews and the app's own tone are made for this project.

## Update check

`core/Updates.kt` asks GitHub for the newest release of this repository. It installs nothing: when
a newer version exists the app offers the release page and the user opens it. Point it at another
repository by changing `REPO` and `RELEASES_API` together.

## Licence

Rafiq is free software under the GNU General Public License, version 3. The full text is in
`LICENSE`.

In one line, for a fork: if you change this code and distribute the result, you have to publish
your changed source under the same licence.

Copyright (C) 2026 Abobaker Ahmed
