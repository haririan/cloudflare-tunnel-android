# Cloudflare API token · setup

[← Back to README](../README.md)

The tunnel token is enough to run a tunnel. An **API token** additionally lets the app manage your Cloudflare account: tunnels, public hostnames, DNS, private routes, virtual networks, connectors and Access.

## 1. Create the token

1. Open **[dash.cloudflare.com/profile/api-tokens](https://dash.cloudflare.com/profile/api-tokens)** → **Create Token** → **Create Custom Token**.
2. Name it, for example `Cloudflare Tunnel for Android`.
3. Add these permissions:

| # | Scope | Resource | Access | Needed for |
|---|---|---|---|---|
| 1 | Account | Cloudflare Tunnel | **Edit** | Tunnels, run tokens, ingress, connectors, private routes, virtual networks |
| 2 | Zone | DNS | **Edit** | Automatic CNAME for public hostnames |
| 3 | Zone | Zone | **Read** | Finding the zone a hostname belongs to |
| 4 | Account | Access: Apps and Policies | Edit | *Optional:* protect hostnames with Cloudflare Access |
| 5 | Account | Account Settings | Read | *Optional:* shows the account name |

4. **Account Resources:** include your account. **Zone Resources:** *All zones from an account* (or only the zones you use).
5. Optional: restrict *Client IP Address Filtering* and set a TTL.
6. **Continue to summary → Create Token** and copy it (it is shown once).

## 2. Connect it in the app

**Cloudflare tab → API token → paste → Connect.** Then tap **Check** next to *Token permissions*: every feature shows ✓ or ✕ with the missing permission named.

## 3. What you can do

| Screen | Actions | API used |
|---|---|---|
| Tunnels list | List with health and connection count, create (and add to phone automatically), select account | `GET/POST /accounts/{id}/cfd_tunnel` |
| Tunnel menu | Run on this phone (fetches the run token), rename, delete | `GET …/cfd_tunnel/{id}/token`, `PATCH`, `DELETE` |
| Hostnames | Add, edit, delete public hostnames; path; service; *No TLS verify*; HTTP Host header; auto DNS | `GET/PUT …/cfd_tunnel/{id}/configurations`, `/zones/{zone}/dns_records` |
| Routes | Add / delete private CIDR routes, choose a virtual network | `/accounts/{id}/teamnet/routes`, `/teamnet/virtual_networks` |
| Connectors | See every connector, version, architecture and data centres; clean up stale connections | `GET/DELETE …/cfd_tunnel/{id}/connections` |
| Access | Protect a hostname with an email / `@domain` allow-list, or remove protection | `/accounts/{id}/access/apps`, `/policies` |

Notes:
- Hostnames only work for tunnels with **remote (dashboard) configuration**. Locally-configured tunnels show *local config* and are read-only here.
- Deleting a hostname removes the CNAME only if it points at this tunnel.
- Deleting a tunnel does not delete DNS records of other tunnels.

## Security

- The token is stored encrypted (AES-256-GCM, key in the Android Keystore) and is only sent to `api.cloudflare.com`.
- **Remove token** (logout icon) erases it from the device. Revoke it any time in the Cloudflare dashboard.
- Give the token only the permissions you need; the app works with any subset.
