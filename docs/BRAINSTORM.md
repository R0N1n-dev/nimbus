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

## Shipped from mid-term
- Release engineering — versioned 1.1.0 build, keystore.properties signing
  (gitignored) with debug-signing fallback, R8 keep rules for libtorrent4j/JNA,
  and per-ABI APK splits with a universal APK (`-PbundleYtDlp=true` still
  bundles yt-dlp into every ABI APK)
- DASH manifest support — real MPD parser (XXE-hardened DOM) covering
  SegmentList and SegmentTemplate (`$Number$`/padded/`$Time$` + SegmentTimeline),
  BaseURL resolution, ISO-8601 durations; best video + audio representations
  downloaded in parallel and muxed via ffmpeg, video-only fallback without it
- Subtitle muxing — yt-dlp `subtitles`/`auto_captions` parsed into per-language
  tracks (vtt/srt/ass/ssa), pickable in the detail sheet, downloaded and muxed
  with `-c:s mov_text` during video+audio merging; persisted via DB v2
  (non-destructive ALTER migration)
- Download constraints — per-task Wi-Fi-only / charging-only gating in the
  coordinator (ConstraintChecker) so queued tasks wait for the right moment
- Retry classification — engine-reported retryability plus permanent-failure
  markers (404/410/auth, no-format) stop auto-retry from wasting attempts
- Widget v2 — three live task rows with per-task progress bars on the widget
- LAN sharing — local HTTP server (random-token URLs, loopback-tested) with a
  QR code in Library > Share on Wi-Fi, serving finished downloads to any
  device on the network
- RSS feeds — RSS 2.0 + Atom parser, feed store, Home feeds card with
  auto-queue per feed, scan-now, and background auto-queue via the
  maintenance worker (opt-in setting)
- Completion broadcast — opt-in package broadcast with id/title/path extras
  for automation apps
- HLS stream downloads — m3u8 master + media playlists, fMP4 init segments
  and byte ranges, parallel segment fetch with ordered concat (loopback-tested)
- Muxing — ffmpeg installer (checksummed GitHub release, tar.xz extraction)
  merges separate video + audio streams after download; graceful fallback to
  the best combined format when ffmpeg is absent
- Per-task widget controls — pause/resume buttons on every widget row
- Bundled yt-dlp — optional `-PbundleYtDlp=true` build flag downloads the
  official per-ABI binaries into jniLibs (`libytdlp.so`); the installer
  prefers the packaged binary and falls back to the runtime download
- Night schedule — pause/resume the queue between configured hours
- Segments live view — SegmentBar per task driven by SegmentProgress events
- Retry policy — auto-retry with exponential backoff, 3-attempt budget
- Clipboard watcher — on-resume detection with an "Add" snackbar bubble
- Widget + quick tile — queue glance widget, QS tile to pause/resume all
- Export/import — JSON backup of the queue from Settings > Data
- Per-task completion notifications (opt-in setting, opens the app)
- Torrent engine — libtorrent4j-based fetch/download with graceful fallback
- yt-dlp self-install — downloads the official binary per ABI, checksum-
  verified, with release metadata surfaced in Settings

## Shipped from Tier 1 + Tier 2
- Queue priorities + drag reorder (DB v3), coordinator pops highest priority first
- Duplicate detection — URL normalization check on add with an "Open" jump
- Saved format presets — max video height + subtitle language, manual pick wins
- Playlist & channel picker — flat resolve, checkbox batch-queue
- WebDAV download targets — MKCOL parent walk + PUT upload, keystore-stored
  password, timestamped remote names in per-category folders under Nimbus/
- Storage dashboard — per-type bytes, biggest files, two-tap clean completed
- Multi-select queue actions — long-press selection with pause/resume/remove
- Per-feed rules — title regex, max episodes per scan, newer-than cutoff
- Tags with pastel colors — tag editor in the detail sheet, tag filter chips
  in Queue (DB v4, non-destructive migration)
- Engine updaters — yt-dlp update check against GitHub releases with one-tap
  install + version marker; ffmpeg is a rolling build (reinstall only)
- SOCKS5/HTTP proxy setting — applied to HTTP/HLS/DASH/yt-dlp traffic, active
  after restart (torrent engine not routed through it)
- Launcher shortcuts — long-press app icon: Add link, Queue, Library

## Shipped from Tier 3
- Folder rules — optional pattern ({type}/{site}/{date}, max 3 levels,
  traversal-sanitized) auto-filing finished downloads into Download/ subfolders
- Battery-aware throttling — drops to 1 connection under 15% battery when not
  charging (opt-in toggle)
- Torrent preview — plays the biggest file of an active torrent while it
  downloads (works best with sequential mode); opens the partial file through
  FileProvider in any installed player
- Integrity sweep — re-hash every finished download that has a checksum and
  report mismatches from Library
- Accent editor — pick which pastel trio plays the primary accent across the
  whole app (persisted, light/dark aware)

## Big swings (high effort, differentiators)
13. **Bridge protocol** — optional desktop companion for remote queueing.
14. **Multi-part video merging** — HLS/DASH segment downloads with ffmpeg concat.

## Feature candidates (tiered brainstorm)

### Tier 1 — build next (high impact, fits local-first) — shipped
1. **Playlist & channel picker** — yt-dlp `--flat-playlist` resolve, pick
   entries with checkboxes, batch-queue the selection. Biggest gap for the
   video-first audience.
2. **Download targets (WebDAV / SMB / SFTP)** — push finished files to a
   user-supplied server; no accounts, pure settings. Turns Nimbus into a
   grab-and-deliver tool.
3. **Queue priorities + drag reorder** — priority column in DB, reorder
   handle on Queue cards, coordinator pops highest priority first.
4. **Saved format presets** — "always 1080p mp4 + English subs, skip mux if
   combined exists"; applied on add, overridable per task.
5. **Duplicate detection** — URL + content-hash check on add with an
   "already in Library" prompt and a jump link.

### Tier 2 — strong additions (medium impact, low–medium effort) — shipped
6. **Storage dashboard** — space used per type/site, biggest files, quick
   "clean completed" actions. Plain stats, no charts.
7. **Multi-select queue actions** — select many → pause/resume/remove/export.
8. **Per-feed rules** — title regex filter, max episodes, only-newer-than.
9. **Tags with pastel colors** — tag tasks, filter by tag in Queue/Library,
   FTS already indexes the rest.
10. **Engine updaters** — check yt-dlp/ffmpeg versions against upstream and
    offer one-tap update with changelog note.
11. **SOCKS5/HTTP proxy setting** — routes HTTP/HLS/DASH engines through a
    user proxy; privacy win, one settings field per engine.
12. **Launcher shortcuts** — long-press app icon: Add link, Queue, Library.

### Tier 3 — polish and power users (lower impact, niche) — shipped
13. **Folder rules** — auto-file completions into subfolders by type, site,
    or date pattern.
14. **Battery-aware throttling** — drop connection counts under 15% battery
    or while charging slowly.
15. **Torrent preview** — play sequential torrent pieces while downloading.
16. **Integrity sweep** — re-verify checksums of the whole library on demand.
17. **Accent editor** — pick pastel accent pairs; fun but shallow.

### Explicitly not planned
- Charts/dashboards for their own sake (pie charts, speed graphs)
- Accounts, telemetry, cloud relay services
- Notification listening (share-target already covers link capture)

## UX polish backlog
- Per-task ETA with confidence band (speed stddev; plain ETA shipped)
