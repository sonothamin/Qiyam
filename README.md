<div align="center">

<img src="art/icon.svg" width="96" alt="Qiyam icon">

# Qiyam · قيام

**A free and open source prayer tracker for Android.**

[Download the beta](https://github.com/sonothamin/Qiyam/releases) · [License](LICENSE) · [Buy me a coffee](https://www.supportkori.com/sonoth)

</div>

## Features

| | |
|---|---|
| **Times** | Worked out on your phone, with forbidden times and a choice of methods |
| **Tracking** | Log each prayer, see your calendar and stats, make up missed ones |
| **Reminders** | At the start, ahead of it, or before time runs out; a Friday warning after missed Jumu’ahs |
| **Qibla** | A compass toward Makkah |
| **Widgets** | 2×2, 4×1 and 4×2 |
| **Backup** | Import and export as JSON |
| **Languages** | English, বাংলা, العربية, हिन्दी, اردو; add one with a JSON file in `app/src/main/assets/lang` |

Searching for a place and using the map need a connection.

## Install

Needs Android 8.0 or later. Download the APK from [Releases](https://github.com/sonothamin/Qiyam/releases). It is a beta debug build, so export a backup before updating.

## Build

JDK 17 and Gradle 9.4.1:

```sh
gradle :app:assembleDebug
```

## Note on elevation

Times are not corrected for elevation. The correction depends on height above the visible horizon, not above sea level, so it cannot be worked out from a location.

## Credits

- [Adhan](https://github.com/batoulapps/adhan-java) for prayer time calculation (MIT)
- Reem Kufi and Noto Kufi Arabic fonts ([OFL](OFL-fonts.txt))

Qiyam is licensed under [GPL-3.0](LICENSE).
