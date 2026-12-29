# QwenPaw Node Bridge

QwenPaw Node Bridge (Bridge for short) is the companion server plugin for QwenPaw Node. The plugin runs inside the QwenPaw server process and fills gaps in the core API through endpoints under `/api/plugins/qwenpaw-node-bridge`, including full-text search, event streams, device pairing, SSH relay, data storage and update checks.

Bridge and QwenPaw Node are separate repositories with independently assigned version numbers that do not correspond one-to-one. The client decides whether a feature is available from the `capabilities` in the plugin's self-description, not from the plugin version number. For the interface contract and measured details, see the [protocol document](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/protocol.md): sections 24, 31.6, [37 (device pairing)](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/protocol.md#37设备配对与访问令牌登录插件-v043配对码扩展-bridge-100bridge-110-起移除隧道), 39, 42 and 43.

- Repository: [GitHub](https://github.com/csdeTR/QwenPaw-Node-Bridge) / [Gitee](https://gitee.com/csdetr/QwenPaw-Node-Bridge)
- Version history: [Changelog](https://github.com/csdeTR/QwenPaw-Node-Bridge/blob/master/CHANGELOG.md)
- Pairing-code alternative: [QwenPaw Node Pair](pair.md)

## Installation and verification

Install from the "Plugins" page of the QwenPaw web console by pasting one of the addresses below; either GitHub or Gitee works. Both addresses always point to the latest release.

GitHub:

```
https://github.com/csdeTR/QwenPaw-Node-Bridge/releases/latest/download/qwenpaw-node-bridge.zip
```

Gitee:

```
https://gitee.com/csdetr/QwenPaw-Node-Bridge/releases/download/latest/qwenpaw-node-bridge.zip
```

You can also install from the server command line:

```bash
~/.qwenpaw/venv/bin/qwenpaw plugin install \
  https://gitee.com/csdetr/QwenPaw-Node-Bridge/releases/download/latest/qwenpaw-node-bridge.zip
```

In `2.3.0.post1`, only `plugin validate` requires an extracted directory; `plugin install` accepts a directory, a zip and a URL directly. If `plugin validate` reports an error such as `plugin.json not found`, extract the package first and then validate the directory.

After installation the plugin reloads, which usually takes a few seconds. If an endpoint keeps returning 404, restart the server and try again. Confirm with the self-description endpoint:

```bash
curl -s http://127.0.0.1:8088/api/plugins/qwenpaw-node-bridge/info
```

```json
{"plugin_version":"1.1.0","protocol_version":1,
 "server_version":"2.3.1",
 "capabilities":["info","search","sse","portability","ssh","pairing","update","pairing_v2","agent_data","plugin_data","plugin_config","relay"]}
```

A 404 means the plugin is not installed, or is installed but has not finished loading; a 401 means web sign-in is enabled on the server and the request did not carry a valid token (missing, invalid or expired), not that the plugin is absent. A request immediately after installation may still return 404; wait a moment and try again.

## Capabilities

| Capability | What it provides | Client entry |
| --- | --- | --- |
| `info` | Plugin self-description returning plugin version, contract version, server version and capability list | Shows the plugin version during connection verification; shows an install prompt when absent |
| `search` | Full-text chat search; Chinese is matched with `LIKE`, English uses FTS5 | Chat page "More actions → Full-text search" |
| `sse` | Event stream for the inbox unread count and pending approval count | Home "Pending" and local notifications |
| `portability` | Forwards import tasks, bypassing the core endpoint's loopback-only restriction | Console "Agent configuration → Import from another client" |
| `ssh` | SSH relay; the phone reaches SSH targets the server can reach, through the plugin | Terminal source "Bridge relay" |
| `pairing` | Basic device pairing: issues access tokens and generates QR codes | QR sign-in, add instance |
| `pairing_v2` | Full pairing code: instance name, multiple addresses, aliases, reverse proxy credentials and token-only mode | QR sign-in, add instance |
| `update` | Checks for new plugin versions | Bridge settings page "About" and the client update prompt |
| `agent_data` | Stores and delivers per-agent local data packages | Agent profile "Local data management" |
| `plugin_data` | Stores and delivers per-plugin data, with ETag conditional updates and quotas | Bridge settings page "Data storage", filtered by plugin |
| `plugin_config` | Reads a plugin's configuration from the server's `config.json` | Prefills the "Plugin configuration editor" |
| `relay` | General TCP relay, plus `/openapi.json` | On-device plugin `relaySession`; client plugins such as VNC |

The client only enables features by capability name. With an older Bridge installed, entries for missing capabilities are grayed out or hidden, and the remaining features are unaffected.

## Settings page

After installation, open "Settings → Extension settings → QwenPaw Node Bridge" in the QwenPaw web console. The page is divided into feature blocks; each block saves independently and changes do not affect the others.

| Block | Purpose |
| --- | --- |
| Device pairing | Issues access tokens for phone sign-in and generates scannable QR codes |
| Data storage | View agent data and plugin data saved by Bridge, filtered by type and plugin |
| SSH relay | Configure the SSH targets and credentials used by "Bridge relay" on the phone |
| TCP relay | Configure ordinary TCP services such as VNC for client plugins to forward over WebSocket |
| Trusted connections | Works with the app side to decide which addresses may obtain sensitive content such as SSH credentials and pairing tokens |
| Plugin logs | Recent records of settings changes, SSH connections and repair actions; content is already redacted on the server |
| Language | Language used by the Bridge settings page and backend messages (Simplified Chinese, English); does not change the QwenPaw console language |
| About | View plugin and server versions and configure daily update checks |

## Device pairing

The core server has no endpoint for issuing device tokens, and `qwenpaw auth` only offers `reset-password`. Bridge issues dedicated access tokens on the settings page and combines the address, token and optional credentials into a pairing code drawn as a QR code, which QwenPaw Node scans to sign in.

**Prerequisites.** Web login authentication must be enabled on the server with at least one registered user. When authentication is disabled, the issue request returns 409 and the token list is an empty array; in that case the client does not need sign-in anyway, so no pairing code is needed.

**Two modes.** The page offers "Scan to pair" and "Token only":

- **Scan to pair**: enter the instance name, server address and aliases, and optionally the reverse proxy Basic username and password. Only direct addresses are supported, up to 8. The resulting full pairing code requires Bridge 1.0.0 or later.
- **Token only**: the QR code contains only the access token; you enter the address and name in the app. Useful for refreshing only the access token, or for completing the address manually in a form.

Validity options are 7 days, 30 days, 90 days and long-term. Long-term tokens are normally issued by the plugin with a fixed expiry date rather than the core default of one hundred years; if the core private signing interface is unavailable, it falls back to the core's one-hundred-year token.

**After issuing.** The token plaintext appears only once, in the issue response; neither the list nor the registry file keeps it. Issued tokens can be renamed, revoked and deleted; revoke before deleting. Normally revocation takes effect immediately; if a core upgrade makes the internal revoke interface unavailable, the record is still marked revoked and `immediate` in the response is `false`, but the token actually stays valid until its expiry, and the UI only shows "Revoked".

**A QR code is equivalent to a credential.** The reverse proxy password appears together with the QR code, so screenshotting or forwarding the code is equivalent to leaking the sign-in credential. Do not generate or save QR codes on public computers.

Bridge does not generate "no-auth pairing codes". When web sign-in is disabled on the server, you can use the "no-auth pairing code" in [QwenPaw Node Pair](pair.md), but the client does not support that version yet and will prompt you to upgrade the app after scanning.

## Data storage

The "Data storage" block on the settings page lists two kinds of data together:

- **Agent data**: per-agent local data packages containing the avatar, light and dark backgrounds, and appearance settings. The client uploads, downloads, imports and exports them under "Local data management" in the agent profile; a single package is limited to 64 MiB.
- **Plugin data**: data saved by on-device plugins through the `qwenpawApi` permission, isolated by plugin id and `agent` / `global` scope. The `agent` scope distinguishes agents by the `X-Agent-Id` request header; `global` is shared by all agents. Limits are 16 MiB per plugin, 64 MiB per scope in total and 200 plugins. Overwriting existing data must carry a matching `If-Match`, otherwise 412 is returned; creating new data needs no conditional header.

Data is stored under `~/.qwenpaw/plugin_data/qwenpaw-node-bridge/`, with directory permissions 0700 and file permissions 0600; writes use a temporary file plus atomic replacement. The settings page can refresh the list and confirm deletions; deleted data cannot be recovered.

## SSH relay and TCP relay

**SSH relay** is for cases where the phone can only reach the QwenPaw web port but the server can reach the target SSH host. Settings include host, port, username and authentication method: key authentication accepts either an existing private key path on the server or a pasted private key; password authentication takes the login password. Private keys and passwords are never returned by the settings read endpoint. The client uses "Bridge relay" as a terminal source; the plugin connects only to the target in the settings and does not accept a client-specified host. Up to 4 connections run at the same time.

**TCP relay** is for ordinary TCP services such as VNC. The settings page can add services with a service name, host address, port and display name, up to 16 entries. Client plugins first request a one-time ticket valid for 60 seconds, then connect to `/relay/{service}` over WebSocket; the plugin forwards binary frames to the configured `host:port`. Up to 8 connections run at the same time. When the plugin page is an HTTPS secure context, `ws://` against a plain HTTP server is blocked by mixed-content policy; only `wss://` can be used.

`GET /api/plugins/qwenpaw-node-bridge/openapi.json` returns this plugin's OpenAPI document, including HTTP endpoints and WebSocket extension notes for `/ssh` and `/relay/{service}`.

## Security and trusted connections

Bridge's sensitive endpoints include SSH settings and credentials, device pairing, data storage, TCP relay, plugin configuration reads, plugin logs and update checks. These endpoints enforce access policy themselves and do not rely on core middleware:

- When web login authentication is enabled on the server, only requests carrying a valid token are accepted.
- When authentication is disabled, requests from private, loopback, link-local, CGNAT or ULA network ranges are allowed.
- Requests whose Host matches a "Trusted connection" on the Bridge side are also allowed.

**Configure both sides (only when web login authentication is disabled).** When authentication is off and the server is accessed through a domain name or a non-private address, the same address or domain must be added on both the app side and the Bridge side before sensitive content is released. Bridge stores only the address or domain and matches on the request Host. Once web login authentication is enabled, only valid tokens are accepted and trusted connections no longer participate in access control. A trusted connection means the user has confirmed that the address is private; it is an access policy, not cryptographic authentication.

**Reverse proxy.** When accessing through a reverse proxy whose direct peer is on a private, loopback, link-local, CGNAT or mesh network, you must set `QWENPAW_BRIDGE_TRUST_PROXY=1` and ensure the proxy overwrites forwarding headers such as `X-Forwarded-For` or `X-Real-IP` and `X-Forwarded-Host`; otherwise requests are treated as having an uncertain source and sensitive endpoints reject them. Forwarding headers are trusted only when that variable is enabled and the direct peer is on one of those networks; a proxy reached directly over the public internet is not treated as a trusted source. Non-standard subnets assigned by mesh tools can be declared as private sources with `QWENPAW_BRIDGE_TRUSTED_CIDRS`.

Public deployments should still enable web login authentication and use HTTPS. Trusted connections cannot replace authentication.

## Update checks

The "About" block enables a daily check by default at 09:00, checking the latest stable release of the Bridge repository on GitHub. Console prompts and QwenPaw Node prompts can be turned off separately, and "Check for updates" can be run manually. A failed check does not erase the last successful result; the page shows both the error and the previous result. If the server starts after the check time and has not checked that day, it checks immediately.

## Versions and compatibility

- The plugin manifest requires server version `2.2.2` or later; the contract version `protocol_version` is currently `1`.
- New capabilities are only appended to `capabilities`, without incrementing `protocol_version`; older clients can ignore unknown capabilities.
- Basic device pairing has been available since Bridge 0.4.3, full pairing codes since 1.0.0, and agent data since 1.0.2; plugin data, plugin configuration and TCP relay since 1.1.0.
- Bridge 1.0.1 once provided an SSH tunnel pairing-code capability (`pairing_v3`), which 1.1.0 removed; pairing codes carry direct addresses only.

## Troubleshooting

| Symptom | Cause and fix |
| --- | --- |
| `/info` returns 404 | The plugin is not installed, or is installed but has not finished loading; confirm it appears on the "Plugins" page and try again shortly |
| `/info` returns 401 | Web sign-in is enabled and the request carries no token; access it from within the web console, or retry with a valid token |
| `plugin validate` reports `plugin.json not found` | `plugin validate` only accepts an extracted directory; extract first and validate the directory. `plugin install` accepts a directory, zip and URL directly |
| Device pairing issue returns 409 | Web login authentication is not enabled on the server; enable it and register a user before issuing |
| Accessing SSH credentials or data endpoints returns 401 with `trusted_address_required` | The source is not on a private network; enable web login authentication, or add the same trusted connection on both the app and Bridge sides |
| Reading plugin configuration returns 404 `plugin_config_not_found` | The server has neither the plugin directory nor a saved configuration for it |
| Plugin data write returns 412 `plugin_data_etag_mismatch` | The overwrite did not carry a matching ETag; read the data again before writing |
| Plugin data write returns 413 `plugin_data_too_large` | The 16 MiB per-plugin limit is exceeded; reduce the payload or split it across plugins |
| Plugin data write returns 413 `quota_exceeded` | The per-scope total or plugin-count limit is exceeded; remove unneeded data first |
| Manual check in "About" returns 502 | GitHub is unreachable; the last successful result is kept; retry when the network recovers |

## Related links

- [User guide: First connection](guide/connect.md): install prompts, QR sign-in and how to use access tokens.
- [User guide: Chats](guide/chats.md): the interface for full-text search.
- [User guide: Terminal and Git](guide/terminal-git.md): the origins and security limits of Bridge relay.
- [User guide: QwenPaw Node plugins](guide/plugins.md): what plugin data is for and its permissions.
- [User guide: Configuration, agents and runtime](guide/config-agents.md): the "Import from another client" flow.
- [QwenPaw Node Pair](pair.md): generate a pairing code without installing the plugin.
- [Protocol document](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/protocol.md): endpoint shapes, fields and measured limits.
