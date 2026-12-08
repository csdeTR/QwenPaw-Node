package io.qwenpaw.node.avatar

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@PreviewTest
@Preview(name = "Frame crop avatar 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun FrameCropAvatarPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        FrameCropScreen(
            image = ImageBitmap.imageResource(R.drawable.agent_default),
            mode = FrameCropMode.AVATAR,
            title = stringResource(R.string.avatar_crop_title),
            onCancel = {},
            onConfirm = {},
        )
    }
}

@PreviewTest
@Preview(name = "Frame crop background 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun FrameCropBackgroundPreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        FrameCropScreen(
            image = ImageBitmap.imageResource(R.drawable.agent_default),
            mode = FrameCropMode.BACKGROUND,
            title = stringResource(R.string.agent_profile_background_crop_title),
            initialFrame = AgentBackgroundFrame(0.4f, 0.6f, 1.6f),
            onCancel = {},
            onConfirm = {},
        )
    }
}