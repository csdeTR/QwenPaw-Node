package io.qwenpaw.node.preview

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.mutableStateListOf
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** 预览容器内的点击日志。只记录，不发请求、不写持久化。 */
class PreviewLog(private val context: Context) {
    val events = mutableStateListOf<String>()
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss")

    fun event(message: String) {
        events.add("${LocalTime.now().format(timeFormat)}  $message")
        if (events.size > 100) events.removeAt(0)
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}
