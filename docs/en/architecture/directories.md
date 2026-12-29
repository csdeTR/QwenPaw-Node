# Directories

| Path | Responsibility | When to change it |
| --- | --- | --- |
| `data/local/` | Room database (drafts, offline message cache, pending messages) and `InstanceStore` (encrypted storage of instance configuration and tokens) | When adding locally persisted fields or changing how credentials are stored |
| `data/model/` | Server DTOs, using `kotlinx.serialization` | When server fields are added or removed, or a new endpoint needs new models |
| `data/remote/` | `QwenPawApi` (all HTTP endpoints), `ChatStreamClient` (SSE connections), `ServerAvatarClient` (server avatar cache), `DownloadClient` (streaming downloads to an `OutputStream`) | When adding an endpoint, or adjusting request headers, timeouts, or retry policies |
| `data/stream/` | SSE parsing pipeline: `SseReader` → `ChatEventParser` → `StreamAccumulator`; `HistoryMapper` maps history endpoint responses to render units | When the server frame format changes, or when some content type is not classified correctly |
| `data/channel/` | Channel integration: `ChannelAuth` (QR authorization state determination), `ChannelForm` / `ChannelFormCatalog` (configuration forms and field rules), `PydanticErrorText` (server validation error translation) | When channel integration or configuration fields change |
| `data/languagepack/` | Language packs: `LanguagePack` (file format), `LanguagePackStore` (reading, installing, and deleting built-in and imported packs), `PackCatalog` / `PackValidator` (download index and validation) | When the language pack format, installation rules, or language list change |
| `data/localmodel/` | `LocalModelProgress` (local model download progress conversion and status copy) | When adjusting download progress display or status copy |
| `data/qr/` | Pairing QR codes: `PairPayload` (address, token, and reverse-proxy credential parsing), `TokenClaims` (token payload), `AgentScopeQr` (platform QR code recognition) | When the pairing code format or QR recognition rules change |
| `data/terminal/` | Terminal and SSH: `AddressTunnelGateway` (address-level tunnels), `SshTransport` (direct connections and plugin relay), `TerminalStore`, and SSH key, host fingerprint, and credential storage | When terminal, SSH, or tunnel behavior changes |
| `data/update/` | `UpdateChecker` (version checks and update source resolution) | When update sources or version comparison rules change |
| `data/` (root) | `NetworkMonitor` (network type and connectivity), `InstanceRepository` (multi-instance and address resolution), `AddressChain` / `AddressFallback` (multi-address fallback), `AddressProbePlan` (probe timeout tiers) | When changing address priority, fallback strategy, or network awareness |
| `data/plugin/` | `PluginProbe` (companion plugin probing and capability determination), `BridgeEvents` (plugin event stream parsing) | When plugin capabilities are added or removed, or probe rules change |
| `data/transcription/` | `TranscriptionProbe` (server-side speech transcription availability determination and caching) | When transcription availability conditions change, or the server adds tiers |
| `avatar/` | `AvatarStore` (avatar files), `AvatarIntake` (GIF detection and EXIF correction), `CropGeometry` (crop conversion), `AvatarCropScreen` (crop screen), `ChatIconStore` (chat icons) | When adjusting avatar specifications, crop interaction, or image processing |
| `log/` | `RunLog` (in-process ring buffer), `LoggingInterceptor`, `LogImporter` | When adding log categories, or changing the export format or redaction rules |
| `ui/` (root) | Application-level state and shared presentation utilities: `AppViewModel` (instance connection, appearance, language, and home preferences), `AppVisibility`, `TimeLabels`, `LocalCopy`, `ArchiveTip` | When changing application-level state or time and localization display |
| `ui/chat/` | Chat page, chat list and grouping, input bar, Markdown rendering, tool cards, message bubbles and avatars, voice overlay | Where most UI changes land |
| `ui/settings/` | Instance connection forms, address management, settings pages, agent selection, models and providers (`ModelsViewModel` / `ModelsScreen`, including `ModelCatalog.modelChoicesOf`) | When settings are added or removed, or the connection flow changes |
| `ui/acl/` | Access control pages: pending approval queues for chat channels and mail, list additions and removals | When ACL endpoints or rules change |
| `ui/agents/` | Agent list, profile, creation, portable package import and export, background image, and local presentation (`AgentPresentationStore`) | When agent profiles or import/export flows change |
| `ui/apps/` | App center: PawApp list, official apps, app marketplace, and iframe address resolution | When the app marketplace or PawApp entry points change |
| `ui/backup/` | Backup: list, create, export, import, restore, and agent export | When backup endpoints or restore flows change |
| `ui/channels/` | Communication channels: list, configuration forms, QR authorization, and plugin installation/repair | When channel capabilities or configuration forms change |
| `ui/checkpoint/` | Checkpoints: automatic toggle, timeline, manual snapshots, rollback, and cleanup | When checkpoint endpoints or interactions change |
| `ui/common/` | Shared dialogs, editors, WebView containers, undo bars, and form validation used across pages | When adding or adjusting shared components |
| `ui/console/` | Console: entry table, home page, subpages, and debug page | When console entries or scopes change |
| `ui/design/` | Qwen design components and dimensions, semantic tokens (`QwenTokens`, `QwenDialog`, `QwenContentSheet`, etc.) | When adjusting shared visual components |
| `ui/diagnostics/` | Connection diagnostics: per-address TCP, SSH tunnel, and QwenPaw probes | When diagnostic items or probe order change |
| `ui/git/` | Git: changes, history, diff, and commit | When Git endpoints or commit flows change |
| `ui/home/` | Home: server connection card, shortcuts, recent chats, subtitle, and home settings | When the home layout or preferences change |
| `ui/i18n/` | Language and copy: `AppLocale`, `Texts` (non-Compose copy entry point), language selection, and language pack resources | When adding a language or changing how copy is resolved |
| `ui/inbox/` | Inbox: event list, unread count, and pagination | When inbox endpoints or pagination change |
| `ui/localmodels/` | Local models: download progress polling, configuration, deletion, and runtime start/stop | When local model endpoints or polling strategy change |
| `ui/navigation/` | Navigation: `AppNavHost`, `AppPage` / `AppRoutes`, page transitions, and tab history | When adding pages or adjusting the navigation structure |
| `ui/plugins/` | Server-side plugin management, dependency upgrades, and plugin action resolution | When plugin management endpoints or upgrade flows change |
| `ui/search/` | Home global search: feature entries, local settings, quick actions, and recent chats; matches titles only | When the search scope or matching rules change |
| `ui/shell/` | App bottom bar: built-in entries and plugin tab configuration | When adjusting bottom bar entries or tab behavior |
| `ui/terminal/` | Terminal page and `TerminalViewModel`: a shared tab container for PTY, Bridge relay, and direct SSH, including IME and relayout adaptations | When terminal interaction or IME adaptation changes |
| `ui/stats/` | Usage statistics: `UsageViewModel` (four endpoints fetched in parallel, per-block errors), `UsageAggregation` (range conversion, per-model aggregation, trend backfill), `UsageChart` (Vico dual-line chart), `UsageScreen` | When adjusting statistic definitions, switching chart libraries, or changing range tiers |
| `ui/skills/` | Skills: `SkillsViewModel` (parallel list / pool fetch, enable/disable, body editing, creation and deletion), `SkillCopy` (source labels, frontmatter criteria, scan interception copy, `last_updated` conversion), `SkillsScreen` | When skill endpoints are added or removed, or server validation rules change |
| `ui/mcp/` | MCP: `McpViewModel` (independent errors for the client, tools, and policy sections), `McpPolicyEdit` (pure functions for whole-document read/write), `McpScreen` | When MCP policy fields are added or removed, or allowlist semantics change |
| `ui/market/` | Server extension state: `MarketViewModel` (skill sources and search, plugin catalog and online marketplace, install queue) | When server extension endpoints are added or removed, or install state changes |
| `ui/extensions/` | The "Extensions" page: three tabs for apps / plugins / skills, app marketplace and PawApp host, full plugin and skill operations | When Extensions page interactions or tabs change |
| `localplugin/` | On-device plugins: manifest parsing, zip installation, registry, JS bridge, local storage, and marketplace index | When the plugin runtime, installation rules, or marketplace index change |
| `ui/localplugin/` | On-device plugin management page, marketplace page, plugin page host, and shortcut entry runtime | When on-device plugin entries or page interactions change |
| `data/market/` | `MarketLinkResolver` (QwenPaw source detail page URL conversion: the server provides an install URL, but the platform only accepts UUIDs) | When platform URL rules change, or after the server adds `details_url` |
| `ui/theme/` | Color schemes, font scaling, MiSans font integration, and system font isolation | When adjusting visual tokens or the font size system |
| `ui/log/` | Runtime log page | When adjusting log presentation |
| `ui/workspace/` | Workspace files: directory browsing, text and image preview, download planning and progress, SAF saving (`SafDownloads`) | When adjusting file browsing interaction or download saving |
| `voice/` | Recording (`VoiceInput`, both sources share one capture loop), variant-agnostic seams (`LocalAsr` / `LocalEngine` / `LocalModelState`), WAV packaging (`WavWriter`), resampling (`LinearResampler`), server transcription calls (`ServerTranscriber`) | When adjusting capture parameters, changing the recording format, or changing transcription failure copy |
| `voice/` (`full` source set) | `LocalAsrProvider` → `SherpaAsr` (model download, installation, and deletion), `SherpaEngine` (wrapper around `OnlineRecognizer`) | When adjusting on-device recognition parameters, changing models, or changing the extraction method |
| `voice/` (`nosherpa` source set) | `LocalAsrProvider` → `LocalAsr.Disabled`, referencing no sherpa classes | Normally not modified; it exists only so `main` does not need conditional compilation |
| `font/` | MiSans runtime download, system font file loading, and source preference | When adjusting font sources or the download strategy |
| `notify/` | Local notifications and foreground services: `ChatOutputTracker` state machine, `ChatOutputMonitor` and `ChatMonitorService` (output monitoring for entered chats, completion notifications, stop listening), SSH tunnel notifications and `TunnelIdleReminder`, `TunnelShortcut`; the project has no push channel | When adjusting notification triggers or background keep-alive |

**The two voice variants are isolated by source set.** `app/src/main` depends only on the `LocalAsr` interface;
the sherpa implementation and the `fullImplementation` AAR exist only in `app/src/full`;
`app/src/nosherpa` provides a same-named `LocalAsrProvider` that returns an unavailable implementation.
As a result, `nosherpa` contains no on-device engine at compile time, and none of its four ABI packages include `libsherpa-onnx-jni.so`.
See [protocol.md](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/protocol.md) section 14 and release record 7.1 for details.
