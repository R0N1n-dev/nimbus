# Security & Hardening Notes

## What ships now
- **Secrets**: `KeystoreCredentialStore` encrypts secrets with an
  AndroidKeyStore AES key; files under `filesDir/secrets/`. Excluded from all
  backup paths (`fullBackupContent` + `dataExtractionRules`).
- **No telemetry, no accounts**: the app makes network requests only for the
  URLs you queue. No analytics SDKs.
- **Backup hygiene**: staged parts and secrets excluded from cloud backup and
  device transfer.
- **Foreground service**: `dataSync` type, ongoing silent notification so the
  OS and user can always see active transfers.
- **File sharing**: only via `FileProvider` with explicit URI grants; provider
  is `exported=false` and grants read-only on open.
- **WebView**: JavaScript enabled (needed for real sites) but no file access
  APIs; download listener only forwards URLs into the local queue.
- **Permissions**: minimal set — INTERNET, NETWORK_STATE, foreground service +
  data-sync, notifications, wake lock. No storage permission needed on API 29+
  (MediaStore). Battery-optimization exemption intentionally *not* requested.
- **Trust boundary**: downloads are untrusted content; they are never executed
  or parsed beyond checksum hashing, and are published through MediaStore so
  other apps read them as user files.

## Hardening backlog
- Disable cleartext HTTP by default with a per-download opt-in
  (`android:networkSecurityConfig` + manual toggle in the add flow).
- Pin proxies: support authenticated SOCKS with DNS-through-proxy
  (`ProxySelector`) to avoid local DNS leaks.
- Certificate pinning option per-host stored in the credential store.
- Sanitize `Content-Disposition` filenames (path traversal, control chars) in
  the engine's filename resolution.
- Batched DB statements inside transactions for multi-row updates.
- Instrumentation tests: intent-fuzzing the share target with malformed links.
- R8 keep rules audit + dependency metadata (SBOM) generation for release.
