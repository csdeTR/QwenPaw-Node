# 状态如何流动

## 发送一条消息

1. `ChatViewModel.send()` 先检查 `_state.value.pendingOffline` 与 `_state.value.running`。有等待网络的待发消息时直接拦截并提示；运行中则调用 `sendSteer(trimmed)`，向当前轮次追加修正消息，不再丢弃输入。`sendSteer()` 先查 `chatSteerStatus` 的 `canSteer` 与 `turnId`，不可用时提示「当前回复暂不支持运行中修正，请稍候或先停止」；可用时以 `mobile-steer-<随机串>` 为 clientId 在本地追加一条 `submitting` 状态的用户消息，再调用 `sendChatSteer`，并按回执把状态更新为服务端返回的 `accepted` / `applied` / `failed`（网络失败记为 `unknown`）。运行中发送只支持文本，附件不参与 steer。

2. `ChatViewModel.beginSend()` 在发起网络请求前调用 `echoUser()`，由 `StreamAccumulator.appendUserMessage()` 把用户气泡与附件立即插入消息列表，实现本地乐观渲染。这一步是必要的：若等待服务端确认再显示，用户在弱网下会感到输入后毫无反应。

3. `ChatStreamClient` 建立 SSE 连接，将逐帧数据交给 `ChatEventParser`。

4. 增量帧只携带 `msg_id`、`index` 与 `text`，**不携带内容类型**。
   类型由先前到达的 `object=message` 帧声明，`StreamAccumulator` 据此维护
   `msg_id → Kind` 的映射表，后续增量按 `msg_id` 查表。

5. 每收到一批事件，`pushSnapshot()` 执行
   `_state.update { it.copy(messages = mergedMessages()) }`；
   `mergedMessages()` 拼接 `historyPrefix` 与 `accumulator.snapshot()`，
   Compose 侧的 `collectAsState` 随之触发重组。

## `snapshot()` 必须过滤空占位并返回新列表

`StreamAccumulator.snapshot()` 返回 `messages.filter { ... }`，每次调用都生成一个新列表。过滤只隐藏没有内容的智能体消息：角色不是助手的消息全部保留；助手消息在 `hasError`、`kind == IMAGE`、`tool != null` 或 `text` 非空时保留。因此空的 `object=message` start 帧不会留下空白思考行或空回复，而工具卡、图片与错误气泡仍会显示。

过滤后仍是新列表，这是正确性要求而非风格选择。Compose 判断状态是否变化依赖引用比较：若改成原地修改同一个可变列表并直接返回它，引用始终不变，`collectAsState` 不会认为状态发生了变化，界面就不会刷新。更糟的是 `LazyColumn` 也会认为数据未变，从而跳过本应重算的条目。

代价是每次推送都会分配一个新列表。在本项目的消息量级下，这个分配开销远小于「界面不刷新」的风险。

## 断线与停止

- **客户端断开不影响服务端。** 重新进入会话时，用 `reconnect: true` 再发一次
  `input` 为空的请求，即可挂回仍在运行的流。
- **停止之后必须重新拉取历史。** `stop` 之后服务端保留了已生成的部分内容，
  若只把本地状态改为「已停止」，那些已落库的内容会在界面上消失，
  下次进入会话时又突然出现。
- **取消协程时的收尾位置。** 取消承载流的 `Job` 会抛出 `CancellationException`，
  取消点之后的常规收尾代码不会执行，于是 `running = false` 永远不生效，
  按钮会一直卡在「停止」。正确做法是把收尾逻辑放到新启动的协程里执行。

## 渲染单元

原始 `ChatMessage` 不直接进入列表。它先经过 `ui/chat/ChatTimeline.kt` 折叠成 `ChatItem`：

- 按用户消息切分**回合**，每个智能体回合再按 `AssistantCollapse` 的三档设置折叠；
- 最终回复始终留在组外；「全部展开」把思考、工具与中间回复收进一个默认摊开的组，「折叠结果」把它们收进默认收起的组，「折叠过程」按连续的思考与工具分组；
- 组标题的步数等于组内条目数，中间回复也计入；标题文案是「处理完成，N 步」；
- 折叠逻辑是纯函数，不依赖 Compose，因此可由 `ChatTimelineTest` 在 JVM 上覆盖。

组内的中间正文用与普通回复相同的 `MessageBubble` 渲染（头像、操作行一致），思考与工具仍用紧凑行。`countSteps()` 只统计思考与工具，作为 `ChatItem.Steps` 的缺省标题；时间线显式传入按组内条目计算的 `titleCount`。

`ChatScreen` 随后按**条目**开窗渲染（`buildTimeline`），首屏只铺最近一页，向上滚动时补页。

窗口必须按**分组后的条目**计算，而不是按原始消息数。原因是两者量级差异很大：
一个包含多轮工具调用的「处理过程」条目，可能吞掉几十条原始消息。
若按消息数分页，翻一页可能只得到一两个条目，填不满屏幕，
用户会感觉「滚一下就到底了」而反复触发补页。

## 两份消息列表：历史前缀与本轮增量

界面上的消息始终是「历史 + 本轮增量」，两者**分开存放**：

