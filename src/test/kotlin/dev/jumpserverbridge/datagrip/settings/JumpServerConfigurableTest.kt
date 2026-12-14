package dev.jumpserverbridge.datagrip.settings

import com.intellij.openapi.options.ConfigurationException
import dev.jumpserverbridge.datagrip.JumpServerBundle.message
import dev.jumpserverbridge.datagrip.core.HttpResponse
import dev.jumpserverbridge.datagrip.core.HttpTransport
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.awt.Container
import java.util.ArrayDeque
import java.util.concurrent.Executor
import javax.swing.*

class JumpServerConfigurableTest {
    private val initial = SettingsValues("https://gateway.test", "fixture-key", "")
    private val settings = object : SettingsRepository {
        private var saved = initial
        override fun read() = saved
        override fun write(values: SettingsValues) { saved = values }
    }
    private val secrets = object : SecretStore {
        private var saved: CharArray? = "fixture-secret".toCharArray()
        override fun load() = saved?.copyOf()
        override fun replace(secret: CharArray) { saved?.fill('\u0000'); saved = secret.copyOf() }
        override fun remove() { saved?.fill('\u0000'); saved = null }
    }
    private val work = ArrayDeque<Runnable>()
    private var confirmRemoval = false
    private var apiStatus = 200
    private val controller = SettingsController(settings, secrets, Executor { work.addLast(it) }) {
        HttpTransport { _, _, _, _ -> HttpResponse(apiStatus, if (apiStatus == 200) "[]".toByteArray() else "private-response-body".toByteArray()) }
    }
    private val configurable = JumpServerConfigurable(settings, controller) { confirmRemoval }
    private lateinit var component: Container

    private fun onEdt(action: () -> Unit) = SwingUtilities.invokeAndWait(action)
    private fun all(parent: Container): List<JComponent> = parent.components.filterIsInstance<JComponent>().flatMap { listOf(it) + all(it) }
    private inline fun <reified T> field(key: String): T = all(component)
        .filterIsInstance<T>().first { (it as JComponent).accessibleContext.accessibleName == message(key) }
    private fun drain() {
        while (work.isNotEmpty()) work.removeFirst().run()
        onEdt { }
    }
    private fun create() = onEdt { component = configurable.createComponent() }

    private fun layoutTree(parent: Container) {
        parent.doLayout()
        parent.components.filterIsInstance<Container>().forEach { layoutTree(it) }
    }

    @Test fun wideSettingsWindowDoesNotStretchTheInputsOrVerificationButton() {
        create()
        onEdt {
            component.setSize(1400, 800)
            layoutTree(component)
            val address = field<JTextField>("settings.address")
            val verify = field<JButton>("settings.verify")
            assertTrue(address.width <= address.preferredSize.width + 8, "The address field must not stretch across a wide settings window")
            assertTrue(verify.width <= verify.preferredSize.width + 8, "The verify button should keep its natural width")
            configurable.disposeUIResources()
        }
    }

    @Test fun savedSecretCannotBeReusedWhenIdentityChanges() {
        create()
        onEdt {
            field<JTextField>("settings.address").text = "  https://gateway.test/  "
            field<JPasswordField>("settings.secret").text = "fixture-replacement"
            configurable.apply()
        }
        drain()
        onEdt {
            assertEquals(0, field<JPasswordField>("settings.secret").password.size)
            assertEquals("https://gateway.test", field<JTextField>("settings.address").text)
            assertFalse(configurable.isModified)
            field<JTextField>("settings.address").text = "https://other.test"
            assertThrows(ConfigurationException::class.java) { configurable.apply() }
            assertTrue(work.isEmpty())
            configurable.disposeUIResources()
        }
        assertEquals(initial, settings.read())
        assertArrayEquals("fixture-replacement".toCharArray(), secrets.load())
    }

    @Test fun confirmedRemovalWaitsForApplyAndThenClearsOnlyTheLocalSecret() {
        create()
        confirmRemoval = true
        onEdt {
            field<JToggleButton>("settings.advanced").doClick()
            field<JButton>("settings.remove").doClick()
            assertTrue(configurable.isModified)
            assertFalse(field<JPasswordField>("settings.secret").isEnabled)
            assertFalse(field<JButton>("settings.verify").isEnabled)
        }
        assertArrayEquals("fixture-secret".toCharArray(), secrets.load())
        assertTrue(work.isEmpty())
        onEdt {
            configurable.apply()
        }
        drain()
        onEdt {
            assertEquals(0, field<JPasswordField>("settings.secret").password.size)
            assertTrue(field<JPasswordField>("settings.secret").isEnabled)
            assertNotNull(field<JButton>("settings.remove"))
            assertFalse(configurable.isModified)
            assertEquals(message("settings.removed"), field<JTextArea>("settings.status").text)
            configurable.disposeUIResources()
        }
        assertNull(secrets.load())
    }

