# Nimbus — Feature Brainstorm

Ideas captured from the concept brief plus ideation passes. Grouped by
impact/effort. Shipped items marked.

## Shipped
- Multi-connection segmented HTTP downloads with resume + journals
- Checksum verification (CRC-32, MD5, SHA-1, SHA-256, SHA-512)
- Global + per-task speed caps (token bucket)
- Link parsing: video pages, direct files, magnets, .torrent URLs
- Share-target / VIEW-intent / clipboard link capture with parse preview
- Queue with max-parallel from settings, pause/resume all, filters
- Foreground service, aggregate progress notification, notification permission ask
- Crash recovery (stalled → paused) + 12h maintenance worker
- Library: search, category chips, tap-to-open via FileProvider/MediaStore
- Built-in browser that forwards download links into the queue
- Settings: theme (system/light/dark), AMOLED, parallelism, connections,
  speed cap presets, clipboard capture, auto-retry, app lock, sequential
  torrents, torrent Wi-Fi-only
- Flat-pastel design system, Manrope variable type, springy micro-interactions
- Onboarding walkthrough (share-target, engine, security) with first-launch gate
- Task cards: live ETA, video thumbnails (Coil), completion haptic
- Batch import — paste many links at once → multi-add with summary snackbar
- Per-protocol connection limits (file/video) wired to engine + settings UI
- Format picker in the detail sheet (resolution · container · size · fps)
- yt-dlp path setting — engine activates when a binary path is provided
- Undo snackbar on removals, dynamic-color (Material You) option
- Home ring flourish at 100%, drag-handle-free queue polish

## Next up (high impact, low–medium effort)
1. **Bundle yt-dlp binaries** — ship yt-dlp/ffmpeg per-ABI so video extraction
   works out of the box (path setting + format picker + graceful fallback
   already shipped; needs the actual binaries, not verifiable in sandbox).
2. **Torrent engine** — libtorrent4j (JNI) or a pure-JVM client: piece-level
   progress, file selection, sequential streaming, tracker management. The
   interface already exists (TorrentEngine) with graceful fallback.
3. **Download categories & destination picker** — Movies/Music/Documents/Other
   with MediaStore-relative paths and per-category defaults.
4. **Muxing** — merge separate video/audio formats with the bundled ffmpeg.

## Mid-term (medium effort, big UX wins)
6. **Scheduler** — charging-only / mobile-data constraints per task
   (NetworkConstraint enum already supports them; night hours shipped).
7. **Retry policy engine v2** — distinguish retryable (timeout/5xx) from
   permanent (404/410) failures instead of retrying everything.
8. **Widget v2** — task list rows, per-task pause buttons on the widget.

## Shipped from mid-term
- Night schedule — pause/resume the queue between configured hours
- Segments live view — SegmentBar per task driven by SegmentProgress events
- Retry policy — auto-retry with exponential backoff, 3-attempt budget
- Clipboard watcher — on-resume detection with an "Add" snackbar bubble
- Widget + quick tile — queue glance widget, QS tile to pause/resume all
- Export/import — JSON backup of the queue from Settings > Data
- Per-task completion notifications (opt-in setting, opens the app)

## Big swings (high effort, differentiators)
13. **Local HTTP sharing** — serve finished downloads on LAN with a QR code.
14. **RSS/podcast feeds** — auto-queue new episodes.
15. **Bridge protocol** — optional desktop companion for remote queueing.
16. **Scriptable hooks** — on-complete broadcast intents (e.g. automation apps).
17. **Multi-part video merging** — HLS/DASH segment downloads with ffmpeg concat.

## UX polish backlog
- Drag-to-reorder queue with pinned priority (needs a priority column in DB)
- Per-task ETA with confidence band (speed stddev; plain ETA shipped)
