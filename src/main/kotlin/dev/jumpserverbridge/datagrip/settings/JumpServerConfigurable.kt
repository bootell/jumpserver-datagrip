package dev.jumpserverbridge.datagrip.settings

import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.options.ConfigurationException
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.openapi.ui.Messages
import dev.jumpserverbridge.datagrip.JumpServerBundle.message
import dev.jumpserverbridge.datagrip.core.ApiFailure
import dev.jumpserverbridge.datagrip.core.FailureKind
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.Insets
import java.util.concurrent.CompletableFuture
import javax.swing.*

class JumpServerConfigurable(
    private val settings: SettingsRepository = JumpServerRuntime.getInstance().settings,
    private val controller: SettingsController = JumpServerRuntime.getInstance().controller,
    private val confirmRemoval: (JComponent) -> Boolean = { owner ->
        Messages.showDialog(owner,
            message("settings.remove.confirm"),
            message("settings.remove.title"), arrayOf(message("settings.remove.action"), message("button.cancel")), 1, Messages.getWarningIcon()) == 0
    }
) : SearchableConfigurable {
    private val address = JTextField(36)
    private val keyId = JTextField(36)
    private val secret = JPasswordField(36)
    private val orgId = JTextField(36)
    private val remove = JButton()
    private val verify = JButton(message("settings.verify"))
    private val advanced = JToggleButton().apply { accessibleContext.accessibleName = message("settings.advanced") }
    private val advancedContent = JPanel(GridBagLayout())
    private val status = note(" ").apply { accessibleContext.accessibleName = message("settings.status") }
    private var panel: JPanel? = null
    private var disposed = false
    private var busy = false
    private var removalPending = false

    init {
        verify.addActionListener { if (!busy && !removalPending) startVerification() }
        advanced.addActionListener { updateAdvanced() }
        remove.addActionListener {
            if (!busy && (removalPending || confirmRemoval(panel ?: remove))) {
                removalPending = !removalPending
                updateControls()
                status.text = if (removalPending) message("settings.remove.pending") else message("settings.remove.cancelled")
            }
        }
    }

    override fun getId() = "jumpserver.database.auth"
    override fun getDisplayName() = "JumpServer"
    override fun createComponent(): JComponent {
        disposed = false
        val content = JPanel(GridBagLayout())
        val form = JPanel(GridBagLayout())
        address.toolTipText = message("settings.address.hint")
        secret.toolTipText = message("settings.secret.hint")
        orgId.toolTipText = message("settings.organization.hint")
        var row = 0
        fun add(label: String, field: JComponent) {
            val text = JLabel(label).apply { labelFor = field }
            field.accessibleContext.accessibleName = label
            form.add(text, GridBagConstraints().apply { gridx = 0; gridy = row; anchor = GridBagConstraints.WEST; insets = Insets(4, 4, 4, 10) })
            form.add(field, GridBagConstraints().apply { gridx = 1; gridy = row++; weightx = 1.0; fill = GridBagConstraints.HORIZONTAL; insets = Insets(4, 4, 4, 4) })
        }
        fun fullWidth(component: JComponent, fill: Int = GridBagConstraints.HORIZONTAL) {
            form.add(component, GridBagConstraints().apply { gridx = 0; gridy = row++; gridwidth = 2; weightx = 1.0; this.fill = fill; anchor = GridBagConstraints.WEST; insets = Insets(6, 4, 4, 4) })
        }
        add(message("settings.address"), address)
        add(message("settings.key.id"), keyId)
        add(message("settings.secret"), secret)
        fullWidth(note(message("settings.secret.help")))
        fullWidth(verify, GridBagConstraints.NONE)
        fullWidth(status)
        fullWidth(advanced, GridBagConstraints.NONE)
        advancedContent.removeAll()
        advancedContent.border = BorderFactory.createEmptyBorder(0, 12, 0, 0)
        val orgLabel = JLabel(message("settings.organization")).apply { labelFor = orgId }
        orgId.accessibleContext.accessibleName = orgLabel.text
        advancedContent.add(orgLabel, GridBagConstraints().apply { gridx = 0; gridy = 0; anchor = GridBagConstraints.WEST; insets = Insets(4, 0, 4, 10) })
        advancedContent.add(orgId, GridBagConstraints().apply { gridx = 1; gridy = 0; weightx = 1.0; fill = GridBagConstraints.HORIZONTAL })
        advancedContent.add(note(message("settings.organization.help")), GridBagConstraints().apply { gridx = 0; gridy = 1; gridwidth = 2; weightx = 1.0; fill = GridBagConstraints.HORIZONTAL; insets = Insets(4, 0, 8, 0) })
        advancedContent.add(remove, GridBagConstraints().apply { gridx = 0; gridy = 2; gridwidth = 2; anchor = GridBagConstraints.WEST })
        fullWidth(advancedContent)
        // Keep the form at its natural width instead of stretching it across Settings.
        content.add(form, GridBagConstraints().apply { gridx = 0; gridy = 0; weightx = 1.0; weighty = 1.0; anchor = GridBagConstraints.NORTHWEST })
        panel = content
        reset()
        return content
    }

    override fun isModified(): Boolean {
        val password = secret.password
        return try { values() != settings.read() || password.isNotEmpty() || removalPending }
        finally { password.fill('\u0000') }
    }

    override fun apply() {
        if (busy) throw ConfigurationException(message("settings.wait"))
        draft().use { pending ->
            try { controller.validateDraft(pending) }
            catch (_: ApiFailure) { throw ConfigurationException(message("settings.invalid")) }
            setBusy(true)
            val feedback = if (removalPending) message("settings.removed") else message("settings.saved")
            complete(controller.submit(pending), feedback) { reset() }
        }
    }

    override fun reset() {
        val saved = settings.read()
        address.text = saved.baseUrl; keyId.text = saved.keyId; orgId.text = saved.orgId
        secret.text = ""; removalPending = false
        advanced.isSelected = saved.orgId.isNotBlank()
        updateAdvanced()
        updateControls()
        status.text = message("settings.secret.storage")
    }

    override fun disposeUIResources() {
        disposed = true
        secret.text = ""
        removalPending = false
        panel = null
    }

    private fun values() = SettingsValues(address.text, keyId.text, orgId.text)
    private fun draft(): SettingsDraft {
        val password = secret.password
        return try { SettingsDraft(values(), when {
            removalPending -> SecretEdit.Remove
            password.isNotEmpty() -> SecretEdit.Replace(password)
            else -> SecretEdit.Keep
        }) } finally { password.fill('\u0000') }
    }
    private fun startVerification() {
        draft().use { pending ->
            setBusy(true)
            complete(controller.verify(pending), message("settings.verified"))
        }
    }
    private fun setBusy(value: Boolean) {
        busy = value
        updateControls()
        if (value) status.text = message("settings.processing")
    }
    private fun updateControls() {
        listOf(address, keyId, orgId, remove, advanced).forEach { it.isEnabled = !busy }
        secret.isEnabled = !busy && !removalPending
        verify.isEnabled = !busy && !removalPending
        remove.text = if (removalPending) message("settings.remove.cancel") else message("settings.remove")
    }
    private fun updateAdvanced() {
        advanced.text = (if (advanced.isSelected) "▾ " else "▸ ") + message("settings.advanced")
        advancedContent.isVisible = advanced.isSelected
        panel?.revalidate()
        panel?.repaint()
    }
    private fun complete(operation: CompletableFuture<Unit>, success: String, onSuccess: () -> Unit = {}) {
        operation.whenComplete { _, error -> SwingUtilities.invokeLater {
            val failure = generateSequence(error) { it.cause }.filterIsInstance<ApiFailure>().firstOrNull()
            val feedback = if (error == null) success else failure?.let { localizedFailure(it) } ?: message("settings.failed")
            if (!disposed) {
                setBusy(false)
                if (error == null) onSuccess()
                status.text = feedback
            }
            if (error != null && disposed) NotificationGroupManager.getInstance().getNotificationGroup("JumpServer Database Auth")
                .createNotification(message("settings.title"), feedback, NotificationType.ERROR).notify(null)
        } }
    }

    private fun localizedFailure(failure: ApiFailure): String =
        if (failure.kind == FailureKind.INVALID_CONFIGURATION) message("settings.invalid")
        else failure.message.orEmpty()

    private fun note(text: String) = JTextArea(text, 2, 34).apply {
        isEditable = false
        isFocusable = false
        isOpaque = false
        lineWrap = true
        wrapStyleWord = true
        font = UIManager.getFont("Label.font")
        foreground = UIManager.getColor("Label.foreground")
    }
}
