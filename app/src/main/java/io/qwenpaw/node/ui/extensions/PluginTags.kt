package io.qwenpaw.node.ui.extensions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.market.compatWarning
import io.qwenpaw.node.ui.theme.LocalQwenDarkTheme

/**
 * 插件类型标签的色名。
 *
 * 三个页签各有一套独立的映射（已安装 / 官方 / 市场），颜色沿用 Web 控制台
 * 的 AntD preset 色板，不能把其中一个页签的映射拿去套另一个页签。
 */
internal enum class PluginTagTone { BLUE, GEEKBLUE, PURPLE, CYAN, GREEN, ORANGE, NEUTRAL }

private data class TagColors(val container: Color, val border: Color, val content: Color)

@Composable
private fun colorsOf(tone: PluginTagTone): TagColors {
    val dark = LocalQwenDarkTheme.current
    return when (tone) {
        PluginTagTone.BLUE -> if (dark) {
            TagColors(Color(0xFF111A2C), Color(0xFF15325A), Color(0xFF3C89E8))
        } else {
            TagColors(Color(0xFFE6F4FF), Color(0xFF91CAFF), Color(0xFF0958D9))
        }
        PluginTagTone.GEEKBLUE -> if (dark) {
            TagColors(Color(0xFF131629), Color(0xFF1C2755), Color(0xFF5273E0))
        } else {
            TagColors(Color(0xFFF0F5FF), Color(0xFFADC6FF), Color(0xFF1D39C4))
        }
        PluginTagTone.PURPLE -> if (dark) {
            TagColors(Color(0xFF1A1325), Color(0xFF301C4D), Color(0xFF854ECA))
        } else {
            TagColors(Color(0xFFF9F0FF), Color(0xFFD3ADF7), Color(0xFF531DAB))
        }
        PluginTagTone.CYAN -> if (dark) {
            TagColors(Color(0xFF112123), Color(0xFF144848), Color(0xFF33BCB7))
        } else {
            TagColors(Color(0xFFE6FFFB), Color(0xFF87E8DE), Color(0xFF08979C))
        }
        PluginTagTone.GREEN -> if (dark) {
            TagColors(Color(0xFF162312), Color(0xFF274916), Color(0xFF6ABE39))
        } else {
            TagColors(Color(0xFFF6FFED), Color(0xFFB7EB8F), Color(0xFF389E0D))
        }
        PluginTagTone.ORANGE -> if (dark) {
            TagColors(Color(0xFF2B1D11), Color(0xFF593815), Color(0xFFE89A3C))
        } else {
            TagColors(Color(0xFFFFF7E6), Color(0xFFFFD591), Color(0xFFD46B08))
        }
        PluginTagTone.NEUTRAL -> if (dark) {
            TagColors(Color(0xFF1D1D1D), Color(0xFF424242), Color(0xD9FFFFFF))
        } else {
            TagColors(Color(0xFFFAFAFA), Color(0xFFD9D9D9), Color(0xE0141413))
        }
    }
}

/** 圆角标签：彩色底、细边框与同色系文字，对应 Console 的 `Tag color=…`。 */
@Composable
internal fun PluginTag(
    text: String,
    tone: PluginTagTone,
    small: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = colorsOf(tone)
    Text(
        text = text,
        style = if (small) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
        color = colors.content,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(colors.container)
            .border(1.dp, colors.border, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

// ---------- 已安装插件：plugin_type 十种取值，各自颜色（Console PluginTypeTag） ----------

internal fun installedPluginTypeTone(pluginType: String): PluginTagTone = when (pluginType.trim().lowercase()) {
    "tool" -> PluginTagTone.BLUE
    "provider" -> PluginTagTone.PURPLE
    "hook" -> PluginTagTone.ORANGE
    "command" -> PluginTagTone.CYAN
    "frontend" -> PluginTagTone.GREEN
    "app" -> PluginTagTone.GEEKBLUE
    "memory" -> PluginTagTone.PURPLE
    else -> PluginTagTone.NEUTRAL
}

@Composable
internal fun InstalledPluginTypeTag(pluginType: String) {
    val type = pluginType.trim().lowercase()
    val text = when (type) {
        "tool" -> stringResource(R.string.plugin_type_tool)
        "provider" -> stringResource(R.string.plugin_type_provider)
        "hook" -> stringResource(R.string.plugin_type_hook)
        "command" -> stringResource(R.string.plugin_type_command)
        "frontend" -> stringResource(R.string.plugin_type_frontend)
        "app" -> stringResource(R.string.plugin_type_app)
        "channel" -> stringResource(R.string.plugin_type_channel)
        "memory" -> stringResource(R.string.plugin_type_memory)
        "hub" -> stringResource(R.string.plugin_type_hub)
        else -> stringResource(R.string.plugin_type_general)
    }
    PluginTag(text = text, tone = installedPluginTypeTone(type))
}

// ---------- 官方插件：bundle 紫、其余一律蓝（Console OfficialPluginList.renderKindTag） ----------

internal fun officialPluginKindTone(kind: String): PluginTagTone =
    if (kind.trim().equals("bundle", ignoreCase = true)) PluginTagTone.PURPLE else PluginTagTone.BLUE

@Composable
internal fun OfficialPluginKindTag(kind: String) {
    val value = kind.trim()
    if (value.isEmpty()) return
    val text = when (value.lowercase()) {
        "bundle" -> stringResource(R.string.plugin_kind_bundle)
        "tool" -> stringResource(R.string.plugin_type_tool)
        "hub" -> stringResource(R.string.plugin_type_hub)
        "protocol" -> stringResource(R.string.plugin_kind_protocol)
        else -> value
    }
    PluginTag(text = text, tone = officialPluginKindTone(value), small = true)
}

// ---------- 插件市场：类别恒蓝；兼容版本绿/橙（Console MarketPluginList） ----------

internal fun marketPluginCategoryTone(): PluginTagTone = PluginTagTone.BLUE

@Composable
internal fun MarketPluginCategoryTag(category: String) {
    if (category.isBlank()) return
    PluginTag(text = category, tone = marketPluginCategoryTone(), small = true)
}

/** 返回 null 表示不显示兼容标签；版本缺失按兼容处理，与控制台一致。 */
internal fun pluginCompatTone(labels: List<String>, serverVersion: String?): PluginTagTone? {
    val cleaned = labels.map { it.trim() }.filter { it.isNotEmpty() }
    if (cleaned.isEmpty()) return null
    return if (compatWarning(cleaned, serverVersion)) PluginTagTone.ORANGE else PluginTagTone.GREEN
}

@Composable
internal fun PluginCompatTag(labels: List<String>, serverVersion: String?) {
    val cleaned = labels.map { it.trim() }.filter { it.isNotEmpty() }
    val tone = pluginCompatTone(cleaned, serverVersion) ?: return
    PluginTag(
        text = stringResource(R.string.extensions_plugin_compat_label, cleaned.joinToString(", ")),
        tone = tone,
        small = true,
    )
}
