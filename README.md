<div align="center">

# SkinHolder App

**Your Counter-Strike skins and their price records on Android.**

[![Release](https://img.shields.io/github/v/release/jagobainda/SkinHolderApp?color=a78bfa)](https://github.com/jagobainda/SkinHolderApp/releases/latest)
![Android 9+](https://img.shields.io/badge/android-9%2B-60a5fa)
![Kotlin](https://img.shields.io/badge/kotlin-android_views-f97316)
[![License](https://img.shields.io/github/license/jagobainda/SkinHolderApp?color=a78bfa)](LICENSE.txt)

<img src="docs/screenshot.png" alt="SkinHolder App showing the home summary, the list of price records and the item list" width="900">

</div>

## What it does

SkinHolder App is the Android client of SkinHolder. It keeps your items and
prices them on Steam, CSFloat and Buff.

- **Home**: totals of the last record, latency of each market and change over the
  last week, month and year.
- **Records**: price all your items and save the result, filter past records by
  date and open the prices of each one.
- **Items**: search, add and edit your items with their quantity and average
  purchase price.

The interface is in Spanish. You need a SkinHolder account, and registration is
private for now: the sign-in screen explains how to request one.

## Build

With JDK 17 and the Android SDK:

```sh
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`. See
[build and validation](.agents/build-and-validation.md) for the full checks and
release signing.
