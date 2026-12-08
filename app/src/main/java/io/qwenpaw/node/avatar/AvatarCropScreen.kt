package io.qwenpaw.node.avatar

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import io.qwenpaw.node.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 头像裁剪页。
 *
 * 取景框是居中的正方形；用户可以双指缩放、单指拖动，框外压 50% 黑。
 * 点「保存」时按取景框区域裁出正方形，缩到 500×500 后交给 `onSave`。
 */
@Composable
fun AvatarCropScreen(
    bitmap: Bitmap,
    onCancel: () -> Unit,
    onSave: (Bitmap) -> Unit,
) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    FrameCropScreen(
        image = image,
        mode = FrameCropMode.AVATAR,
        title = stringResource(R.string.avatar_crop_title),
        onCancel = onCancel,
        onConfirm = { result ->
            val rect = result.sourceRect
            if (rect != null) {
                val cropped = withContext(Dispatchers.Default) {
                    runCatching {
                        Bitmap.createBitmap(bitmap, rect[0], rect[1], rect[2], rect[3])
                    }.getOrNull()?.let { square ->
                        Bitmap.createScaledBitmap(
                            square,
                            AvatarStore.OUTPUT_SIZE,
                            AvatarStore.OUTPUT_SIZE,
                            true,
                        )
                    }
                }
                if (cropped != null) onSave(cropped)
            }
        },
    )
}