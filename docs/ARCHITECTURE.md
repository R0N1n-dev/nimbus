# Architecture Notes

## Module graph
`app` → `core:data` → `core:domain`; `app` → `core:designsystem`. Domain has no
Android dependencies; data depends on Android only for SQLite/DataStore/Keystore/
MediaStore; designsystem is pure Compose.

## Threading model
- UI: Compose state from `Flow.stateIn(WhileSubscribed(3s))`.
- Queue: `DownloadCoordinator` runs one supervisor coroutine combining
  `observeActive()` + settings; per-task `Job` map on `Dispatchers.Default`.
- Engine: workers on `Dispatchers.IO`; progress events on a channelFlow.
- DB writes throttled to 1/700ms per task (progress) plus mandatory writes on
  status transitions.

## Download lifecycle
```
QUEUED ──coordinator picks──▶ DOWNLOADING ──▶ COMPLETED (MediaStore publish)
   ▲                              │
   └──resume── PAUSED ◀──pause/cancel/crash──┘
                                  └──▶ FAILED (retryable flag on event)
```
Staging: engine writes `files/staged/<id>-<name>.part` + sibling `.journal`
(segment → next unwritten byte). On `Completed`, coordinator publishes via
`MediaStoreWriter`, sets `destinationPath`, deletes the staged file.

## Failure semantics
- HTTP ≥400 at probe or range → `EngineEvent.Failed(reason, retryable=true)`.
- Checksum mismatch → event emitted first, then non-retryable failure.
- Worker exceptions (non-IO, e.g. bugs) → retryable=false is preserved by
  `is IOException` check in the catch-all.
- `MaintenanceWorker` + `crashRecovery()` never mark tasks failed on their own —
  they only pause stale DOWNLOADING/FETCHING rows.

## Design system conventions
- Color: everything reads `NimbusThemeValues.palette` (28-tone custom palette),
  not Material colors; Material3 theme is wrapped for interop components only.
- Type: `NimbusType` (Manrope variable, 8 styles). No raw `MaterialTheme.
  typography` usage.
- Interaction: `pressScale` spring modifier on all tappables; selection states
  animate color + scale (chips at 0.97↔1.0).
- Shape: 24dp cards, 28dp bottom bar, 16dp icon tiles — no elevation/shadows.

## Extension points
- `VideoExtractionEngine` / `TorrentEngine` interfaces: swap in real engines
  without touching the queue (constructor injection in `AppContainer`).
- `HttpSegmentedEngine(downloadsDir)` — injectable staging for tests.
- `EngineEvent` is additive-friendly (sealed interface; new events require
  updating coordinator's `when`, which the compiler enforces).
