# Address Resolution

The same server often has multiple entry points. A LAN address is fast at home but unreachable outside; a tunnel address such as EasyTier is the opposite.
Users should not have to switch instances manually for this, so the address list is prioritized and requests fall back in order.

## Address model

`InstanceConfig.addresses: List<AddressEntry>`; each entry contains `id`, `type` (`DIRECT` / `SSH`),
`url` (direct connections only), an optional `alias` (display name), an optional `preferOn: NetworkHint` (`kind` is
`vpn` or `wifi`, and wifi can further restrict `ssid`), and a `tunnel: SshTunnelSpec` used only by SSH
(host, port, user, authentication, private key id, remote QwenPaw address, and local listening parameters).
The id is deterministically generated from the first 16 hex digits of the SHA-1 of the URL or SSH endpoint; old JSON has no id, and `ensureId()` fills it in once at load time.

Tunnel credentials are not stored in `AddressEntry`'s persisted fields: passwords are stored in `TunnelCredentialStore`
(key `cred|instance|address`), private keys in the global `SshKeyStore`, and host fingerprints are isolated by
`tunnel|instance|address|host|port`. The `SshProfileStore` used by direct terminal connections is not shared with tunnels.

The add flow generates the instance id as soon as the form or wizard is entered (`InstanceDraft.instanceId`); temporary tunnels, the actual connection, credentials, and fingerprints all share the same scope. Otherwise, a fingerprint confirmed during the validation phase would not be readable during the actual connection, and the confirmation dialog would keep reappearing. When tunnel startup encounters an unrecorded host key, it suspends the current connection and waits for confirmation (5-minute limit); after confirmation it reconnects within the same call. Cancellation, closing the dialog, or a timeout is treated as failure.

