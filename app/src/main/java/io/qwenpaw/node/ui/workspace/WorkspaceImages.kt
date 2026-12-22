package io.qwenpaw.node.ui.workspace

import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * 按最长边 [maxEdge] 采样解码。
 *
 * 先只读尺寸再决定 `inSampleSize`，避免一张 8000 px 的照片直接占满堆内存。
 * 解码失败返回 null，由界面提示「可下载后查看」。
 */
internal fun decodeWorkspaceImage(bytes: ByteArray, maxEdge: Int = 1600): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (bounds.outWidth / sample > maxEdge || bounds.outHeight / sample > maxEdge) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}
