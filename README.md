# Nimbus

A local-first, multi-protocol download manager for Android. One place for direct
files, segmented multi-connection downloads, video pages, and magnet torrents —
no ads, no accounts, no telemetry.

![status](https://img.shields.io/badge/build-passing-brightgreen) ![kotlin](https://img.shields.io/badge/Kotlin-2.5-purple) ![compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202025-blue) ![license](https://img.shields.io/badge/license-GPL--friendly-informational)

## Highlights

- **Multi-protocol**: HTTP(S)/FTP direct files, segmented resumable downloads
  (up to 128 parallel byte-range connections), video page extraction, magnet links.
- **Resumable by design**: per-segment `.journal` files survive process death;
  interrupted tasks auto-pause and resume.
- **Flat-pastel UI**: custom `Palette`-driven design system (paper light / warm
  dark / AMOLED), Manrope variable type, floating bottom bar, springy chips,
  progress rings — zero Material-default look.
- **Better UX everywhere**: clipboard + share-target + VIEW-intent link capture,
  parse preview before you commit, live aggregate queue ring, filterable queue,
  searchable library with tap-to-open, per-task detail sheets.
- **Native stack**: 100% Kotlin, Jetpack Compose, OkHttp, coroutines/Flow,
  Room-style SQLite hand-rolled for zero bloat, WorkManager maintenance,
  foreground service with data-sync type, DataStore settings, AndroidKeyStore
  credential store, MediaStore publishing.

## Modules

```
app/                 Compose UI, queue coordinator, foreground service, worker
core/designsystem/   Flat-pastel design system (Palette, NimbusType, components)
core/domain/         Models, engines contracts, link parser, use cases, checksums
core/data/           SQLite db, repositories, HttpSegmentedEngine, MediaStore writer
```

## Build & test

```bash
./gradlew :app:assembleDebug          # APK at app/build/outputs/apk/debug/
./gradlew :core:domain:test :core:data:testDebugUnitTest
```

Requires JDK 17+ and Android SDK (compileSdk 37, minSdk 26).

## Verification

| Check | Result |
| --- | --- |
| `:core:domain` unit tests (LinkParser, SegmentPlanner, TokenBucket, ChecksumEngine, Mappers) | 23/23 pass |
| `:core:data` unit tests (HttpSegmentedEngine + PartFileStore + journal, MockWebServer) | 5/5 pass |
| `:app:assembleDebug` | `app-debug.apk` builds clean |

## Engine internals

`HttpSegmentedEngine` probes the target (size, `Accept-Ranges`, filename), plans
byte-range segments via `SegmentPlanner`, then downloads them on `Dispatchers.IO`
with a shared work queue, a `TokenBucket` throttle, crash-safe journals, optional
SHA-256/MD5/SHA-1/CRC-32 verification, and MediaStore staging on Android.

## Status

Ships today: direct + segmented HTTP with resume, checksum verification, global
speed caps, queue orchestration, notifications, browser, library, settings,
biometric lock. Torrent and yt-dlp integration are wired behind pluggable engine
interfaces with graceful "engine not bundled" failures — see `docs/BRAINSTORM.md`
for the roadmap.