Two legacy fields serve only as migration sources: `baseUrl` (the earliest single address) and `baseUrls` (the previous version's string list). Both are annotated `@EncodeDefault(NEVER)`: storage uses `encodeDefaults = true`, and without this annotation `"baseUrl": null` would be written as well. `migrated()` migrates in three levels, `addresses > baseUrls > baseUrl`, and is idempotent.

## Resolution order

`InstanceRepository.resolveOrder()` outputs the address order to try for a request, with five priority levels:

1. The address manually selected for this run (`sessionPick`, not persisted)
2. The current network matching an address's `preferOn` (for example, "use EasyTier when VPN is detected")
3. The user's long-term `preferredBaseUrl`
4. Addresses already proven reachable on this network during this run (`runtimeHit`)
5. The user's original order

**`sessionPick` and `preferredBaseUrl` are two layers and must not be merged.** The former affects only the current opening
(the user taps an address under "Choose address" on the edit-instance page) and expires when the process ends; the latter is written into the configuration and persists long-term
(changed in the address entries of "Edit instance"). Putting both into one field would turn "just switch temporarily" into a permanent change,
or conversely make a long-term preference disappear after a restart. The "Choose address" dialog lists only direct addresses: an SSH entry's local port may change on every start and cannot serve as a stable selection key.

The first four of the five levels only **move an address to the front**; they neither deduplicate nor exclude others. Exclusion would make a manual selection
leave the instance completely unusable when that address fails, which directly conflicts with the goal of "fall back on failure".

During resolution, address-level tunnel entries obtain a local URL from `AddressTunnelGateway.ensureStarted()`:
DIRECT entries use `url` directly; SSH entries start the tunnel first, and if it is not ready or fails, the entry is skipped and the next one is tried. The synchronous
`resolveOrder()` only reads tunnels that are already running, so it never puts a local port that is not listening into the request chain.
`connect` / `connectWithToken` / `probeReachable` and agent requests for saved instances go through
`AddressChain`: an SSH entry is started only when its turn comes, avoiding starting every tunnel in the list in sequence,
where they kick each other off until only the last one remains usable. The gateway uses a mutex to keep exactly one session alive at a time;
when switching entries it stops the old one before starting the new one. After `bind()` resolves the current connection address, it calls `InstanceRepository.reconcileTunnel()`;
if the running tunnel does not belong to the current instance, or the current address is no longer that tunnel's local URL (for example, a direct address is now in use),
it disconnects the session, cancels reconnect listeners, and removes the notification and shortcut entry; deleting an instance also stops that instance's tunnel. Temporary tunnels used for draft validation and diagnostics on the connection page do not go through this reconcile.

The priority decision is implemented as the pure function `resolveOrderPure()`, because it has five inputs and
five combinations, and only unit tests can cover the edge cases (for example, `sessionPick` pointing to an address that has been removed from the list should be ignored).

**`sessionPick` must be synchronized into `AppState`.** In the repository it is an ordinary `mutableMap`,
not an observable object; if the UI read the repository directly, tapping an address in the selection dialog would not trigger
recomposition and the UI would remain on "Automatic (list order)". `AppViewModel.chooseSessionAddress()` therefore writes both the repository and
`_state.sessionPicks`, and the UI reads the latter.

## `runtimeHit` must be bucketed by network

The key is `id@network type`. A single-bucket cache causes a very concrete problem: after connecting to the LAN at home the cache records
`192.168.x.x`; when the user leaves and the VPN comes up, the cache still points at that address, so every request first waits for a
connection timeout before falling back. This is exactly why fallback addresses appear not to work. When the network changes, the bucket changes and the cache naturally expires.

`remove(id)` must clear all buckets for that instance by the `id@` prefix; otherwise cached entries remain after an instance is deleted.

## Cold start must probe

`resolvedBaseUrl()` returns only "the first after sorting" and **does not guarantee reachability**.
After a cold start or reinstall the runtime cache is empty; if the user places an address that no longer works on the current network first,
the UI reports a connection failure immediately and fallback addresses never get a chance.

Therefore `AppViewModel` calls `probeReachable()` after binding on cold start: in resolution order it uses
`probeClient()` (`DEFAULT` tier, 8-second `callTimeout`) to probe `GET /api/version` one by one; if the reachable address differs from the current binding, it rebinds and reloads. If all fail, everything stays as is and the user handles it manually.

## Network awareness

`NetworkMonitor` registers `registerDefaultNetworkCallback` and exposes `current: Snapshot(kind, ssid)`
and `online: Boolean`. Three implementation constraints:

1. **`onAvailable`, `onLost`, and `onCapabilitiesChanged` must all be overridden.**
   When a VPN disconnects, the system only calls `onLost` and does not send another capability change; if only capability changes were observed,
   the client would still think it is on the VPN after the VPN is removed.
2. **Determine VPN from `TRANSPORT_VPN` itself**; do not infer it as "anything not Wi-Fi is VPN":
   while a VPN is active, `TRANSPORT_WIFI` is usually still true.
3. **Return null when the SSID is unavailable**; do not proactively request location permission. Users who do not use the feature should not be disturbed;
   the cost is that addresses cannot be bound by Wi-Fi name, while VPN detection is unaffected.

`AppViewModel` subscribes to `online` and reloads only on a `false → true` transition.
When subscribing it must `drop(1)`: `StateFlow` emits the current value immediately on subscription,
and without dropping it the app would immediately fetch the chat list one more time.

## Validation and probe timeouts

The main client `defaultClient()` has a 20-second connect timeout and a 10-minute read timeout, and no `callTimeout`.
This suits normal requests (generation may take a long time), but "connected yet the peer never responds" (a half-open tunnel or VPN connection)
would leave the validation screen waiting for ten minutes.

Therefore `probeClient(policy)` was added: it creates clients by `AddressProbePlan.ProbePolicy` tier. The default tier `DEFAULT` is connect 4s / read 5s / `callTimeout 8s`, used for cold-start probing, diagnostics, and other probes such as plugins and search. For connection validation, hosts are classified into `LAN` (connect 1.5s / read 2.5s / `callTimeout 3s`) and `WAN` (connect 2.5s / read 3.5s / `callTimeout 4.5s`). Validation probes in parallel with a 200 ms gap between adjacent addresses and a 5 s total budget. Client instances for the same tier are cached and reused by `ProbePolicy`, but internally use `ConnectionPool(0, 1, TimeUnit.NANOSECONDS)`: the pool keeps no idle connections, so every probe performs a fresh handshake. The reason is that QwenPaw (uvicorn) has a keep-alive of only 5 seconds, while the interval between two validations is usually far longer; reusing an old connection would only read EOF and misreport a reachable address as a network outage. Probes also set `retryOnConnectionFailure = false`, so one failure is a real failure. Validation sends only one `GET /api/version`: its purpose is to answer "is this address reachable right now", not to determine whether sign-in is required, which is left to the actual connection flow.

## Address normalization: protocol, port, and hosting platforms

All entry points (validation, connection, agent listing, saving an instance) ultimately call
`InstanceRepository.normalizeBaseUrl()`, so the three address-related rules are concentrated in this one function
instead of being repeated on every page.

**The protocol is determined by host; do not always prepend `http://`.** Private-network addresses (`localhost`, `127.*`, `::1`,
`10/8`, `172.16/12`, `192.168/16`, `169.254/16`, `100.64/10`, and domains ending in `.local`, `.lan`, `.internal`, `.home`) get http; everything else gets https.
Addresses with an explicit protocol are not rewritten. The criterion is "is this address on a private or public network",
not "does the server support https"; the latter is unknowable to the client.

**Port backfill follows the protocol**: https backfills 443, http backfills 80. Previously everything backfilled 80,
turning `https://example.com` into `https://example.com:80`, which simply could not connect.

**Hosting platform domains are rejected during normalization.** `qwenpaw.platform.agentscope.io`
(including subdomains) and `modelscope.cn` (including subdomains) throw `IllegalArgumentException`,
whose message is the user-facing hint. These two kinds of instances connect through the platform's own authentication and forwarding;
connecting directly as a self-hosted instance only yields 401/404, so explaining that at the address entry step is better than letting users retry repeatedly.

Putting it here also solves "prevent moving to the next step": connection validation necessarily passes through this function,
and after the error is thrown `InstanceWizard`'s `verified` stays false, so "Next" remains unclickable; no second domain check is needed in the UI layer.