    @Test fun verificationKeepsTheUnsavedSecretDraft() {
        create()
        onEdt {
            field<JPasswordField>("settings.secret").text = "fixture-unsaved"
            field<JButton>("settings.verify").doClick()
        }
        drain()
        onEdt {
            assertArrayEquals("fixture-unsaved".toCharArray(), field<JPasswordField>("settings.secret").password)
            assertTrue(configurable.isModified)
            configurable.disposeUIResources()
        }
        assertArrayEquals("fixture-secret".toCharArray(), secrets.load())
    }

    @Test fun leavingSecretBlankPreservesTheSavedSecret() {
        create()
        onEdt { configurable.apply() }
        drain()
        assertArrayEquals("fixture-secret".toCharArray(), secrets.load())
        onEdt { assertFalse(configurable.isModified); configurable.disposeUIResources() }
    }

    @Test fun rejectingTheClearConfirmationKeepsTheUnsavedAndSavedSecrets() {
        create()
        onEdt {
            field<JPasswordField>("settings.secret").text = "fixture-unsaved"
            field<JToggleButton>("settings.advanced").doClick()
            field<JButton>("settings.remove").doClick()
            assertArrayEquals("fixture-unsaved".toCharArray(), field<JPasswordField>("settings.secret").password)
            assertTrue(field<JPasswordField>("settings.secret").isEnabled)
            assertTrue(work.isEmpty())
            configurable.disposeUIResources()
        }
        assertArrayEquals("fixture-secret".toCharArray(), secrets.load())
    }

    @Test fun pendingClearCanBeCancelledAndClosingSettingsNeverAppliesIt() {
        create()
        confirmRemoval = true
        onEdt {
            field<JToggleButton>("settings.advanced").doClick()
            field<JButton>("settings.remove").doClick()
            field<JButton>("settings.remove.cancel").doClick()
            assertFalse(configurable.isModified)
            assertTrue(field<JPasswordField>("settings.secret").isEnabled)
            field<JButton>("settings.remove").doClick()
            configurable.disposeUIResources()
        }
        assertTrue(work.isEmpty())
        assertArrayEquals("fixture-secret".toCharArray(), secrets.load())
    }

    @Test fun cancellingPendingClearPreservesTheUnsavedSecretDraft() {
        create()
        confirmRemoval = true
        onEdt {
            field<JPasswordField>("settings.secret").text = "fixture-unsaved"
            field<JToggleButton>("settings.advanced").doClick()
            field<JButton>("settings.remove").doClick()
            field<JButton>("settings.remove.cancel").doClick()
            assertArrayEquals("fixture-unsaved".toCharArray(), field<JPasswordField>("settings.secret").password)
            assertTrue(configurable.isModified)
            configurable.disposeUIResources()
        }
        assertTrue(work.isEmpty())
        assertArrayEquals("fixture-secret".toCharArray(), secrets.load())
    }

    @Test fun organizationAndClearActionAreHiddenUntilAdvancedSettingsIsExpanded() {
        create()
        fun visibleInPanel(control: JComponent) = generateSequence<Container>(control) { it.parent }.all { it.isVisible }
        onEdt {
            assertFalse(visibleInPanel(field<JTextField>("settings.organization")))
            assertFalse(visibleInPanel(field<JButton>("settings.remove")))
            field<JToggleButton>("settings.advanced").doClick()
            assertTrue(visibleInPanel(field<JTextField>("settings.organization")))
            assertTrue(visibleInPanel(field<JButton>("settings.remove")))
            configurable.disposeUIResources()
        }
    }

    @Test fun inputsStayInsideThePageWhenTheSettingsWindowIsNarrow() {
        create()
        onEdt {
            component.setSize(400, 800)
            layoutTree(component)
            val address = field<JTextField>("settings.address")
            val point = SwingUtilities.convertPoint(address.parent, address.x, address.y, component)
            assertTrue(address.width > 0)
            assertTrue(point.x >= 0 && point.x + address.width <= component.width)
            configurable.disposeUIResources()
        }
    }

    @Test fun failedVerificationUsesLocalizedFeedbackWithoutTheRawResponse() {
        create()
        apiStatus = 403
        onEdt { field<JButton>("settings.verify").doClick() }
        drain()
        onEdt {
            val text = field<JTextArea>("settings.status").text
            assertTrue(text.contains(message("error.forbidden")))
            assertTrue(text.contains("403"))
            assertFalse(text.contains("private-response-body"))
            configurable.disposeUIResources()
        }
    }
}
