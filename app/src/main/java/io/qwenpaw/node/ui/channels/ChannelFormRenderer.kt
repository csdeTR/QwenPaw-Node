package io.qwenpaw.node.ui.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.channel.ChannelField
import io.qwenpaw.node.data.channel.ChannelFormAlert
import io.qwenpaw.node.data.channel.ChannelFormAlertLevel
import io.qwenpaw.node.data.channel.ChannelFormControl
import io.qwenpaw.node.data.channel.ChannelFormFieldSpec
import io.qwenpaw.node.data.channel.ChannelFormGroupSpec
import io.qwenpaw.node.data.channel.ChannelFieldType
import io.qwenpaw.node.data.channel.channelFieldLabelRes
import io.qwenpaw.node.ui.design.QwenGroupCard
import io.qwenpaw.node.ui.theme.QwenIcons

/** 频道配置页顶部的 info / warning 提示卡，对应 console 的 Alert。 */
@Composable
internal fun ChannelFormAlertCard(alert: ChannelFormAlert) {
    val warning = alert.level == ChannelFormAlertLevel.WARNING
    val background = if (warning) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val foreground = if (warning) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = if (warning) QwenIcons.alertTriangle else QwenIcons.info,
            contentDescription = null,
            tint = foreground,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(16.dp),
        )
        Text(
            text = stringResource(alert.textRes),
            style = MaterialTheme.typography.bodySmall,
            color = foreground,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/** 服务端运行状态卡：文案照抄 console，诊断原文作为第二行。 */
@Composable
internal fun ChannelAvailabilityCard(availability: String, diagnostic: String?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = QwenIcons.info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(16.dp),
        )
        Column(modifier = Modifier.padding(start = 8.dp)) {
            Text(
                text = availabilityText(availability),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            if (!diagnostic.isNullOrBlank()) {
                Text(
                    text = diagnostic,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

/** console 只为 missing_code 提供译文，其余状态保留协议值的可读写法。 */
@Composable
internal fun availabilityText(value: String): String = when (value) {
    "missing_code" -> stringResource(R.string.channels_runtime_missing_code)
    else -> value.replace('_', ' ')
}

/** 一个可折叠的频道配置组。 */
@Composable
internal fun ChannelFormGroupCard(
    group: ChannelFormGroupSpec,
    fieldsByName: Map<String, ChannelField>,
    state: ChannelConfigUiState,
    expanded: Boolean,
    onToggle: () -> Unit,
    onSetText: (String, String) -> Unit,
    onSetSwitch: (String, Boolean) -> Unit,
    onBeginSecret: (String) -> Unit,
    onSetSecret: (String, String) -> Unit,
    onClearSecret: (String) -> Unit,
    onCancelSecret: (String) -> Unit,
    onPickSelect: (ChannelField, List<String>) -> Unit,
) {
    val visible = group.fields.mapNotNull { spec ->
        if (spec.visibleWhen?.invoke(state.values) == false) return@mapNotNull null
        resolveChannelField(spec, fieldsByName)?.let { spec to it }
    }
    if (visible.isEmpty()) return
    QwenGroupCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(group.titleRes),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (expanded) QwenIcons.chevronUp else QwenIcons.chevronDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        if (expanded) {
            Column(
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                visible.forEach { (spec, field) ->
                    ChannelFormFieldRow(
                        spec = spec,
                        field = field,
                        state = state,
                        onSetText = onSetText,
                        onSetSwitch = onSetSwitch,
                        onBeginSecret = onBeginSecret,
                        onSetSecret = onSetSecret,
                        onClearSecret = onClearSecret,
                        onCancelSecret = onCancelSecret,
                        onPickSelect = onPickSelect,
                    )
                }
            }
        }
    }
}

/** schema 没有的 console 字段在目录里补类型，避免整行消失。 */
internal fun resolveChannelField(
    spec: ChannelFormFieldSpec,
    fieldsByName: Map<String, ChannelField>,
): ChannelField? = fieldsByName[spec.name] ?: spec.syntheticType?.let { type ->
    ChannelField(
        name = spec.name,
        label = spec.name,
        labelRes = channelFieldLabelRes(spec.name),
        type = type,
        options = spec.options,
    )
}

/** 单个字段：把目录里的控件覆盖应用到 schema 字段上。 */
@Composable
internal fun ChannelFormFieldRow(
    spec: ChannelFormFieldSpec,
    field: ChannelField,
    state: ChannelConfigUiState,
    onSetText: (String, String) -> Unit,
    onSetSwitch: (String, Boolean) -> Unit,
    onBeginSecret: (String) -> Unit,
    onSetSecret: (String, String) -> Unit,
    onClearSecret: (String) -> Unit,
    onCancelSecret: (String) -> Unit,
    onPickSelect: (ChannelField, List<String>) -> Unit,
) {
    val options = if (spec.control == ChannelFormControl.SELECT) spec.options else field.options
    FieldRow(
        field = field,
        state = state,
        onSetText = onSetText,
        onSetSwitch = onSetSwitch,
        onBeginSecret = onBeginSecret,
        onSetSecret = onSetSecret,
        onClearSecret = onClearSecret,
        onCancelSecret = onCancelSecret,
        onPickSelect = { onPickSelect(field, options) },
        spec = spec,
    )
}
