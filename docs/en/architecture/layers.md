# Layers

```
MainActivity ──> AppViewModel ──> InstanceRepository ──> InstanceStore + QwenPawApi
     │                                                            │
     └──> ChatViewModel ──> ChatStreamClient ──> SseReader ──> ChatEventParser
                  │                                                  │
                  │                                    StreamAccumulator
                  │                                                  │
                  └──> AppDatabase (Room: drafts / cached_messages / pending_sends) ─┘
```

Dependencies are **assembled by hand**; no dependency injection framework is used. `QwenPawApp` creates 26 application-level dependencies at once in `onCreate`. Representative instances include `QwenPawApi`, `ChatStreamClient`, `ToolStreamClient`, `AppDatabase`, `InstanceRepository`, `NetworkMonitor`, `AvatarStore`, `ServerAvatarClient`, `ChatIconStore`, `FontManager`, `MermaidRenderer`, `PluginProbe`, `TranscriptionProbe`, `DownloadClient`, the seven components of the on-device plugin system (`PluginStore`, `PluginRegistry`, `PluginDataStore`, `PluginSourceStore`, `PluginInstaller`, `PluginIndexClient`, `PluginPayloadHolder`), `LocalAsr`, `TerminalViewModel`, `AddressTunnelGateway`, `ChatOutputMonitor`, and `TunnelIdleReminder`; `MainActivity`'s ViewModel factory then takes these instances from `QwenPawApp` to assemble `AppViewModel` and `ChatViewModel`.

Manual assembly was chosen over Hilt because there are only two layers (Application → ViewModel), dependencies are passed explicitly through constructors, and no annotation processor is needed at compile time. The cost is that there are already 26 dependencies, and both the creation order and optional dependencies (for example, `tunnelGateway` being backfilled into `InstanceRepository`) must be maintained by hand in `QwenPawApp`.
