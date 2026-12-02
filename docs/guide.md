# User guide · Cloudflare Tunnel for Android

[← Back to README](../README.md)

- [Install](#install)
- [Add a tunnel](#add-a-tunnel)
- [Tunnel options](#tunnel-options)
- [Expose a service (public hostname)](#expose-a-service-public-hostname)
- [Private network (WARP) routes](#private-network-warp-routes)
- [Logs and reports](#logs-and-reports)
- [Widget](#widget)
- [Battery and background](#battery-and-background)
- [Engine updates](#engine-updates)
- [DNS settings](#dns-settings)
- [Backup and moving to a new phone](#backup-and-moving-to-a-new-phone)

## Install

1. Open the [latest release](https://github.com/haririan/cloudflare-tunnel-android/releases/latest) on your phone and download **CloudflareTunnel.apk** (or scan the QR code in the README).
2. Open the downloaded file. If Android asks, allow your browser or file manager to *Install unknown apps*.
3. Updating later: install the new APK over the old one. Your tunnels and settings are kept.

Requirements: Android 5.0 (API 21) or newer, ARM 32/64-bit or x86_64.

## Add a tunnel

1. In [Cloudflare Zero Trust](https://one.dash.cloudflare.com/) open **Networks → Tunnels → Create a tunnel → Cloudflared**, give it a name.
2. On the *Install and run connector* step pick any OS and copy the command. All of these work:
   ```
   cloudflared.exe service install eyJhIjoi…
   sudo cloudflared service install eyJhIjoi…
   cloudflared tunnel run --token eyJhIjoi…
   docker run cloudflare/cloudflared:latest tunnel --no-autoupdate run --token eyJhIjoi…
   eyJhIjoi…
   ```
3. In the app: **Add tunnel → Paste**. A green *Valid token* line shows the tunnel ID. Give it a name and tap **Save & connect**.
4. You can also share text to the app from any other app (Share → Cloudflare Tunnel); it opens the add screen with the token filled in.

The dashboard shows the connector as *Healthy* within a few seconds.

## Tunnel options

| Option | Default | When to change |
|---|---|---|
| Start on boot | on | Turn off for tunnels you only start by hand. |
| Transport protocol | Auto | **HTTP/2** if your network blocks UDP port 7844 (some mobile carriers, hotel Wi-Fi). **QUIC** for the lowest latency. |
| Edge IP version | Auto | IPv6-only or IPv4-only networks. |
| Log level | Info | Debug while troubleshooting, Warn to keep logs quiet. |
| Post-quantum | off | Post-quantum key agreement to the edge (QUIC only). |
| Extra arguments | empty | Any other `cloudflared tunnel` flag, e.g. `--region us`. |

Changing an option of a running tunnel restarts it.

## Expose a service (public hostname)

A public hostname maps `app.example.com` to a service that this phone can reach:

| Service | Example |
|---|---|
| Web app on the phone | `http://localhost:8080` |
| Device on your LAN | `http://192.168.1.20:8123` |
| HTTPS with self-signed cert | `https://192.168.1.1` + *No TLS verify* |
| SSH | `ssh://192.168.1.10:22` |
| RDP | `rdp://192.168.1.30:3389` |

Add it in the dashboard (**Tunnel → Public Hostname → Add**) or in the app (**Cloudflare tab → tunnel → Hostnames → Add public hostname**, needs an [API token](api-token.md)). The app also creates the DNS record for you.

## Private network (WARP) routes

To reach a whole subnet behind the phone from devices running the Cloudflare WARP client:

1. **Cloudflare tab → tunnel → Routes → Add route**, enter a CIDR such as `192.168.1.0/24`.
2. In Zero Trust, enroll your devices in WARP and include that range in Split Tunnels.
3. Use virtual networks if two sites share the same IP range.

## Logs and reports

- The **Logs** tab streams every `cloudflared` line, colour-coded by level, plus app events (boot, network changes, restarts).
- Filter by level and by tunnel, search with the magnifier, scroll freely and jump back to the newest line.
- Counters at the top show errors, warnings and reconnects since the logs were cleared.
- **Share** exports the full log file (up to about 4 MB, rotated) to any app.

## Widget

Long-press the home screen → Widgets → **Cloudflare Tunnel**. It shows the tunnel name, status, number of edge connections and data-centre codes. The round button connects or disconnects all *start on boot* tunnels; tap anywhere else to open the app.

## Battery and background

The app runs a foreground service with a persistent notification, holds a partial wake lock and a Wi-Fi lock, reconnects when the network changes and schedules an alarm watchdog that restarts the service if Android kills it. Phone makers add their own killers on top, so:

1. Tap **Allow** on the in-app battery banner (or Settings → Stability → Battery optimization).
2. Then follow your brand:
   - **Samsung:** Settings → Battery → Background usage limits → *Never sleeping apps* → add Cloudflare Tunnel. Turn off *Put unused apps to sleep*.
   - **Xiaomi / Redmi / POCO:** App info → *Autostart* on → Battery saver → *No restrictions*. In Recents, pull down on the app card to lock it.
   - **Huawei / Honor:** Settings → Battery → App launch → Cloudflare Tunnel → *Manage manually* → all switches on.
   - **OnePlus / OPPO / realme:** App info → Battery → *Allow background activity*; enable *Auto launch*; lock in Recents.
   - **Vivo / iQOO:** Settings → Battery → *Background power consumption management* → allow.
3. Keep the notification channel *Tunnel status* enabled; hiding it is fine, blocking it can stop the service on some phones.

See [dontkillmyapp.com](https://dontkillmyapp.com) for the latest per-vendor steps.

## Engine updates

**Settings → Engine → Check for updates** asks GitHub for the newest official `cloudflared` release for your CPU, downloads it, applies the DNS patch, checks that it runs (`--version`) and switches to it. Restart your tunnels to use the new engine. **Use bundled** returns to the engine that came with the app.

## DNS settings

`cloudflared` needs DNS to find Cloudflare's edge. By default the app uses the phone's current DNS servers with 1.1.1.1 and 8.8.8.8 as fallback. Choose 1.1.1.1, Google, Quad9 or your own servers in **Settings → DNS for cloudflared** if lookups fail on your network.

## Backup and moving to a new phone

Tokens are encrypted with a key bound to this device, so they cannot be restored on another phone. On the new phone simply paste the token again (or use **Run on this phone** in the Cloudflare tab). Two phones can run the same tunnel at the same time as redundant connectors.
