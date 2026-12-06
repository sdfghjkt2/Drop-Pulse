package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.TrackerRepository
import com.example.data.local.AppDatabase
import com.example.data.local.ServerPreferences
import com.example.data.model.AlertEvent
import com.example.data.model.ConnectionStatus
import com.example.data.model.ServerConfigPrefs
import com.example.data.model.ServerStatus
import com.example.data.model.TrackedProduct
import com.example.data.remote.SseStreamEvent
import com.example.notifications.DropNotificationHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class WatchlistFilter(val label: String) {
    ALL("All"),
    TARGET_MET("Target Met"),
    TRACKING("Tracking"),
    ISSUES("Issues")
}

data class TrackerUiState(
    val products: List<TrackedProduct> = emptyList(),
    val filteredProducts: List<TrackedProduct> = emptyList(),
    val alerts: List<AlertEvent> = emptyList(),
    val unreadAlertCount: Int = 0,
    val serverStatus: ServerStatus? = null,
    val config: ServerConfigPrefs = ServerConfigPrefs(),
    val connectionStatus: ConnectionStatus = ConnectionStatus.CONNECTING,
    val isSyncing: Boolean = false,
    val isAddingProduct: Boolean = false,
    val isTestingConnection: Boolean = false,
    val busyProductIds: Set<String> = emptySet(),
    val selectedFilter: WatchlistFilter = WatchlistFilter.ALL,
    val searchQuery: String = "",
    val lastSyncAt: Long = 0L,
    val secondsUntilNextPoll: Int = 60,
    val lastError: String? = null
)

class TrackerViewModel(application: Application) : AndroidViewModel(application) {

    val notificationHelper = DropNotificationHelper(application)
    private val repository = TrackerRepository(
        dao = AppDatabase.getInstance(application).trackerDao(),
        prefs = ServerPreferences(application),
        notificationHelper = notificationHelper
    )

