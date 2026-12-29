# 目录职责

| 路径 | 职责 | 什么时候该改这里 |
| --- | --- | --- |
| `data/local/` | Room 数据库（草稿、离线消息缓存、待发消息）与 `InstanceStore`（实例配置与 token 的加密存储） | 需要新增本地持久化字段，或改动凭据存储方式时 |
| `data/model/` | 服务端 DTO，使用 `kotlinx.serialization` | 服务端字段增删，或新增接口需要新模型时 |
| `data/remote/` | `QwenPawApi`（全部 HTTP 端点）、`ChatStreamClient`（SSE 连接）、`ServerAvatarClient`（服务端头像缓存）、`DownloadClient`（流式下载到 `OutputStream`） | 接入新端点，或调整请求头、超时、重试策略时 |
| `data/stream/` | SSE 解析链路：`SseReader` → `ChatEventParser` → `StreamAccumulator`；`HistoryMapper` 负责把历史接口的返回映射为渲染单元 | 服务端帧格式变化，或发现某类内容没有被正确归类时 |
| `data/channel/` | 频道接入：`ChannelAuth`（扫码授权状态判定）、`ChannelForm` / `ChannelFormCatalog`（配置表单与字段规则）、`PydanticErrorText`（服务端校验错误转写） | 频道接入方式或配置字段变化时 |
| `data/languagepack/` | 语言包：`LanguagePack`（文件格式）、`LanguagePackStore`（内置与导入包的读取、安装、删除）、`PackCatalog` / `PackValidator`（下载索引与校验） | 语言包格式、安装规则或语言列表变化时 |
| `data/localmodel/` | `LocalModelProgress`（本地模型下载进度换算与状态文案） | 调整下载进度展示或状态文案时 |
| `data/qr/` | 配对二维码：`PairPayload`（地址、令牌与反代凭据解析）、`TokenClaims`（令牌载荷）、`AgentScopeQr`（平台二维码识别） | 配对码格式或扫码识别规则变化时 |
| `data/terminal/` | 终端与 SSH：`AddressTunnelGateway`（地址级隧道）、`SshTransport`（直连与插件中继）、`TerminalStore` 及 SSH 密钥、主机指纹与凭据存储 | 终端、SSH 或隧道行为变化时 |
| `data/update/` | `UpdateChecker`（版本检查与更新来源解析） | 更新来源或版本比较规则变化时 |
| `data/`（根） | `NetworkMonitor`（网络类型与连通性）、`InstanceRepository`（多实例与地址解析）、`AddressChain` / `AddressFallback`（多地址回退）、`AddressProbePlan`（探测超时分档） | 改动地址优先级、回退策略或网络感知时 |
| `data/plugin/` | `PluginProbe`（配套插件探测与能力判定）、`BridgeEvents`（插件事件流解析） | 插件 capability 增删，或探测规则变化时 |
| `data/transcription/` | `TranscriptionProbe`（服务端语音转写可用性判定与缓存） | 转写的可用条件变化，或服务端新增档位时 |
| `avatar/` | `AvatarStore`（头像文件）、`AvatarIntake`（GIF 判定与 EXIF 纠正）、`CropGeometry`（裁剪换算）、`AvatarCropScreen`（裁剪页）、`ChatIconStore`（会话图标） | 调整头像规格、裁剪交互或图片处理方式时 |
| `log/` | `RunLog`（进程内环形缓冲）、`LoggingInterceptor`、`LogImporter` | 新增日志类别、改动导出格式或脱敏规则时 |
| `ui/`（根） | 应用级状态与公共展示工具：`AppViewModel`（实例连接、外观、语言与首页偏好）、`AppVisibility`、`TimeLabels`、`LocalCopy`、`ArchiveTip` | 改动应用级状态或时间与本地化展示时 |
| `ui/chat/` | 对话页、会话列表与分组、输入条、Markdown 渲染、工具卡片、消息气泡与头像、语音浮层 | 绝大多数界面改动的落点 |
| `ui/settings/` | 实例连接表单、地址管理、设置页、智能体选择、模型与提供商（`ModelsViewModel` / `ModelsScreen`，含 `ModelCatalog.modelChoicesOf`） | 设置项增删，或连接流程变化时 |
| `ui/acl/` | 访问控制页：聊天渠道与邮件的待审批队列、名单增删 | ACL 端点或规则变化时 |
| `ui/agents/` | 智能体列表、资料、新建、可移植包导入导出、背景图与本地展示（`AgentPresentationStore`） | 智能体资料或导入导出流程变化时 |
| `ui/apps/` | 应用中心：PawApp 列表、官方应用、应用市场与 iframe 地址解析 | 应用市场或 PawApp 入口变化时 |
| `ui/backup/` | 备份：列表、创建、导出、导入、恢复与智能体导出 | 备份端点或恢复流程变化时 |
| `ui/channels/` | 通信频道：列表、配置表单、扫码授权与插件安装/修复 | 频道能力或配置表单变化时 |
| `ui/checkpoint/` | 检查点：自动开关、时间线、手动快照、回滚与清理 | 检查点端点或交互变化时 |
| `ui/common/` | 通用对话框、编辑器、WebView 容器、撤销条与表单校验等跨页面组件 | 需要新增或调整公共组件时 |
| `ui/console/` | 控制台：入口表、首页、子页与调试页 | 控制台入口或作用域变化时 |
| `ui/design/` | Qwen 设计组件与尺寸、语义 token（`QwenTokens`、`QwenDialog`、`QwenContentSheet` 等） | 调整通用视觉组件时 |
| `ui/diagnostics/` | 连接诊断：逐地址 TCP、SSH 隧道与 QwenPaw 探测 | 诊断项或探测顺序变化时 |
| `ui/git/` | Git：变更、历史、diff 与提交 | Git 端点或提交流程变化时 |
| `ui/home/` | 首页：服务器连接卡、快捷入口、最近会话、副标题与首页设置 | 首页布局或偏好变化时 |
| `ui/i18n/` | 语言与文案：`AppLocale`、`Texts`（非 Compose 文案入口）、语言选择与语言包资源 | 增加语言或调整取文案方式时 |
| `ui/inbox/` | 收件箱：事件列表、未读计数与分页 | 收件箱端点或分页变化时 |
| `ui/localmodels/` | 本地模型：下载进度轮询、配置、删除与运行时启停 | 本地模型端点或轮询策略变化时 |
| `ui/navigation/` | 导航：`AppNavHost`、`AppPage` / `AppRoutes`、页面转场与 Tab 历史 | 新增页面或调整导航结构时 |
| `ui/plugins/` | 服务端插件管理、依赖升级与插件动作解析 | 插件管理端点或升级流程变化时 |
| `ui/search/` | 首页全局搜索：功能入口、本机设置、快捷动作与最近会话，仅匹配标题 | 搜索范围或匹配规则变化时 |
| `ui/shell/` | 应用底栏：内建入口与插件页签配置 | 调整底栏入口或页签行为时 |
| `ui/terminal/` | 终端页与 `TerminalViewModel`：PTY、Bridge 中继、SSH 直连共用 tab 容器，含输入法与重排适配 | 终端交互或输入法适配变化时 |
| `ui/stats/` | 用量统计：`UsageViewModel`（四个端点并行取数、分块报错）、`UsageAggregation`（区间换算、按模型聚合、趋势补齐）、`UsageChart`（Vico 双线折线）、`UsageScreen` | 调整统计口径、换图表库或改范围档位时 |
| `ui/skills/` | 技能：`SkillsViewModel`（列表 / 池并行拉、启停、正文编辑、新建与删除）、`SkillCopy`（来源标签、frontmatter 判据、扫描拦截文案、`last_updated` 折算）、`SkillsScreen` | 技能端点增删，或服务端校验规则变化时 |
| `ui/mcp/` | MCP：`McpViewModel`（客户端、工具、策略三段各自独立报错）、`McpPolicyEdit`（整读整写的纯函数）、`McpScreen` | MCP 策略字段增删，或白名单语义变化时 |
| `ui/market/` | 服务端扩展状态：`MarketViewModel`（技能来源与搜索、插件目录与在线市场、安装队列） | 服务端扩展端点增删，或安装状态变化时 |
| `ui/extensions/` | 「扩展」页：应用 / 插件 / 技能三个页签、应用市场与 PawApp 宿主、插件与技能完整操作 | 扩展页交互或页签增减时 |
| `localplugin/` | 端内插件：清单解析、zip 安装、注册表、JS 桥、本地存储与市场索引 | 插件运行时、安装规则或市场索引变化时 |
| `ui/localplugin/` | 端内插件管理页、市场页、插件页面宿主与快捷入口运行时 | 端内插件入口或页面交互变化时 |
| `data/market/` | `MarketLinkResolver`（QwenPaw 来源的详情页地址换算：服务端给的是安装用 URL，平台只认 UUID） | 平台地址规则变化，或服务端补上 `details_url` 后 |
| `ui/theme/` | 配色、字号缩放、MiSans 字体接入与系统字体隔离 | 调整视觉 token 或字号体系时 |
| `ui/log/` | 运行日志页 | 调整日志展示形态时 |
| `ui/workspace/` | 工作区文件：目录浏览、文本与图片预览、下载计划与进度、SAF 落盘（`SafDownloads`） | 调整文件浏览交互或下载落盘方式时 |
| `voice/` | 录音（`VoiceInput`，两种来源共用一条采集循环）、变体无关的接缝（`LocalAsr` / `LocalEngine` / `LocalModelState`）、WAV 封装（`WavWriter`）、重采样（`LinearResampler`）、服务端转写调用（`ServerTranscriber`） | 调整采集参数、换录音格式或改转写失败文案时 |
| `voice/`（`full` 源码集） | `LocalAsrProvider` → `SherpaAsr`（模型下载、安装与删除）、`SherpaEngine`（`OnlineRecognizer` 的包装） | 调整端上识别参数、换模型或改解压方式时 |
| `voice/`（`nosherpa` 源码集） | `LocalAsrProvider` → `LocalAsr.Disabled`，不引用任何 sherpa 类 | 一般不修改；它的存在只是为了让 `main` 不用条件编译 |
| `font/` | MiSans 运行时下载、系统字体文件加载与来源偏好 | 调整字体来源或下载策略时 |
| `notify/` | 本地通知与前台服务：`ChatOutputTracker` 状态机、`ChatOutputMonitor` 与 `ChatMonitorService`（已进入对话的输出监控、完成通知、停止监听）、SSH 隧道通知与 `TunnelIdleReminder`、`TunnelShortcut`；项目没有推送通道 | 调整通知触发条件或后台保活时 |

**两个语音变体靠源码集隔离。** `app/src/main` 只依赖 `LocalAsr` 这层接口，
sherpa 的实现与 `fullImplementation` 的 AAR 都只在 `app/src/full`；
`app/src/nosherpa` 提供同名 `LocalAsrProvider` 但返回不可用实现。
因此 `nosherpa` 编译期就不含端上引擎，四个 ABI 的包都不带 `libsherpa-onnx-jni.so`，
详见 [protocol.md](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/protocol.md) 第 14 节与 发版记录 7.1。
