package io.qwenpaw.node.ui.i18n

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import android.content.res.Resources
import java.util.Locale

/**
 * 非 Compose 代码取界面文案的入口。
 *
 * ViewModel 与 data 层没有可直接使用的 Context，统一从这里取资源。
 * Application 启动时安装；切换语言后 Activity 重建，重建入口会再安装一次，
 * 保证存活的 ViewModel 后续取到的是新语言。
 *
 * 安装的是 [AppLocale.wrap] 包装后的 Resources：语言包激活时，
 * getString/getQuantityString 会先查包，未命中回退简体中文。
 */
object Texts {

    @Volatile
    private var installed: Resources? = null

    /** 单测注入的替代实现，避免测试依赖 Android 资源。 */
    @Volatile
    private var override: ((Int, Array<out Any>) -> String)? = null

    @Volatile
    private var overrideQuantity: ((Int, Int, Array<out Any>) -> String)? = null

    /** 单测注入的语言，避免断言依赖运行环境默认 Locale。 */
    @Volatile
    private var overrideLocale: Locale? = null

    fun install(context: Context) {
        installed = AppLocale.wrap(context.applicationContext).resources
    }

    /** 当前生效语言的 Locale；用于日期等需要 locale 的格式化。 */
    val locale: Locale
        get() = overrideLocale ?: runCatching {
            installed?.configuration?.locales?.get(0)
        }.getOrNull() ?: Locale.SIMPLIFIED_CHINESE

    internal fun installLocale(locale: Locale) {
        overrideLocale = locale
    }

    /** 单测收尾时清除语言覆盖，避免影响同进程后续用例。 */
    internal fun clearLocaleOverride() {
        overrideLocale = null
    }

    internal fun installResolver(resolver: (Int, Array<out Any>) -> String) {
        override = resolver
    }

    internal fun installQuantityResolver(resolver: (Int, Int, Array<out Any>) -> String) {
        overrideQuantity = resolver
    }

    fun get(@StringRes id: Int, vararg args: Any): String {
        override?.let { return it(id, args) }
        val res = installed ?: error("Texts is not installed")
        return if (args.isEmpty()) res.getString(id) else res.getString(id, *args)
    }

    fun quantity(@PluralsRes id: Int, count: Int, vararg args: Any): String {
        overrideQuantity?.let { return it(id, count, args) }
        val res = installed ?: error("Texts is not installed")
        return if (args.isEmpty()) {
            res.getQuantityString(id, count)
        } else {
            res.getQuantityString(id, count, *args)
        }
    }
}
