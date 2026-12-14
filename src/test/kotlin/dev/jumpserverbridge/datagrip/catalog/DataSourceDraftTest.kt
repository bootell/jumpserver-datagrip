package dev.jumpserverbridge.datagrip.catalog

import com.intellij.database.dataSource.LocalDataSource
import com.intellij.database.psi.DbDataSource
import com.intellij.database.view.ui.DatabaseConfigEditor
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.lang.reflect.Proxy

class DataSourceDraftTest {
    private val draft = LocalDataSource()

    @Test fun cancellationLeavesTheDraftWithTheNativeEditorOnly() {
        val received = mutableListOf<Any>()
        val editor = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(DatabaseConfigEditor::class.java)) { _, method, args ->
            assertEquals("onCreated", method.name)
            assertNull(args[1])
            received.add(args[0])
            null
        } as DatabaseConfigEditor

        val saved = showDataSourceDraft(draft) { setUp ->
            setUp(editor)
            emptyList()
        }

        assertSame(draft, received.single())
        assertNull(saved)
    }

    @Test fun onlyTheSavedDraftIsSelectedEvenWhenOtherSourcesAreCreated() {
        val other = savedSource("another-id")
        val saved = savedSource(draft.uniqueId)
        assertSame(saved, showDataSourceDraft(draft) { listOf(other, saved) })
        assertNull(showDataSourceDraft(draft) { listOf(other) })
    }

    private fun savedSource(id: String) = Proxy.newProxyInstance(
        javaClass.classLoader, arrayOf(DbDataSource::class.java)
    ) { _, method, _ ->
        assertEquals("getUniqueId", method.name)
        id
    } as DbDataSource
}
