package io.qwenpaw.node.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AppLocaleWrapTest {

    private fun app() = RuntimeEnvironment.getApplication()

    private fun cancelId(): Int {
        val app = app()
        return app.resources.getIdentifier("action_cancel", "string", app.packageName)
    }

    @Test
    fun `简体中文偏好不叠加语言包`() {
        val app = app()
        AppLocale.write(AppLocale.prefs(app), AppLocale.DEFAULT_TAG)
        val wrapped = AppLocale.wrap(app)
        assertEquals("取消", wrapped.resources.getString(cancelId()))
    }

    @Test
    fun `偏好指向不存在的包时回退简体中文文案`() {
        val app = app()
        AppLocale.write(AppLocale.prefs(app), "ja")
        val wrapped = AppLocale.wrap(app)
        // Robolectric 不还原 createConfigurationContext 的 locale 配置，这里只断言文案回退。
        assertEquals("取消", wrapped.resources.getString(cancelId()))
    }

    @Test
    fun `内置英语包激活后命中包内文案`() {
        val app = app()
        AppLocale.write(AppLocale.prefs(app), "en")
        val wrapped = AppLocale.wrap(app)
        // 英语包已覆盖全部可翻译键：命中说明 Resources 拦截在真实资源上生效。
        assertEquals("Cancel", wrapped.resources.getString(cancelId()))
    }

    @Test
    fun `wrap 对同一偏好是幂等的`() {
        val app = app()
        AppLocale.write(AppLocale.prefs(app), "en")
        val once = AppLocale.wrap(app)
        val twice = AppLocale.wrap(once)
        assertEquals(once.resources.getString(cancelId()), twice.resources.getString(cancelId()))
    }

    @Test
    fun `老用户迁移判据保持`() {
        assertEquals(true, AppLocale.shouldMigrateToChinese(null, hasSavedInstances = true))
        assertEquals(false, AppLocale.shouldMigrateToChinese(null, hasSavedInstances = false))
        assertEquals(false, AppLocale.shouldMigrateToChinese("zh-CN", hasSavedInstances = true))
    }

    @Test
    fun `Texts 安装后跟随当前语言`() {
        val app = app()
        AppLocale.write(AppLocale.prefs(app), "en")
        Texts.install(app)
        assertEquals("Cancel", Texts.get(io.qwenpaw.node.R.string.action_cancel))
    }
}
