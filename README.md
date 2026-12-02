<div align="center">

<img src="docs/assets/logo.png" width="120" alt="Cloudflare Tunnel for Android logo"/>

# Cloudflare Tunnel for Android

**Run Cloudflare Zero Trust tunnels (`cloudflared`) natively on Android. Paste your token and tap connect: no root, no Termux, no terminal.**

[![Latest release](https://img.shields.io/github/v/release/haririan/cloudflare-tunnel-android?style=for-the-badge&color=F6821F&label=release)](https://github.com/haririan/cloudflare-tunnel-android/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/haririan/cloudflare-tunnel-android/total?style=for-the-badge&color=2BD9A4)](https://github.com/haririan/cloudflare-tunnel-android/releases)
[![Android 5.0+](https://img.shields.io/badge/Android-5.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](#requirements)
[![License: MIT](https://img.shields.io/badge/License-MIT-5AA9FF?style=for-the-badge)](LICENSE)
[![Stars](https://img.shields.io/github/stars/haririan/cloudflare-tunnel-android?style=for-the-badge&color=FBAD41)](https://github.com/haririan/cloudflare-tunnel-android/stargazers)

<br/>

<a href="https://github.com/haririan/cloudflare-tunnel-android/releases/latest/download/CloudflareTunnel.apk">
  <img src="https://img.shields.io/badge/⬇%20Download%20APK-CloudflareTunnel.apk-F6821F?style=for-the-badge&logo=android&logoColor=white" height="56" alt="Download APK"/>
</a>

<br/><br/>

<img src="docs/assets/qr-download.png" width="140" alt="QR code: download the APK"/><br/>
<sub>Scan with your phone to download · one universal APK for every device</sub>

<br/><br/>

<img src="docs/screenshots/1-home.png" width="230" alt="Home: tunnel status"/>
<img src="docs/screenshots/2-add-token.png" width="230" alt="Add a tunnel token"/>
<img src="docs/screenshots/3-logs.png" width="230" alt="Live logs"/>

</div>

---

## Contents

- [Why this app](#why-this-app)
- [Features](#features)
- [Quick start (3 steps)](#quick-start-3-steps)
- [Screenshots](#screenshots)
- [Cloudflare API token (optional)](#cloudflare-api-token-optional)
- [Keep tunnels running 24/7](#keep-tunnels-running-247)
- [FAQ](#faq)
- [Troubleshooting](#troubleshooting)
- [How it works](#how-it-works)
- [Build from source](#build-from-source)
- [Security & privacy](#security--privacy)
- [Roadmap](#roadmap)
- [Contributing](#contributing)
- [License](#license)

## Why this app

Running `cloudflared tunnel run --token …` on a phone used to mean Termux, a terminal and a lot of fiddling to keep it alive. **Cloudflare Tunnel for Android** packages the official `cloudflared` engine in a real Android app with a foreground service, auto-start on boot, a home-screen widget and live logs. Turn an old phone into an always-on gateway for your home server, NAS, Home Assistant, SSH or a whole private network.

## Features

| | Feature | Details |
|---|---|---|
| 🔑 | **Paste any token format** | Copy the install command from the dashboard (Windows, Linux, macOS, Docker) or just the token. It is extracted and validated instantly. |
| 🧩 | **Multiple tunnels at once** | Run several tunnel profiles side by side, each with its own protocol, log level and options. |
| 🚀 | **Auto-start on boot** | Starts right after a reboot, even before the first unlock (direct-boot aware). |
| 🛡️ | **Built for stability** | Foreground service, wake lock, Wi-Fi lock, network-change handling, watchdog with exponential back-off, health checks via `/ready`. |
| 📊 | **Live logs & reports** | Colour-coded `cloudflared` output, filters by level and tunnel, search, share/export, error/warning/reconnect counters. |
| 🏠 | **Home-screen widget** | Live status, edge locations and a one-tap connect / disconnect button. |
| ☁️ | **Cloudflare API section** | Create, rename and delete tunnels, public hostnames with auto DNS, private routes, virtual networks, connectors, Access protection. |
| ⚙️ | **QUIC / HTTP2 / auto** | Switch protocols for networks that block UDP, IPv4/IPv6 edge selection, post-quantum, custom DNS. |
| 🔄 | **In-app engine updates** | Fetches the newest official `cloudflared` release from GitHub, patches and activates it, with one-tap rollback. |
| 🎨 | **Beautiful UI** | Material 3, smooth motion, dark theme by default plus light and system themes. |
| 🔒 | **Private by design** | Tokens are encrypted with the Android Keystore and never leave the device. No analytics, no ads. |

## Quick start (3 steps)

1. **Install.** Download [`CloudflareTunnel.apk`](https://github.com/haririan/cloudflare-tunnel-android/releases/latest/download/CloudflareTunnel.apk) on your phone and open it. Allow *Install unknown apps* if Android asks.
2. **Copy your token.** In [Cloudflare Zero Trust](https://one.dash.cloudflare.com/) go to **Networks → Tunnels**, create a tunnel (or open an existing one) and copy the install command shown for any OS.
3. **Paste and connect.** In the app tap **Add tunnel → Paste → Save & connect**. The status orb turns green when Cloudflare's edge accepts the connection. Then add *Public hostnames* in the dashboard, or right inside the app with an API token.

> [!TIP]
> Tap **Allow** on the battery-optimization banner. On Xiaomi, Huawei, OnePlus and Samsung also follow the [phone-specific tips](#keep-tunnels-running-247) so Android never kills your tunnel.

## Screenshots

| Home | Add token | Live logs | Cloudflare API |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/1-home.png" width="200"/> | <img src="docs/screenshots/2-add-token.png" width="200"/> | <img src="docs/screenshots/3-logs.png" width="200"/> | <img src="docs/screenshots/4-cloudflare-api.png" width="200"/> |
| **Public hostnames** | **Settings** | **Light theme** | **Widget** |
| <img src="docs/screenshots/5-public-hostnames.png" width="200"/> | <img src="docs/screenshots/6-settings.png" width="200"/> | <img src="docs/screenshots/7-home-light.png" width="200"/> | <img src="docs/screenshots/8-widget.png" width="200"/> |

## Cloudflare API token (optional)

Everything works with just a tunnel token. Add an API token in the **Cloudflare** tab to manage your account from the phone.

Create it at **[dash.cloudflare.com/profile/api-tokens](https://dash.cloudflare.com/profile/api-tokens) → Create Token → Custom token** with:

| Scope | Permission | Unlocks |
|---|---|---|
| Account | **Cloudflare Tunnel : Edit** | List, create, rename, delete tunnels · fetch run tokens · connectors & cleanup · private routes · virtual networks |
| Zone | **DNS : Edit** | Automatic proxied CNAME `host → <tunnel-id>.cfargotunnel.com` |
| Zone | **Zone : Read** | Matching a hostname to its zone |
| Account | Access: Apps and Policies : Edit *(optional)* | Protect a hostname with Cloudflare Access (email / domain allow-list) |

The **Check** button in the app tests each permission and tells you exactly what is missing. Full walkthrough: [docs/api-token.md](docs/api-token.md).

## Keep tunnels running 24/7

Android vendors aggressively stop background apps. The app already uses a foreground service, wake lock and an alarm watchdog. Give it these permissions once:

| Phone | What to do |
|---|---|
| **All (Android 6+)** | Settings → Apps → Cloudflare Tunnel → Battery → **Unrestricted** (or tap *Allow* in the app). |
| **Samsung (One UI)** | Battery → Background usage limits → remove from *Sleeping / Deep sleeping apps*, add to **Never sleeping apps**. |
| **Xiaomi / Redmi / POCO (MIUI, HyperOS)** | App info → **Autostart: on**, Battery saver → **No restrictions**. Lock the app in Recents (pull down on its card). |
| **Huawei / Honor (EMUI)** | Battery → App launch → Cloudflare Tunnel → **Manage manually**, enable all three switches. |
| **OnePlus / OPPO / realme (ColorOS)** | Battery → **Allow background activity**, App auto-launch → **on**, lock in Recents. |
| **Vivo (Funtouch/OriginOS)** | Battery → High background power consumption → **allow**. |

More detail per vendor: [dontkillmyapp.com](https://dontkillmyapp.com) and [docs/guide.md](docs/guide.md#battery-and-background).

## FAQ

<details><summary><b>Do I need root or Termux?</b></summary>

No. The app ships the official `cloudflared` binary and runs it as a normal app process.
</details>

<details><summary><b>Is this an official Cloudflare app?</b></summary>

No. It is an independent open-source project that bundles the official, unmodified-in-behaviour `cloudflared` engine (Apache-2.0) from [github.com/cloudflare/cloudflared](https://github.com/cloudflare/cloudflared).
</details>

<details><summary><b>Can I expose services running on my LAN, not just on the phone?</b></summary>

Yes. Point a public hostname to `http://192.168.1.20:8080`, or add a private route like `192.168.1.0/24` and reach it from anywhere with the WARP client.
</details>

<details><summary><b>How much battery does it use?</b></summary>

An idle tunnel keeps four light connections open. On Wi-Fi it is typically a few percent per day. Traffic you send through it costs more.
</details>

<details><summary><b>Why is targetSdk 28?</b></summary>

So the app can run an updated `cloudflared` engine downloaded at runtime (Android blocks executing downloaded binaries for apps targeting 29+). The app is distributed via GitHub, not Google Play.
</details>

<details><summary><b>Which CPUs are supported?</b></summary>

`arm64-v8a`, `armeabi-v7a` and `x86_64`, all in one universal APK. Android 5.0 (API 21) or newer.
</details>

## Troubleshooting

| Symptom | Fix |
|---|---|
| *Token is not valid base64* | Copy the whole command again; make sure it was not cut off. |
| Stuck on **Connecting** | Switch the protocol to **HTTP/2** (UDP 7844 may be blocked), or set DNS to `1.1.1.1` in Settings. |
| *Token rejected by Cloudflare* | The tunnel was deleted or its token was rotated. Copy a fresh token from the dashboard. |
| Tunnel stops when the screen is off | Follow [Keep tunnels running 24/7](#keep-tunnels-running-247). |
| 502 / Bad gateway on your hostname | The tunnel is up but the service URL is wrong or the service is down. Check the hostname's service in the dashboard. |
| Anything else | Open **Logs → Share**, and attach the log to a [bug report](https://github.com/haririan/cloudflare-tunnel-android/issues/new?template=bug_report.yml). |

## How it works

```mermaid
flowchart LR
  UI[Compose UI<br/>Tunnels · Logs · API · Settings] --> S[TunnelService<br/>foreground service]
  W[Home-screen widget] --> S
  B[BootReceiver<br/>LOCKED_BOOT / BOOT] --> S
  S -->|one per profile| R1[TunnelRunner]
  S -->|one per profile| R2[TunnelRunner]
  R1 --> C1[(cloudflared process)]
  R2 --> C2[(cloudflared process)]
  C1 -- QUIC / HTTP2 --> E{{Cloudflare edge}}
  C2 -- QUIC / HTTP2 --> E
  R1 -. /ready health check .-> C1
  UI --> API[CfApi<br/>api.cloudflare.com] 
  E --> O[Your services<br/>localhost · LAN]
```

- **Engine:** `cloudflared` is cross-compiled with Go for each ABI and shipped as `lib/<abi>/libcloudflared.so`, so Android installs it as an executable.
- **DNS fix:** Android has no `/etc/resolv.conf`. The path is patched in the binary to `//proc/self/fd/0` (same length) and the app pipes the resolver list into the process's stdin.
- **Supervision:** each tunnel runs in a `TunnelRunner` that parses logs, polls the local metrics `/ready` endpoint and restarts with back-off (2 s → 60 s) if the engine exits or has no edge connection for 3 minutes.
- **Storage:** profiles and settings live in device-protected storage so tunnels start before the first unlock.

## Build from source

Requirements: JDK 17, Android SDK 35, and Go 1.24+ only if you rebuild the engine.

```bash
git clone https://github.com/haririan/cloudflare-tunnel-android.git
cd cloudflare-tunnel-android
./scripts/build-cloudflared.sh 2026.11.2   # optional: rebuild the engine into app/src/main/jniLibs
./gradlew assembleRelease                  # APK in app/build/outputs/apk/release/
./gradlew testDebugUnitTest                # unit tests + screenshots into docs/screenshots
```

Release signing reads `keystore.properties` (not committed). Without it the release build is signed with the debug key.

## Security & privacy

- Tunnel tokens and the API token are **encrypted with AES-256-GCM using a key in the Android Keystore**; they never leave the device except to Cloudflare.
- The token is passed to `cloudflared` through the environment, never on the command line.
- No analytics, no ads, no third-party SDKs. Network access goes only to Cloudflare and, when you check for engine updates, to GitHub.
- Found a vulnerability? Please open a private [security advisory](https://github.com/haririan/cloudflare-tunnel-android/security/advisories/new).

## Roadmap

- [ ] Quick Settings tile
- [ ] Per-tunnel traffic graphs from the metrics endpoint
- [ ] Locally-managed config (`config.yml`) tunnels
- [ ] Android TV layout
- [ ] Translations

Ideas welcome in [issues](https://github.com/haririan/cloudflare-tunnel-android/issues/new?template=feature_request.yml).

## Contributing

Pull requests are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) first. If the app helps you, a ⭐ helps others find it.

## License

- App source code: [MIT](LICENSE) © 2026 haririan
- Bundled engine: [`cloudflared`](https://github.com/cloudflare/cloudflared) © Cloudflare, Inc., [Apache-2.0](https://github.com/cloudflare/cloudflared/blob/master/LICENSE). See [NOTICE](NOTICE).

*Cloudflare and the Cloudflare logo are trademarks of Cloudflare, Inc. This project is not affiliated with or endorsed by Cloudflare.*

<sub>Keywords: cloudflare tunnel android, cloudflared android apk, run cloudflared on android without termux, zero trust tunnel android, argo tunnel android, expose localhost from android phone.</sub>
