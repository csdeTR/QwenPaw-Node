# QwenPaw Node Pair

QwenPaw Node Pair (Pair for short) is a local pairing-code generator for QwenPaw Node. It is a purely static web page that assembles pairing codes and draws QR codes on your machine without connecting to any server. It suits cases where Bridge cannot be installed on the server, or where you only need a temporary pairing code.

- Online tool: <https://csdetr.github.io/QwenPaw-Node-Pair/>
- Source: [GitHub](https://github.com/csdetr/QwenPaw-Node-Pair) / [Gitee](https://gitee.com/csdetr/QwenPaw-Node-Pair)

## Quick start

1. **Get an access token.** Open the "QwenPaw token command generator", choose "Local install", "Docker container" or "Login endpoint" according to how QwenPaw is deployed, copy the generated command and run it on the machine hosting QwenPaw to obtain an access token. If web login authentication is disabled on the server, skip this step and use a "no-auth pairing code" instead.
2. **Fill in the pairing-code details.** Return to the "Pairing code generator", choose the generation type, fill in the instance name (optional), server address and aliases, and paste the access token.
3. **Generate and scan.** Tap "Generate pairing code" and read the QR code with the scan entry in QwenPaw Node; you can also copy the pairing-code text or download the QR code as SVG. Scanning with the system camera only yields plain text.

## Before you start

- A QR code and an access token are equivalent to sign-in credentials. Do not use the page on a public computer or in a browser with untrusted extensions, and do not screenshot or share the code.
- The page sends no data to any server and makes no business network requests. Pairing codes, access tokens and passwords exist only in page memory and are cleared when you close or refresh the page.
- The page stores only three interface preferences locally: `qwenpaw-node-pair:disclaimer-hidden` (the "do not show the notice again" flag), `qwenpaw-node-pair:theme` (appearance) and `qwenpaw-node-pair:locale` (language). It writes no cookies, URLs or logs.
- QR codes are generated locally with [uqr](https://github.com/unjs/uqr); no third-party QR code service is used.

The first visit shows a notice before use; tick "Do not show this again" and it will not reappear. None of the notice's content affects offline use.

## Interface and language

- **Appearance**: the monitor icon at the top right of the page header offers three states: "Follow system", "Light" and "Dark"; the default is follow system.
- **Language**: the globe icon at the top right switches between Simplified Chinese, English and Japanese. On first visit the language follows the browser language; other languages fall back to Simplified Chinese. A manual choice is saved locally and used from then on.

## Pairing code generator

The page opens on the "Pairing code generator" by default. There are three generation types:

| Type | When to use | Pairing-code contents |
| --- | --- | --- |
| Full pairing code | Web login authentication is enabled on the server and the address and name should be filled in at scan time | `v=1`, including name, address, aliases, optional reverse proxy credentials and the access token |
| Token-only code | Only the access token needs refreshing; the user enters the address in the app | `v=1&token=...` |
| No-auth pairing code | Web login authentication is disabled on the server | `v=2&auth=none`, no access token; may include name, address, aliases and reverse proxy credentials |

Both the full pairing code and the no-auth pairing code accept an optional instance name (up to 64 characters), server addresses and aliases (up to 5), and optional nginx or openresty Basic authentication username and password (up to 128 characters each, and both must be filled together); the full pairing code also requires an access token. Addresses can be moved up, moved down and deleted; the first is the default address and the rest are fallbacks in order. The token-only code keeps only the access token field.

The 128-character limit for the reverse proxy username and password is imposed by the page input's `maxlength`; the generation function itself does not truncate. The no-auth code (`v=2`) implementation only checks that username and password are paired, not the limit. These are local interface limits, not server-enforced constraints.

**Reverse proxy authentication.** This section is collapsed by default and should be filled in only when the reverse proxy has Basic authentication enabled. Username and password must both be filled or both left empty; the password is delivered with the QR code and is equivalent to a credential.

After tapping "Generate pairing code", the page shows the QR code, the pairing-code text and its character count, with "Copy pairing code" and "Download QR code SVG" actions. Read the QR code with the scan entry in QwenPaw Node; the system camera can only read it as plain text.

**Limits:**

| Item | Limit |
| --- | --- |
| Server addresses | 5 |
| Instance name, aliases | 64 characters |
| Reverse proxy username and password | 128 characters (interface maxlength; not checked by the no-auth code) |
| Total pairing-code length | 1800 characters |

Pairing codes from both Pair and Bridge contain only direct addresses and do not generate the protocol's `ai`, `tun` or `tpass` (SSH tunnel) fields. To use an SSH tunnel in QwenPaw Node, add it separately to the instance's address entries.

## Token command generator

The QwenPaw core does not provide an endpoint for issuing device tokens, and `qwenpaw auth` only offers `reset-password`. This tab generates commands for different runtime environments. The commands run on the machine hosting QwenPaw; the token appears only in the terminal output and is never received or stored by the web page.

**Three runtime modes:**

- **Local install**: run `~/.qwenpaw/venv/bin/python` as the same system user that runs QwenPaw and call `qwenpaw.app.auth.create_token` to issue a token, then request `/api/auth/verify` to validate it. You must use the same system user as QwenPaw; do not use root or sudo, otherwise a different key directory is read and the server will not accept the issued token.
- **Docker container**: run the same script inside the container with `docker exec`. Enter the container name, and optionally the user inside the container and the interpreter path; the container user must match the user running QwenPaw.
- **Login endpoint**: submit the username and password to `POST /api/auth/login`, with `expires_in` in seconds. Suitable for any machine that can reach the instance, including container deployments or setups that have been removed from the unauthenticated allowlist; the password is read with `getpass` and never enters shell history or process arguments.

Validity options are 7 days, 30 days, 90 days and long-term. Long-term means about one hundred years on the core side. The generated result also includes an optional authentication-status check command to confirm that `/api/auth/status` is reachable and whether authentication is enabled.

The local and Docker modes call `/api/auth/verify` immediately after issuing to self-check, so a token signed with the wrong user is not carried to the phone only to fail with 401. The login endpoint mode distinguishes a wrong password (401), a locked account (423) and too many requests (429).

Tokens obtained this way are not in QwenPaw Node Bridge's registry, so the Bridge settings page cannot view, rename or revoke them; the core provides `POST /api/auth/revoke-token` to revoke a token individually by its plaintext. To manage tokens per device, use Bridge device pairing.

## Pairing-code format

The format follows [section 37 of the protocol document](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/protocol.md#37设备配对与访问令牌登录插件-v043配对码扩展-bridge-100bridge-110-起移除隧道) in the QwenPaw-Node repository. Pair is the third implementation after the client's `PairQr` and Bridge's `_pair_payload`, calibrated against the sample strings in the protocol; `npm test` compares them byte for byte.

### v1: access token required

```
qwenpaw-node://pair?v=1&name=<pct>&addr=<pct>&addr=<pct>&alias=<pct>&alias=<pct>&buser=<pct>&bpass=<pct>&token=<pct>
```

- Key order is fixed: `v` → `name` → all `addr` → all `alias` → `buser`/`bpass` → `token`.
- Percent-encoding follows RFC3986: only `A-Z a-z 0-9 - . _ ~` are kept; everything else is converted to `%XX` by UTF-8 byte; `+` is not treated as a space.
- Token-only mode is `qwenpaw-node://pair?v=1&token=<pct>`, with the address entered by the user in the app.

### v2: web login authentication disabled

```
qwenpaw-node://pair?v=2&auth=none&name=<pct>&addr=<pct>&alias=<pct>&buser=<pct>&bpass=<pct>
```

- Contains no `token` and no QwenPaw account password; `buser`/`bpass` are reverse proxy Basic credentials, not QwenPaw login credentials.
- Older clients treat `v=2` as an unsupported version and prompt you to upgrade the app, rather than mistakenly reporting a missing token.
- **The client does not support this version yet.** Pair provides the generation side first; the client must parse it with the semantics "when `v=2` and `auth=none`, no sign-in is required and the token is empty" before it can be used.

## How Pair and Bridge divide the work

| Item | QwenPaw Node Bridge | QwenPaw Node Pair |
| --- | --- | --- |
| Where it runs | Server plugin | Local static page in the browser |
| Installation required | Yes | No |
| Access token source | Issued and registered by the plugin | Obtained by the user locally and pasted |
| Manage tokens in the Bridge interface | Yes | No |
| Support SSH tunnel addresses | No | No |
| Support no-auth pairing codes | Does not generate | Can generate; client does not support yet |

In most cases either one is enough: prefer Bridge when you can install a server plugin, since tokens can be registered and revoked; use Pair when you cannot install a plugin, or only need a temporary QR code for a token.

## Privacy

- The page sends no data to any server and makes no business network requests; the released build enforces this with `connect-src 'none'` in its `Content-Security-Policy`.
- Pairing codes, access tokens and passwords exist only in page memory and are cleared when you close or refresh the page.
- No cookies, URLs or logs are written. Only three interface preferences are persisted to `localStorage`, as described under "Before you start".
- QR codes are generated locally without calling any third-party service.
- Do not use the page on a public computer or in a browser with untrusted extensions. A QR code and an access token are equivalent to sign-in credentials.

## FAQ

| Symptom | Cause and fix |
| --- | --- |
| Nothing happens when scanning the QR code with the system camera | The system camera can only read plain text; use the scan entry in QwenPaw Node |
| After scanning, the message says the QR code was generated by a newer client and the app should be upgraded | A no-auth pairing code (`v=2`) was used, which the current client does not support yet; use a full pairing code or wait for a client update |
| Local install issues a token but verification returns 401 | The executing user differs from the user running QwenPaw, or `HOME` or the venv path is wrong; do not use root or sudo, and switch to the login endpoint if necessary |
| Docker mode reports that the container or user cannot be found | Confirm the container name; the container user must match the user running QwenPaw; for custom images, enter the full path of the interpreter inside the venv |
| Login endpoint reports a wrong username or password, 423 or 429 | Check the credentials; if the account is temporarily locked or too many requests were made, retry later |
| Cannot connect behind a reverse proxy | If nginx or openresty has Basic authentication enabled, fill in both username and password under "Reverse proxy authentication"; otherwise leave both empty |
| The generated pairing code exceeds the length limit | Reduce the number of server addresses, or shorten the instance name and aliases |
| The page language or theme is not what you expect | Use the globe/monitor icons at the top right of the page header; on first visit the language follows the browser language |

## Local development and deployment

Used only for hot reload; nothing is bundled or minified, and the `site/` directory itself is the release artifact.

```bash
npm install
npm run vendor:qr   # copy uqr to site/vendor/
npm run dev         # http://127.0.0.1:5173
npm test            # unit tests for protocol samples and command generation
npm run serve       # open site/ with a static server, matching production behavior
```

`npm run dev` removes the strict CSP in the development server to allow hot reload; `site/index.html` itself always keeps `connect-src 'none'`.

`.github/workflows/pages.yml` runs the tests first on every push to `master`, then uploads `site/` to GitHub Pages. For the first deployment, set the source to GitHub Actions under Settings → Pages in the repository.

## Related links

- [Online tool](https://csdetr.github.io/QwenPaw-Node-Pair/)
- [GitHub repository](https://github.com/csdetr/QwenPaw-Node-Pair) / [Gitee repository](https://gitee.com/csdetr/QwenPaw-Node-Pair)
- [QwenPaw Node Bridge](bridge.md): after installing the plugin, pairing codes can be generated and managed directly on the server.
- [User guide: First connection](guide/connect.md): QR sign-in and how to use access tokens.
- [Protocol document section 37](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/protocol.md#37设备配对与访问令牌登录插件-v043配对码扩展-bridge-100bridge-110-起移除隧道): pairing-code format and compatibility rules.