| 变量 | 内容 | 更新时机 |
| --- | --- | --- |
| `ChatViewModel.historyPrefix` | 本轮之前已有、只读的消息 | `openChat` 成功、离线读缓存、`reconcileWithServer` |
| `StreamAccumulator` | 从打开会话那一刻起新增的消息 | 逐帧追加 |
| `ChatUiState.messages` | 两者的拼接结果 | 由 `mergedMessages()` 统一产出 |

拼接规则是纯函数 `mergeHistory(history, live)`，由 `MergeHistoryTest` 覆盖。
它不做去重：两侧的 id 体系不同（服务端 id vs `local-user-N`），强行合并会吞掉合法内容。
真正的对齐在回复结束后由 `reconcileWithServer` 用服务端历史整体替换一次。

历史上这两份列表混在一起写：`startRun()` 与 `pushSnapshot()` 直接写
`messages = accumulator.snapshot()`，而 accumulator 在 `openChat` 时刚被清空。
于是每发一条消息，此前所有消息都被整屏冲掉，要等流式内容陆续到达才长回来。
这就是「发送后页面空荡荡」与「回复完毕前看不到历史」的同一个根因。

**规则**：同一份界面状态有两个写入路径时，只要其中一条是「整体覆盖」，
另一条迟早会把对方的数据吃掉。覆盖必须收敛到一个拼接函数里。
换实例、删会话、归档当前会话、批量删除/归档时，要把前缀一起清空，
否则旧服务器的残留会被拼回来。

## `bind()` 只在真的换了实例时清空会话

`ChatViewModel.bind(instanceId)` 会被四个地方调用：切换实例、顶栏重连、
网络恢复、改动地址。它内部是否清空 `currentChatId`，决定了下一条消息是发进
当前会话还是新建一个。

历史上这里无条件清空。于是一次同实例重连（例如顶栏点一下重连）就把当前会话置空，
`send()` 随后走新建分支——用户看到的现象是「明明选了会话，发出去却新建了一个」。

判定抽成纯函数 `shouldClearOnBind(current, next)`：**两者都非空白且不同**才清空。
`next` 为空（例如冷启动尚无实例）时不清，`current` 为空时也无需清。
这条规则由 `ChatViewModelBindTest` 覆盖。

`refreshAll()` 复用 `bind()` 是合理的——它本来就是「重新绑定当前实例」；
问题不在复用，在于 `bind()` 把「重新绑定」误解成了「换实例」。

## 定时任务：列表与状态分开拉

`CronViewModel` 结构与 `InboxViewModel` 一致（`SupervisorJob + Dispatchers.Main.immediate`、
`MutableStateFlow`、`ErrorText.of`），但不复用分页骨架：cron 列表本身不翻页。

`GET /api/cron/jobs` 不带运行状态，状态只在 `/state` 与详情里。因此 `refresh()`
是两步：先换列表，再按并发上限 4 逐条拉 `/state` 填 `states`。
单条 `/state` 取不到只让该行显示「状态未知」，不把整页打成错误态——
一个任务的状态缺失不影响其余任务的开关与操作。
`serverTimezone` 与列表并行读取，失败保持 null，对照块不显示。

**整页错误与单行错误分开存放**：`error` 是列表拉取失败，`rowErrors[jobId]`
是单条动作失败。一个删除请求返回 409 不代表这一页加载失败。
409 且报文含 `promotion` 时，该行标成「需先确认」而不是「操作失败」，并露出审核入口。

**编辑时 `request` / `meta` 整份带回。** `CronDraft` 用 `JsonObject` 持有原始 JSON，
`toSpec()` 只替换 `input` / `session_id` / `user_id` 三个已知键，其余原样保留。
`id` 与 `enabled` 也原样带回，避免一次改名把暂停的任务重新启用、
或让 `PUT` 因 id 与路径不符返回 400。

## 工具调用控制：服务端快照 + 本地递减

聊天页的工具卡片 `ToolCard.callId` 就是 `tool_call_id`，`ChatUiState.toolCalls`
按它索引服务端登记的条目。只有 `!tool.done && toolCalls[callId] != null` 时才显示操作区：
服务端为已完成的条目只保留约 60 秒缓存，之后一律 404，给结束的卡片留按钮等于给了
一个必然失败的入口。

**倒计时不能依赖服务端刷新。** `offload_remaining` / `kill_remaining` 是取回那一刻的快照。
界面记下取回时的 `SystemClock.elapsedRealtime()`，每秒用「快照值 − 已过秒数」重算
（纯函数 `toolDeadlineLabel` 在 `ui/chat/ToolDeadline.kt`，由 `ToolDeadlineLabelTest` 覆盖），
归零后写「即将转入后台 / 即将中止」并触发一次 `refreshToolCalls()` 拿真实状态。

实时输出通过 `ToolStreamClient` 订阅 `/stream`，它不重连：服务端不重放，
重连只会立刻收到 `done`。流结束后用 `/output` 的权威结果替换 `toolLive`。
`currentSessionId` 是从 `currentChatId` 与 `chats` 现算的派生属性，不在状态里另存一份。
