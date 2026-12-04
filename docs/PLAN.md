# Nimbus — Implementation Plan (executed)

## North star
A download manager that feels like a calm utility: you hand it a link, it does
the heavy lifting, and you always know exactly what is happening. Native Android
stack only. Flat-pastel aesthetic, zero Material-default chrome.

## Architecture (as built)

```
┌────────────────────────── app ──────────────────────────┐
│ Compose UI (Home/Queue/Library/Browser/Settings)        │
│ NimbusApp: theme + biometric LockGate + NavHost + sheet │
│ DownloadCoordinator ── DownloadService (foreground)     │
│ MaintenanceWorker (12h) + crash recovery on cold start  │
└──────────────┬───────────────────────────────────────────┘
┌──────────────┴──────────── core:data ───────────────────┐
│ DownloadDao + NimbusDb (SQLite)   DownloadRepositoryImpl│
│ HttpSegmentedEngine  YtDlpVideoEngine  TorrentEngine    │
│ PartFileStore (.part + .journal)  MediaStoreWriter      │
│ SettingsDataStore (DataStore)  KeystoreCredentialStore  │
└──────────────┬───────────────────────────────────────────┘
┌──────────────┴──────────── core:domain ─────────────────┐
│ DownloadTask/TaskStatus/DownloadType  EngineEvent       │
│ LinkParser (URL/magnet/video/torrent-file)              │
│ SegmentPlanner · TokenBucket · ChecksumEngine           │
│ Use cases: ParseLinkUseCase · AddDownloadUseCase        │
└──────────────┬───────────────────────────────────────────┘
┌──────────────┴──────── core:designsystem ───────────────┐
│ Palette (PaperLight/Dark/Amoled) · NimbusType (Manrope) │
│ SoftCard · PillButton/GhostButton · SoftChip · IconTile │
│ ProgressRing/FlatLinearProgress/SegmentBar · BottomBar  │
│ LargeTopBar · EmptyState · BigPasteField · StatBadge    │
└─────────────────────────────────────────────────────────┘
```

## Delivery phases

1. **Core engines** — domain contracts, segment planner, token bucket, checksums,
   link parser. Unit-tested in isolation.
2. **Persistence** — hand-rolled SQLite (no Room codegen weight), FTS4 search,
   repositories, DataStore settings snapshot.
3. **Segmented HTTP engine** — probe → plan → parallel ranges → journal →
   finalize. MockWebServer integration tests including failure paths.
4. **Design system** — palette/type first, then components with press-scale
   micro-interactions and animated progress.
5. **App shell** — manual-DI container, queue coordinator (max-concurrent from
   settings, throttled DB writes, MediaStore publish on completion), foreground
   service with aggregate notification, WorkManager maintenance, crash recovery.
6. **UX layer** — intent/share/clipboard capture into Home paste field, parse
   preview badges, detail bottom sheet, filter chips, searchable library with
   FileProvider open, biometric gate.
7. **Hardening** — backup rules exclude secrets, singleTask activity, sticky
   service, network-safety defaults, no cleartext surprises (engine probes TLS,
   mixed-content handled by WebView defaults).

## Test strategy
- **Domain**: pure-JVM tests for parser edge cases, planner invariants
  (contiguous coverage, count clamping), bucket behavior, checksum verify.
- **Data**: MockWebServer dispatcher keyed on `Range` header verifies single
  connection, 4-way segmentation byte-identity, checksum event, and that HTTP
  404/500 surface as *retryable* `Failed` events (never raw exceptions).
- **App**: assembleDebug green; instrumentation suite slotted for next phase.

## Risk register (addressed)
- *Engine throws before emitting Failed* → fixed: probe/store setup inside the
  failure-handling scope; all errors map to `EngineEvent.Failed`.
- *MockWebServer FIFO starves range workers* → fixed with a Range-aware
  `Dispatcher`.
- *Downloads written to `~/Downloads` on device* → fixed: injectable staging dir
  (app-private) + MediaStore publish.
- *Process death mid-download* → journals + crash recovery marking
  DOWNLOADING→PAUSED on cold start.
