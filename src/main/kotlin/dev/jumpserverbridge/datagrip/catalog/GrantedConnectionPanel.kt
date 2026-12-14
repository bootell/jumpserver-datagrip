package dev.jumpserverbridge.datagrip.catalog

import dev.jumpserverbridge.datagrip.JumpServerBundle.message
import dev.jumpserverbridge.datagrip.core.*
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Dimension
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor
import javax.swing.*

class GrantedConnectionPanel(
    private val catalog: ConnectionCatalog,
    private val executor: Executor,
    private val onSelectionChanged: () -> Unit
) : JPanel(BorderLayout(0, 10)) {
    private val search = JTextField().apply {
        accessibleContext.accessibleName = message("catalog.search")
        toolTipText = message("catalog.search.hint")
    }
    private val refresh = JButton(message("catalog.refresh"))
    private val assets = JList<GrantedAsset>(DefaultListModel()).apply {
        accessibleContext.accessibleName = message("catalog.assets")
        selectionMode = ListSelectionModel.SINGLE_SELECTION
        cellRenderer = renderer { value ->
            val asset = value as GrantedAsset
            // A short ID distinguishes duplicate names; users never need to enter it.
            "${asset.name.ifBlank { message("catalog.unnamed") }}  ·  MySQL  ·  ${asset.id.toString().takeLast(8)}"
        }
    }
    private val accounts = JComboBox<GrantedAccount>().apply {
        accessibleContext.accessibleName = message("catalog.accounts")
        renderer = renderer { value ->
            val account = value as GrantedAccount
            if (account.name.isBlank() || account.name == account.alias) account.alias else "${account.name} (${account.alias})"
        }
    }
    private val status = JTextArea(2, 0).apply {
        accessibleContext.accessibleName = message("catalog.status")
        isEditable = false
        isFocusable = false
        isOpaque = false
        lineWrap = true
        wrapStyleWord = true
        font = UIManager.getFont("Label.font")
        foreground = UIManager.getColor("Label.foreground")
    }
    private var identity: CatalogIdentity? = null
    private var database: String? = null
    private var assetGeneration = 0L
    private var accountGeneration = 0L
    private var closed = false
    private val pending = mutableSetOf<CompletableFuture<*>>()

    init {
        preferredSize = Dimension(680, 390)
        val searchRow = JPanel(BorderLayout(8, 0)).apply { add(search, BorderLayout.CENTER); add(refresh, BorderLayout.EAST) }
        add(searchRow, BorderLayout.NORTH)
        add(JScrollPane(assets), BorderLayout.CENTER)
        val bottom = JPanel(BorderLayout(0, 8))
        val accountRow = JPanel(BorderLayout(8, 0)).apply {
            add(JLabel(message("auth.account")), BorderLayout.WEST)
            add(accounts, BorderLayout.CENTER)
        }
        bottom.add(accountRow, BorderLayout.NORTH)
        bottom.add(status, BorderLayout.SOUTH)
        add(bottom, BorderLayout.SOUTH)
        accounts.isEnabled = false
        refresh.addActionListener { refreshAssets() }
        search.addActionListener { refreshAssets() }
        assets.addListSelectionListener { if (!it.valueIsAdjusting) loadAccounts() }
        accounts.addActionListener { onSelectionChanged() }
    }

    fun refreshAssets() {
        if (closed) return
        val generation = ++assetGeneration
        accountGeneration++
        identity = null
        assets.clearSelection()
        assets.setListData(emptyArray())
        clearAccounts()
        status.text = message("catalog.loading")
        onSelectionChanged()
        val query = search.text
        submit({ catalog.loadAssets(query) }) { result ->
            if (generation != assetGeneration) return@submit
            result.fold({ loaded ->
                identity = loaded.identity
                assets.setListData(loaded.assets.sortedWith(compareBy<GrantedAsset> { it.name.lowercase() }.thenBy { it.id }).toTypedArray())
                status.text = if (loaded.assets.isEmpty()) message("catalog.empty") else message("catalog.loaded", loaded.assets.size)
            }, { status.text = failureText(it) })
            onSelectionChanged()
        }
    }

    private fun loadAccounts() {
        val generation = ++accountGeneration
        clearAccounts()
        onSelectionChanged()
        val asset = assets.selectedValue ?: return
        val expected = identity ?: return
        status.text = message("catalog.accounts.loading")
        submit({ catalog.loadDetails(asset, expected) }) { result ->
            if (generation != accountGeneration) return@submit
            result.fold({ loaded ->
                database = loaded.database
                accounts.model = DefaultComboBoxModel(loaded.accounts.sortedBy { it.name.ifBlank { it.alias }.lowercase() }.toTypedArray())
                accounts.selectedIndex = -1
                accounts.isEnabled = loaded.accounts.isNotEmpty()
                status.text = if (loaded.accounts.isEmpty()) message("catalog.accounts.empty") else message("catalog.accounts.ready")
            }, { status.text = failureText(it) })
            onSelectionChanged()
        }
    }

    fun selection(): CatalogSelection? {
        if (closed) return null
        val current = identity ?: return null
        val asset = assets.selectedValue ?: return null
        val account = accounts.selectedItem as? GrantedAccount ?: return null
        return CatalogSelection(current, asset, account, database)
    }

    fun prepareSelection(onFinished: () -> Unit, onReady: (CatalogSelection) -> Unit) {
        val chosen = selection() ?: return
        val assetVersion = assetGeneration
        val accountVersion = accountGeneration
        status.text = message("catalog.checking")
        submit({ catalog.verifyIdentity(chosen.identity) }) { result ->
            onFinished()
            if (assetVersion != assetGeneration || accountVersion != accountGeneration || selection() != chosen) return@submit
            result.fold({ if (selection() == chosen) onReady(chosen) }, {
                identity = null
                clearAccounts()
                status.text = message("catalog.retry", failureText(it))
                onSelectionChanged()
            })
        }
    }

    fun dispose() {
        closed = true
        pending.toList().forEach { it.cancel(true) }
        pending.clear()
    }

    private fun clearAccounts() {
        database = null
        accounts.model = DefaultComboBoxModel()
        accounts.isEnabled = false
    }

    private fun <T> submit(work: () -> T, done: (Result<T>) -> Unit) {
        val future = CompletableFuture.supplyAsync({ runCatching(work) }, executor)
        pending.add(future)
        future.whenComplete { result, error -> SwingUtilities.invokeLater {
            pending.remove(future)
            if (!closed && error == null) done(result)
        } }
    }

    private fun failureText(error: Throwable): String = when (error) {
        is ApiFailure -> message("catalog.failed", error.message.orEmpty())
        else -> message("catalog.failed.generic")
    }

    private fun renderer(label: (Any) -> String) = object : DefaultListCellRenderer() {
        override fun getListCellRendererComponent(list: JList<*>?, value: Any?, index: Int, selected: Boolean, focus: Boolean): Component =
            super.getListCellRendererComponent(list, value?.let(label).orEmpty(), index, selected, focus)
    }
}
