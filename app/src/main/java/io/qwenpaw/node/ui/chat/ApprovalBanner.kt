package io.qwenpaw.node.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.ApprovalDto

/**
 * 审批卡片。
 *
 * 注意：审批是「阻塞式」的，服务端会一直等到超时或收到决定，
 * 所以这里必须把工具名、关键参数和风险摘要显示清楚。
 */
@Composable
fun ApprovalBanner(
    approval: ApprovalDto,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.approval_needed, approval.toolName),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            approvalBehaviorLabel(approval.approvalBehavior)?.let { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            val summary = approval.resultSummary ?: approval.reasoning
            if (!summary.isNullOrBlank()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            approval.toolParams?.let { params ->
                Text(
                    text = params.toString().take(300),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = onApprove) { Text(stringResource(R.string.approval_allow)) }
                OutlinedButton(onClick = onDeny) { Text(stringResource(R.string.approval_deny)) }
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** 审批范围短标签；`unknown` 与未声明的值不显示。 */
@Composable
private fun approvalBehaviorLabel(behavior: String?): String? = when (behavior) {
    "once" -> stringResource(R.string.approval_behavior_once)
    "session_rule" -> stringResource(R.string.approval_behavior_session_rule)
    "strict" -> stringResource(R.string.approval_behavior_strict)
    "session_app" -> stringResource(R.string.approval_behavior_session_app)
    else -> null
}
