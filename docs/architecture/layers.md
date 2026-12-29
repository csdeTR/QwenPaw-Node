# 整体分层

```
MainActivity ──> AppViewModel ──> InstanceRepository ──> InstanceStore + QwenPawApi
     │                                                            │
     └──> ChatViewModel ──> ChatStreamClient ──> SseReader ──> ChatEventParser
                  │                                                  │
                  │                                    StreamAccumulator
                  │                                                  │
                  └──> AppDatabase (Room: drafts / cached_messages / pending_sends) ─┘
```

依赖采用**手工装配**，没有引入依赖注入框架。`QwenPawApp` 在 `onCreate` 中一次性创建 26 个应用级依赖，代表性实例包括 `QwenPawApi`、`ChatStreamClient`、`ToolStreamClient`、`AppDatabase`、`InstanceRepository`、`NetworkMonitor`、`AvatarStore`、`ServerAvatarClient`、`ChatIconStore`、`FontManager`、`MermaidRenderer`、`PluginProbe`、`TranscriptionProbe`、`DownloadClient`、端内插件的 7 个组件（`PluginStore`、`PluginRegistry`、`PluginDataStore`、`PluginSourceStore`、`PluginInstaller`、`PluginIndexClient`、`PluginPayloadHolder`）、`LocalAsr`、`TerminalViewModel`、`AddressTunnelGateway`、`ChatOutputMonitor` 与 `TunnelIdleReminder`；`MainActivity` 的 ViewModel 工厂再从 `QwenPawApp` 取这些实例装配 `AppViewModel` 与 `ChatViewModel`。

选择手工装配而非 Hilt 的理由是层次只有两层（Application → ViewModel），依赖通过构造函数显式传入，编译期不需要注解处理器。代价是依赖已有 26 个，创建顺序与可选依赖（例如 `tunnelGateway` 回填到 `InstanceRepository`）都要在 `QwenPawApp` 中手工维护。