    private val _serverStatus = MutableStateFlow<ServerStatus?>(null)
    private val _connectionStatus = MutableStateFlow(ConnectionStatus.CONNECTING)
    private val _isSyncing = MutableStateFlow(false)
    private val _isAddingProduct = MutableStateFlow(false)
    private val _isTestingConnection = MutableStateFlow(false)
    private val _busyProductIds = MutableStateFlow<Set<String>>(emptySet())
    private val _selectedFilter = MutableStateFlow(WatchlistFilter.ALL)
    private val _searchQuery = MutableStateFlow("")
    private val _lastSyncAt = MutableStateFlow(0L)
    private val _secondsUntilNextPoll = MutableStateFlow(60)
    private val _lastError = MutableStateFlow<String?>(null)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val configState = repository.configFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = ServerConfigPrefs()
    )

    private val coreDataFlow = combine(
        repository.productsFlow,
        repository.alertsFlow,
        _serverStatus,
        configState,
        _connectionStatus
    ) { products, alerts, status, config, conn ->
        CoreBundle(products, alerts, status, config, conn)
    }

    private val metaStateFlow = combine(
        _isSyncing,
        _isAddingProduct,
        _isTestingConnection,
        _busyProductIds,
        _selectedFilter
    ) { syncing, adding, testing, busy, filter ->
        MetaBundle(syncing, adding, testing, busy, filter)
    }

    val uiState: StateFlow<TrackerUiState> = combine(
        coreDataFlow,
        metaStateFlow,
        _searchQuery,
        _lastSyncAt,
        _secondsUntilNextPoll,
        _lastError
    ) { values ->
        val core = values[0] as CoreBundle
        val meta = values[1] as MetaBundle
        val query = values[2] as String
        val lastSync = values[3] as Long
        val countdown = values[4] as Int
        val error = values[5] as String?

        val filtered = core.products.filter { item ->
            val matchesQuery = query.isBlank() ||
                item.title.contains(query, ignoreCase = true) ||
                item.url.contains(query, ignoreCase = true)
            val matchesFilter = when (meta.filter) {
                WatchlistFilter.ALL -> true
                WatchlistFilter.TARGET_MET -> item.isTargetMet
                WatchlistFilter.TRACKING -> item.isTrackingActive && item.lastStatus == "ok"
                WatchlistFilter.ISSUES -> item.lastStatus != "ok"
            }
            matchesQuery && matchesFilter
        }

        TrackerUiState(
            products = core.products,
            filteredProducts = filtered,
            alerts = core.alerts,
            unreadAlertCount = core.alerts.count { !it.acknowledged },
            serverStatus = core.status,
            config = core.config,
            connectionStatus = core.conn,
            isSyncing = meta.syncing,
            isAddingProduct = meta.adding,
            isTestingConnection = meta.testing,
            busyProductIds = meta.busy,
            selectedFilter = meta.filter,
            searchQuery = query,
            lastSyncAt = lastSync,
            secondsUntilNextPoll = countdown,
            lastError = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TrackerUiState()
    )

    private var sseJob: Job? = null
    private var pollJob: Job? = null
    private var hasCompletedInitialSync = false

    init {
        observeConfigAndRunStreams()
    }

    private fun observeConfigAndRunStreams() {
        viewModelScope.launch {
            repository.configFlow.distinctUntilChanged().collectLatest { cfg ->
                restartSse(cfg)
                restartPollingLoop(cfg)
            }
        }
    }

    private fun restartSse(cfg: ServerConfigPrefs) {
        sseJob?.cancel()
        if (!cfg.sseEnabled) {
            if (_connectionStatus.value == ConnectionStatus.LIVE_SSE) {
                _connectionStatus.value = ConnectionStatus.POLLING_ONLY
            }
            return
        }

        sseJob = viewModelScope.launch {
            repository.observeSseStream(cfg.serverUrl).collect { event ->
                when (event) {
                    is SseStreamEvent.Connected -> {
                        _connectionStatus.value = ConnectionStatus.LIVE_SSE
                        _lastError.value = null
                    }
                    is SseStreamEvent.Disconnected -> {
                        if (_connectionStatus.value == ConnectionStatus.LIVE_SSE ||
                            _connectionStatus.value == ConnectionStatus.CONNECTING
                        ) {
                            _connectionStatus.value = ConnectionStatus.OFFLINE
                        }
                    }
                    is SseStreamEvent.Message -> {
                        val (status, alert) = repository.handleSseMessage(event.event, event.data)
                        if (status != null) {
                            _serverStatus.value = status
                        }
                        if (alert != null) {
                            _messages.tryEmit("${alert.productTitle}: ${alert.message}")
                        }
                    }
                }
            }
        }
    }

    private fun restartPollingLoop(cfg: ServerConfigPrefs) {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (isActive) {
                syncFromServer(notifyNewAlerts = hasCompletedInitialSync, silent = true)
                hasCompletedInitialSync = true

                val interval = cfg.pollIntervalSeconds.coerceIn(15, 3600)
                for (remaining in interval downTo 1) {
                    _secondsUntilNextPoll.value = remaining
                    delay(1_000L)
                }
            }
        }
    }

    fun refreshNow() {
        viewModelScope.launch {
            syncFromServer(notifyNewAlerts = true, silent = false)
        }
    }

    private suspend fun syncFromServer(notifyNewAlerts: Boolean, silent: Boolean) {
        _isSyncing.value = true
        val result = repository.syncAllFromServer(notifyNewAlerts = notifyNewAlerts)
        _isSyncing.value = false

        result.onSuccess { status ->
            if (status != null) _serverStatus.value = status
            _lastSyncAt.value = System.currentTimeMillis()
            _lastError.value = null
            if (_connectionStatus.value != ConnectionStatus.LIVE_SSE) {
                _connectionStatus.value = if (configState.value.sseEnabled) {
                    ConnectionStatus.POLLING_ONLY
                } else {
                    ConnectionStatus.POLLING_ONLY
                }
            }
            if (!silent) _messages.tryEmit("Synced latest prices from Node.js server")
        }.onFailure { err ->
            if (_connectionStatus.value != ConnectionStatus.LIVE_SSE) {
                _connectionStatus.value = ConnectionStatus.OFFLINE
            }
            val msg = err.message ?: "Unable to reach DropPulse server"
            _lastError.value = msg
            if (!silent) _messages.tryEmit("Server offline: $msg")
        }
    }

    fun setFilter(filter: WatchlistFilter) {
        _selectedFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun observeProduct(productId: String) = repository.observeProduct(productId)

    fun addProduct(
        url: String,
        targetPrice: Int,
        title: String?,
        initialPrice: Int?,
        selectedSizes: List<String>,
        alertOnAnyDrop: Boolean,
        alertOnSizeBackInStock: Boolean,
        alertPriceDropOnlyForSelectedSizes: Boolean,
        onSuccess: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isAddingProduct.value = true
            val res = repository.addProduct(
                url = url,
                targetPrice = targetPrice,
                title = title,
                initialPrice = initialPrice,
                selectedSizes = selectedSizes,
                alertOnAnyDrop = alertOnAnyDrop,
                alertOnSizeBackInStock = alertOnSizeBackInStock,
                alertPriceDropOnlyForSelectedSizes = alertPriceDropOnlyForSelectedSizes
            )
            _isAddingProduct.value = false
            res.onSuccess { (product, scrapeOk) ->
                val note = if (scrapeOk) {
                    "Tracking \"${product.title}\""
                } else {
                    "Added \"${product.title}\" (live scrape blocked; fallback price saved)"
                }
                _messages.tryEmit(note)
                onSuccess(product.id)
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Failed to add product — check server connection")
            }
        }
    }

    fun updateTargetPrice(productId: String, newTarget: Int) {
        viewModelScope.launch {
            setProductBusy(productId, true)
            val res = repository.updateProduct(id = productId, targetPrice = newTarget)
            setProductBusy(productId, false)
            res.onSuccess {
                _messages.tryEmit("Target threshold updated to ₹$newTarget")
            }.onFailure { err ->
                _messages.tryEmit("Update failed: ${err.message}")
            }
        }
    }

    fun updateCurrentPriceManually(productId: String, newPrice: Int) {
        viewModelScope.launch {
            setProductBusy(productId, true)
            val res = repository.updateProduct(id = productId, currentPrice = newPrice)
            setProductBusy(productId, false)
            res.onSuccess {
                _messages.tryEmit("Recorded manual price ₹$newPrice")
            }.onFailure { err ->
                _messages.tryEmit("Price update failed: ${err.message}")
            }
        }
    }

    fun toggleWatchedSize(product: TrackedProduct, sizeLabel: String) {
        val current = product.selectedSizes
        val exists = current.any { it.equals(sizeLabel, ignoreCase = true) }
        val updatedSelection = if (exists) {
            current.filterNot { it.equals(sizeLabel, ignoreCase = true) }
        } else {
            current + sizeLabel
        }
        viewModelScope.launch {
            setProductBusy(product.id, true)
            val res = repository.updateProduct(id = product.id, selectedSizes = updatedSelection)
            setProductBusy(product.id, false)
            res.onSuccess {
                _messages.tryEmit(
                    if (exists) "Stopped watching size $sizeLabel" else "Watching size $sizeLabel"
                )
            }.onFailure { err ->
                _messages.tryEmit("Failed to update sizes: ${err.message}")
            }
        }
    }

    fun addCustomSize(product: TrackedProduct, label: String, inStock: Boolean) {
        val clean = label.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            setProductBusy(product.id, true)
            val stockRes = repository.setSizeStock(product.id, clean, inStock)
            stockRes.onSuccess { (updatedProd, _) ->
                val alreadyWatched = updatedProd.selectedSizes.any { it.equals(clean, ignoreCase = true) }
                if (!alreadyWatched) {
                    repository.updateProduct(
                        id = product.id,
                        selectedSizes = updatedProd.selectedSizes + clean
                    )
                }
                _messages.tryEmit("Watching size $clean (${if (inStock) "In Stock" else "Unavailable"})")
            }.onFailure { err ->
                _messages.tryEmit("Could not add size: ${err.message}")
            }
            setProductBusy(product.id, false)
        }
    }

    fun toggleAlertOnSizeBackInStock(productId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.updateProduct(id = productId, alertOnSizeBackInStock = enabled)
                .onSuccess {
                    _messages.tryEmit(
                        if (enabled) "Size restock alerts enabled" else "Size restock alerts paused"
                    )
                }
                .onFailure { err -> _messages.tryEmit("Failed to update rule: ${err.message}") }
        }
    }

    fun togglePriceDropOnlyForSelectedSizes(productId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.updateProduct(id = productId, alertPriceDropOnlyForSelectedSizes = enabled)
                .onSuccess {
                    _messages.tryEmit(
                        if (enabled) "Price drops scoped to in-stock selected sizes" else "Price drops active for all sizes"
                    )
                }
                .onFailure { err -> _messages.tryEmit("Failed to update rule: ${err.message}") }
        }
    }

    fun simulateSizeRestock(productId: String, sizeLabel: String? = null) {
        viewModelScope.launch {
            setProductBusy(productId, true)
            val res = repository.simulateSizeRestock(productId, sizeLabel)
            setProductBusy(productId, false)
            res.onSuccess { (_, alert) ->
                val msg = alert?.message ?: "Restock alert sent!"
                _messages.tryEmit(msg)
            }.onFailure { err ->
                _messages.tryEmit("Restock simulation failed: ${err.message}")
            }
        }
    }

    fun toggleAlertOnAnyDrop(productId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.updateProduct(id = productId, alertOnAnyDrop = enabled)
                .onFailure { err -> _messages.tryEmit("Failed to update preference: ${err.message}") }
        }
    }

    fun toggleTrackingActive(productId: String, active: Boolean) {
        viewModelScope.launch {
            repository.updateProduct(id = productId, isTrackingActive = active)
                .onFailure { err -> _messages.tryEmit("Failed to update tracking state: ${err.message}") }
        }
    }

    fun deleteProduct(productId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            setProductBusy(productId, true)
            val res = repository.deleteProduct(productId)
            setProductBusy(productId, false)
            res.onSuccess {
                _messages.tryEmit("Removed product from tracker")
                onDeleted()
            }.onFailure { err ->
                _messages.tryEmit("Delete failed: ${err.message}")
            }
        }
    }

    fun checkProductNow(productId: String) {
        viewModelScope.launch {
            setProductBusy(productId, true)
            val res = repository.checkProductNow(productId)
            setProductBusy(productId, false)
            res.onSuccess { product ->
                if (product.lastStatus == "ok") {
                    _messages.tryEmit("Checked live price: ₹${product.currentPrice}")
                } else {
                    _messages.tryEmit(product.lastErrorMessage ?: "Flipkart scrape blocked")
                }
            }.onFailure { err ->
                _messages.tryEmit("Scrape request failed: ${err.message}")
            }
        }
    }

    fun triggerManualAlert(productId: String, customMessage: String? = null) {
        viewModelScope.launch {
            setProductBusy(productId, true)
            val res = repository.triggerManualAlert(productId, customMessage)
            setProductBusy(productId, false)
            res.onSuccess {
                _messages.tryEmit("Manual push alert sent!")
            }.onFailure { err ->
                _messages.tryEmit("Alert failed: ${err.message}")
            }
        }
    }

    fun simulatePriceDrop(productId: String, dropAmount: Int? = null) {
        viewModelScope.launch {
            setProductBusy(productId, true)
            val res = repository.simulatePriceDrop(productId, dropAmount)
            setProductBusy(productId, false)
            res.onSuccess { (product, _) ->
                _messages.tryEmit("Test drop recorded: ₹${product.currentPrice} — push alert sent!")
            }.onFailure { err ->
                _messages.tryEmit("Test drop failed: ${err.message}")
            }
        }
    }

    fun scrapeAllOnServer() {
        viewModelScope.launch {
            _isSyncing.value = true
            val res = repository.scrapeAllNow()
            _isSyncing.value = false
            res.onSuccess { status ->
                if (status != null) _serverStatus.value = status
                _lastSyncAt.value = System.currentTimeMillis()
                _messages.tryEmit("Server finished checking all active listings")
            }.onFailure { err ->
                _messages.tryEmit("Scrape all failed: ${err.message}")
            }
        }
    }

    fun markAllAlertsRead() {
        viewModelScope.launch {
            repository.markAllAlertsRead()
                .onSuccess { _messages.tryEmit("All alerts marked as read") }
                .onFailure { err -> _messages.tryEmit("Failed: ${err.message}") }
        }
    }

    fun clearAlerts() {
        viewModelScope.launch {
            repository.clearAlerts()
                .onSuccess { _messages.tryEmit("Alert history cleared") }
                .onFailure { err -> _messages.tryEmit("Failed: ${err.message}") }
        }
    }

    fun testAndSaveServerUrl(url: String) {
        viewModelScope.launch {
            _isTestingConnection.value = true
            val res = repository.testConnection(url)
            _isTestingConnection.value = false
            res.onSuccess { serverName ->
                _messages.tryEmit("Connected to $serverName!")
                syncFromServer(notifyNewAlerts = false, silent = true)
            }.onFailure { err ->
                repository.saveServerUrl(url)
                _messages.tryEmit("Saved URL, but server did not respond yet (${err.message})")
            }
        }
    }

    fun updatePollInterval(seconds: Int) {
        viewModelScope.launch {
            repository.savePollInterval(seconds)
            _messages.tryEmit("App polling interval set to ${seconds}s")
        }
    }

    fun toggleSseEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.saveSseEnabled(enabled)
            _messages.tryEmit(if (enabled) "Real-time SSE push stream enabled" else "Switched to periodic polling only")
        }
    }

    fun updateServerSchedule(intervalSeconds: Int? = null, autoScrapeEnabled: Boolean? = null) {
        viewModelScope.launch {
            repository.updateServerSchedule(intervalSeconds, autoScrapeEnabled)
                .onSuccess { status ->
                    if (status != null) _serverStatus.value = status
                    _messages.tryEmit("Node.js server schedule updated")
                }
                .onFailure { err ->
                    _messages.tryEmit("Could not update server config: ${err.message}")
                }
        }
    }

    private fun setProductBusy(id: String, busy: Boolean) {
        _busyProductIds.value = if (busy) _busyProductIds.value + id else _busyProductIds.value - id
    }

    private data class CoreBundle(
        val products: List<TrackedProduct>,
        val alerts: List<AlertEvent>,
        val status: ServerStatus?,
        val config: ServerConfigPrefs,
        val conn: ConnectionStatus
    )

    private data class MetaBundle(
        val syncing: Boolean,
        val adding: Boolean,
        val testing: Boolean,
        val busy: Set<String>,
        val filter: WatchlistFilter
    )
}
