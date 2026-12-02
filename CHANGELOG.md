# Changelog

All notable changes to this project are documented here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses [Semantic Versioning](https://semver.org/).

## [1.0.0] - 2026-12-02

### Added
- Run Cloudflare Tunnels with the official `cloudflared` 2026.11.2 engine (arm64-v8a, armeabi-v7a, x86_64), no root or Termux.
- Token parser for every dashboard command (Windows `cloudflared.exe service install`, Linux/macOS `sudo cloudflared service install`, `tunnel run --token`, Docker, `TUNNEL_TOKEN=`) with instant validation.
- Multiple tunnel profiles running at the same time; per-profile protocol (auto / QUIC / HTTP2), edge IP version, log level, post-quantum and extra arguments.
- Auto-start on boot, direct-boot aware (starts before the first unlock).
- Stability: foreground service, partial wake lock, Wi-Fi lock, network-change reconnects, alarm watchdog, `/ready` health checks, exponential back-off restarts.
- Live logs with level and tunnel filters, search, share/export, and error / warning / reconnect counters.
- Home-screen widget with status, edge locations and a connect / disconnect button.
- Optional Cloudflare API section: tunnels (create, rename, delete, run on phone), public hostnames with automatic DNS CNAME, origin options, private network routes, virtual networks, connectors with stale-connection cleanup, Cloudflare Access protection, token permission check.
- In-app `cloudflared` engine updates from the official GitHub releases, with rollback to the bundled engine.
- DNS options for the engine: system, 1.1.1.1, Google, Quad9 or custom.
- Material 3 UI with motion, dark (default), light and system themes.
- Secrets encrypted with the Android Keystore.

[1.0.0]: https://github.com/haririan/cloudflare-tunnel-android/releases/tag/v1.0.0
