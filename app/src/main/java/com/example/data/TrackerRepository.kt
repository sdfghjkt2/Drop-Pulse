package com.example.data

import com.example.data.local.ServerPreferences
import com.example.data.local.TrackerDao
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.model.AlertEvent
import com.example.data.model.ServerConfigPrefs
import com.example.data.model.ServerStatus
import com.example.data.model.TrackedProduct
import com.example.data.remote.AddProductRequest
import com.example.data.remote.ManualAlertRequest
import com.example.data.remote.SimulateDropRequest
import com.example.data.remote.SimulateRestockRequest
import com.example.data.remote.SizeStockRequest
import com.example.data.remote.SseAlertPayload
import com.example.data.remote.SseClient
import com.example.data.remote.SseDeletePayload
import com.example.data.remote.SseProductPayload
import com.example.data.remote.SseStreamEvent
import com.example.data.remote.TrackerApi
import com.example.data.remote.UpdateConfigRequest
import com.example.data.remote.UpdateProductRequest
import com.example.data.remote.toDomain
import com.example.notifications.DropNotificationHelper
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class TrackerRepository(
    private val dao: TrackerDao,
    private val prefs: ServerPreferences,
    private val notificationHelper: DropNotificationHelper,
    private val sseClient: SseClient = SseClient()
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val statusAdapter = moshi.adapter(ServerStatus::class.java)
    private val alertPayloadAdapter = moshi.adapter(SseAlertPayload::class.java)
    private val productPayloadAdapter = moshi.adapter(SseProductPayload::class.java)
    private val deletePayloadAdapter = moshi.adapter(SseDeletePayload::class.java)

    val configFlow: Flow<ServerConfigPrefs> = prefs.configFlow

    val productsFlow: Flow<List<TrackedProduct>> = dao.observeProducts().map { list ->
        list.map { it.toDomain() }
    }

    val alertsFlow: Flow<List<AlertEvent>> = dao.observeAlerts().map { list ->
        list.map { it.toDomain() }
    }

    fun observeProduct(id: String): Flow<TrackedProduct?> = dao.observeProductById(id).map { it?.toDomain() }

    private fun buildApi(baseUrl: String): TrackerApi {
        val safeBase = ServerPreferences.normalizeBaseUrl(baseUrl).trimEnd('/') + "/"
        return Retrofit.Builder()
            .baseUrl(safeBase)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(TrackerApi::class.java)
    }

    private suspend fun api(): TrackerApi = buildApi(prefs.getCurrentConfig().serverUrl)

    suspend fun testConnection(candidateUrl: String): Result<String> = runCatching {
        val normalized = ServerPreferences.normalizeBaseUrl(candidateUrl)
        val health = buildApi(normalized).getHealth()
        if (!health.ok) error("Server responded without healthy status")
        prefs.saveServerUrl(normalized)
        health.name.ifBlank { "DropPulse Server" }
    }

    suspend fun saveServerUrl(url: String) = prefs.saveServerUrl(url)
    suspend fun savePollInterval(seconds: Int) = prefs.savePollInterval(seconds)
    suspend fun saveSseEnabled(enabled: Boolean) = prefs.saveSseEnabled(enabled)

    suspend fun syncAllFromServer(notifyNewAlerts: Boolean): Result<ServerStatus?> = runCatching {
        val service = api()
        val productsRes = service.getProducts()
        val alertsRes = service.getAlerts()

        val products = productsRes.products.map { it.toDomain() }
        val alerts = alertsRes.alerts.map { it.toDomain() }

        dao.replaceAllProducts(products.map { it.toEntity() })
        dao.replaceAllAlerts(alerts.map { it.toEntity() })

        if (notifyNewAlerts) {
            alerts.filter { !it.acknowledged }.take(3).forEach { alert ->
                notifyIfUnseen(alert)
            }
        } else {
            alerts.forEach { prefs.markAlertNotified(it.id) }
        }

        productsRes.status
    }

    suspend fun updateServerSchedule(intervalSeconds: Int?, autoScrapeEnabled: Boolean?): Result<ServerStatus?> = runCatching {
        val res = api().updateConfig(
            UpdateConfigRequest(
                intervalSeconds = intervalSeconds,
                autoScrapeEnabled = autoScrapeEnabled
            )
        )
        res.status
    }

    suspend fun addProduct(
        url: String,
        targetPrice: Int,
        title: String?,
        initialPrice: Int?,
        selectedSizes: List<String>,
        alertOnAnyDrop: Boolean,
        alertOnSizeBackInStock: Boolean,
        alertPriceDropOnlyForSelectedSizes: Boolean
    ): Result<Pair<TrackedProduct, Boolean>> = runCatching {
        val res = api().addProduct(
            AddProductRequest(
                url = url.trim(),
                targetPrice = targetPrice,
                title = title?.trim()?.takeIf { it.isNotEmpty() },
                initialPrice = initialPrice,
                selectedSizes = selectedSizes,
                alertOnAnyDrop = alertOnAnyDrop,
                alertOnSizeBackInStock = alertOnSizeBackInStock,
                alertPriceDropOnlyForSelectedSizes = alertPriceDropOnlyForSelectedSizes
            )
        )
        val product = res.product?.toDomain() ?: error("Server did not return created product")
        dao.upsertProduct(product.toEntity())
        res.alert?.toDomain()?.let { alert ->
            dao.upsertAlert(alert.toEntity())
            notifyIfUnseen(alert)
        }
        product to (res.scrapeOk == true)
    }

    suspend fun updateProduct(
        id: String,
        targetPrice: Int? = null,
        title: String? = null,
        currentPrice: Int? = null,
        selectedSizes: List<String>? = null,
        alertOnAnyDrop: Boolean? = null,
        alertOnSizeBackInStock: Boolean? = null,
        alertPriceDropOnlyForSelectedSizes: Boolean? = null,
        isTrackingActive: Boolean? = null
    ): Result<TrackedProduct> = runCatching {
        val res = api().updateProduct(
            id = id,
            request = UpdateProductRequest(
                title = title,
                targetPrice = targetPrice,
                currentPrice = currentPrice,
                selectedSizes = selectedSizes,
                alertOnAnyDrop = alertOnAnyDrop,
                alertOnSizeBackInStock = alertOnSizeBackInStock,
                alertPriceDropOnlyForSelectedSizes = alertPriceDropOnlyForSelectedSizes,
                isTrackingActive = isTrackingActive
            )
        )
        val product = res.product?.toDomain() ?: error("Server did not return updated product")
        dao.upsertProduct(product.toEntity())
        product
    }

    suspend fun setSizeStock(
        id: String,
        label: String,
        inStock: Boolean,
        price: Int? = null
    ): Result<Pair<TrackedProduct, AlertEvent?>> = runCatching {
        val res = api().setSizeStock(id, SizeStockRequest(label = label, inStock = inStock, price = price))
        val product = res.product?.toDomain() ?: error("Server did not return updated product")
        dao.upsertProduct(product.toEntity())
        val alert = res.alert?.toDomain()
        if (alert != null) {
            dao.upsertAlert(alert.toEntity())
            notifyIfUnseen(alert)
        }
        product to alert
    }

    suspend fun simulateSizeRestock(
        id: String,
        sizeLabel: String? = null
    ): Result<Pair<TrackedProduct, AlertEvent?>> = runCatching {
        val res = api().simulateSizeRestock(id, SimulateRestockRequest(sizeLabel = sizeLabel))
        val product = res.product?.toDomain() ?: error("Server did not return updated product")
        dao.upsertProduct(product.toEntity())
        val alert = res.alert?.toDomain()
        if (alert != null) {
            dao.upsertAlert(alert.toEntity())
            notifyIfUnseen(alert)
        }
        product to alert
    }

    suspend fun deleteProduct(id: String): Result<Unit> = runCatching {
        api().deleteProduct(id)
        dao.deleteProductById(id)
    }

    suspend fun checkProductNow(id: String): Result<TrackedProduct> = runCatching {
        val res = api().checkProductNow(id)
        val product = res.product?.toDomain() ?: error("Server returned empty product on check")
        dao.upsertProduct(product.toEntity())
        res.alert?.toDomain()?.let { alert ->
            dao.upsertAlert(alert.toEntity())
            notifyIfUnseen(alert)
        }
        product
    }

    suspend fun triggerManualAlert(id: String, message: String? = null): Result<AlertEvent> = runCatching {
        val res = api().triggerManualAlert(id, ManualAlertRequest(message = message))
        res.product?.toDomain()?.let { dao.upsertProduct(it.toEntity()) }
        val alert = res.alert?.toDomain() ?: error("Server did not return alert event")
        dao.upsertAlert(alert.toEntity())
        notifyIfUnseen(alert)
        alert
    }

    suspend fun simulatePriceDrop(id: String, dropAmount: Int? = null): Result<Pair<TrackedProduct, AlertEvent?>> = runCatching {
        val res = api().simulatePriceDrop(id, SimulateDropRequest(dropAmount = dropAmount))
        val product = res.product?.toDomain() ?: error("Server did not return updated product")
        dao.upsertProduct(product.toEntity())
        val alert = res.alert?.toDomain()
        if (alert != null) {
            dao.upsertAlert(alert.toEntity())
            notifyIfUnseen(alert)
        }
        product to alert
    }

    suspend fun scrapeAllNow(): Result<ServerStatus?> = runCatching {
        val res = api().scrapeAll()
        dao.replaceAllProducts(res.products.map { it.toDomain().toEntity() })
        res.status
    }

    suspend fun markAllAlertsRead(): Result<Unit> = runCatching {
        val res = api().markAllAlertsRead()
        dao.replaceAllAlerts(res.alerts.map { it.toDomain().toEntity() })
    }

    suspend fun clearAlerts(): Result<Unit> = runCatching {
        api().clearAlerts()
        dao.clearAlerts()
    }

    fun observeSseStream(baseUrl: String): Flow<SseStreamEvent> = sseClient.observeEvents(baseUrl)

    suspend fun handleSseMessage(event: String, data: String): Pair<ServerStatus?, AlertEvent?> {
        return when (event) {
            "status_update" -> {
                val status = runCatching { statusAdapter.fromJson(data) }.getOrNull()
                status to null
            }
            "product_added", "product_updated" -> {
                val payload = runCatching { productPayloadAdapter.fromJson(data) }.getOrNull()
                payload?.product?.toDomain()?.let { dao.upsertProduct(it.toEntity()) }
                null to null
            }
            "product_deleted" -> {
                val payload = runCatching { deletePayloadAdapter.fromJson(data) }.getOrNull()
                payload?.id?.let { dao.deleteProductById(it) }
                null to null
            }
            "price_drop", "manual_alert", "size_back_in_stock" -> {
                val payload = runCatching { alertPayloadAdapter.fromJson(data) }.getOrNull()
                payload?.product?.toDomain()?.let { dao.upsertProduct(it.toEntity()) }
                val alert = payload?.alert?.toDomain()
                if (alert != null) {
                    dao.upsertAlert(alert.toEntity())
                    notifyIfUnseen(alert)
                }
                null to alert
            }
            else -> null to null
        }
    }

    private suspend fun notifyIfUnseen(alert: AlertEvent) {
        if (!prefs.hasNotifiedAlert(alert.id)) {
            prefs.markAlertNotified(alert.id)
            notificationHelper.showAlertNotification(alert)
        }
    }
}
