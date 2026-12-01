package io.qwenpaw.node.data.languagepack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/**
 * 内置英语包的构建门禁。
 *
 * 英语包同时是「键清单」：语言页用它的键集作覆盖率分母，因此必须覆盖
 * `values/` 的全部可翻译资源，且占位符与简体中文一一对应。
 */
@RunWith(RobolectricTestRunner::class)
class BundledEnglishPackTest {

    private data class Baseline(
        val strings: Map<String, String>,
        val plurals: Map<String, String>,
    )

    private fun baseline(): Baseline {
        val dir = File("src/main/res/values")
        assertTrue("values 目录不存在：${dir.absolutePath}", dir.isDirectory)
        val strings = LinkedHashMap<String, String>()
        val plurals = LinkedHashMap<String, String>()
        dir.listFiles { f -> f.name.endsWith(".xml") }?.sortedBy { it.name }?.forEach { file ->
            val text = file.readText()
            Regex("<string\\b([^>]*)>([\\s\\S]*?)</string>").findAll(text).forEach { match ->
                if (match.groupValues[1].contains("translatable=\"false\"")) return@forEach
                val name = Regex("name\\s*=\\s*\"([^\"]+)\"").find(match.groupValues[1])
                    ?.groupValues?.get(1) ?: return@forEach
                strings[name] = match.groupValues[2].replace(Regex("\\s+"), " ").trim()
            }
            Regex("<plurals\\b([^>]*)>([\\s\\S]*?)</plurals>").findAll(text).forEach { match ->
                val name = Regex("name\\s*=\\s*\"([^\"]+)\"").find(match.groupValues[1])
                    ?.groupValues?.get(1) ?: return@forEach
                val item = Regex("<item\\b[^>]*>([\\s\\S]*?)</item>").find(match.groupValues[2])
                plurals[name] = item?.groupValues?.get(1)?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
            }
        }
        return Baseline(strings, plurals)
    }

    private fun pack(): LanguagePackDto {
        val store = LanguagePackStore.of(RuntimeEnvironment.getApplication())
        val loaded = store.load("en")
        assertNotNull("assets/language-packs/en.json 缺失或无法解析", loaded)
        return loaded!!
    }

    @Test
    fun `英语包覆盖全部可翻译键`() {
        val base = baseline()
        val en = pack()
        val missing = base.strings.keys.filter { en.strings[it].isNullOrBlank() }
        assertEquals("英语包缺少词条：${missing.take(20)}", emptyList<String>(), missing)
        val missingPlurals = base.plurals.keys.filter { en.plurals[it]?.get("other").isNullOrBlank() }
        assertEquals("英语包缺少数词条：${missingPlurals.take(20)}", emptyList<String>(), missingPlurals)
    }

    @Test
    fun `英语包没有多余的键`() {
        val base = baseline()
        val en = pack()
        val extra = (en.strings.keys - base.strings.keys).take(20)
        val extraPlurals = (en.plurals.keys - base.plurals.keys).take(20)
        assertEquals("多余词条：$extra", emptyList<String>(), extra)
        assertEquals("多余数词条：$extraPlurals", emptyList<String>(), extraPlurals)
    }

    @Test
    fun `占位符与简体中文一一对应`() {
        val base = baseline()
        val en = pack()
        val mismatches = mutableListOf<String>()
        base.strings.forEach { (key, zh) ->
            val translation = en.strings[key] ?: return@forEach
            if (PackValidator.placeholderMismatch(zh, translation)) mismatches += key
        }
        base.plurals.forEach { (key, zh) ->
            val forms = en.plurals[key] ?: return@forEach
            forms.forEach { (form, text) ->
                if (PackValidator.placeholderMismatch(zh, text)) mismatches += "pl:$key.$form"
            }
        }
        assertEquals("占位符不一致：${mismatches.take(20)}", emptyList<String>(), mismatches)
    }

    @Test
    fun `英语数词条提供 one 与 other`() {
        val en = pack()
        val missingOne = en.plurals.filterValues { !it.containsKey("one") }.keys.take(20)
        assertEquals("缺少 one：$missingOne", emptyList<String>(), missingOne)
    }
}
