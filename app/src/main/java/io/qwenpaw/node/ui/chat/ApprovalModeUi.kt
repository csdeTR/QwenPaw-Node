package io.qwenpaw.node.ui.chat

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import io.qwenpaw.node.ui.theme.QwenIcons

/** 审批档位的图形与颜色，聊天输入条、审批弹窗与运行配置共用同一份。 */
internal data class ApprovalVisual(
    val icon: ImageVector,
    val tint: Color,
)

internal fun approvalVisual(code: String?): ApprovalVisual = when (code?.uppercase()) {
    "STRICT" -> ApprovalVisual(QwenIcons.ban, Color(0xFFE5484D))
    "SMART" -> ApprovalVisual(QwenIcons.alertTriangle, Color(0xFFFAAD14))
    "JEV" -> ApprovalVisual(QwenIcons.alertTriangle, Color(0xFF722ED1))
    "OFF" -> ApprovalVisual(QwenIcons.shieldCheck, Color(0xFF52C41A))
    else -> ApprovalVisual(QwenIcons.shield, Color(0xFFFF7F16))
}
