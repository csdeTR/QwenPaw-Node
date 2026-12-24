package io.qwenpaw.node.ui.chat

import androidx.compose.runtime.compositionLocalOf

/**
 * 聊天页是否允许按需创建 WebView。
 *
 * 默认开启；设置页关闭后，Markdown 中的 Mermaid 只显示源码，不触碰渲染器。
 * 用 CompositionLocal 而不是逐层传参：消息气泡、Markdown 与代码块之间隔着
 * 多层可复用组件，逐层加参数会把一个显示开关扩散到所有调用点。
 */
val LocalChatWebViewEnabled = compositionLocalOf { true }

/** 应用级 Mermaid 渲染器；为 null 或开关关闭时不渲染。 */
val LocalMermaidRenderer = compositionLocalOf<MermaidRenderer?> { null }
