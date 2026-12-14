package dev.jumpserverbridge.datagrip

import com.intellij.DynamicBundle
import dev.jumpserverbridge.datagrip.JumpServerBundle.message
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.Locale
import java.util.Properties

class JumpServerBundleTest {
    private fun translations(suffix: String) = Properties().apply {
        val path = BUNDLE.replace('.', '/') + suffix + ".properties"
        requireNotNull(JumpServerBundle::class.java.classLoader.getResourceAsStream(path))
            .bufferedReader(Charsets.UTF_8).use { load(it) }
    }

    @Test fun resourcesMatchWithoutRelyingOnFallback() {
        val english = translations("")
        val chinese = translations("_zh")
        assertEquals(english.keys, chinese.keys)
        val placeholder = Regex("""\{\d+}""")
        for (key in english.stringPropertyNames()) {
            val values = listOf(english.getProperty(key), chinese.getProperty(key))
            assertTrue(values.all { it.isNotBlank() }, key)
            val arguments = values.map { text -> placeholder.findAll(text).map { it.value }.sorted().toList() }
            assertEquals(arguments.first(), arguments.last(), key)
        }
    }

    @Test fun actionAndFieldsFollowIdeLocaleWithEnglishFallback() {
        fun bundle(locale: Locale) = DynamicBundle.getResourceBundle(javaClass.classLoader, BUNDLE, locale)
        val action = "action.dev.jumpserverbridge.AddDataSource.text"
        val zh = bundle(Locale.SIMPLIFIED_CHINESE)
        assertEquals("从 JumpServer 添加连接…", zh.getString(action))
        assertEquals("授权账号", zh.getString("auth.account"))
        assertTrue(zh.getString("plugin.dev.jumpserverbridge.auth.description").contains("临时凭据"))
        for (locale in listOf(Locale.US, Locale.JAPAN)) {
            assertEquals("Add Connection from JumpServer…", bundle(locale).getString(action))
            assertEquals("Authorized account", bundle(locale).getString("auth.account"))
        }
    }

    @Test fun formattedMessagesPreserveNamesAndCounts() {
        val name = "demo's {1} @ 测试"
        assertTrue(message("connection.exists", name).contains(name))
        assertTrue(message("catalog.loaded", 12).contains("12"))
    }
}
