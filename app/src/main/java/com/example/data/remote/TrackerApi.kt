package com.example.data.remote

import com.example.data.model.AlertEvent
import com.example.data.model.PricePoint
import com.example.data.model.ServerStatus
import com.example.data.model.SizeOption
import com.example.data.model.TrackedProduct
import com.squareup.moshi.JsonClass
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

@JsonClass(generateAdapter = true)
data class HealthResponse(
    val ok: Boolean = false,
    val name: String = "",
    val version: String = "",
    val time: Long = 0L
)

@JsonClass(generateAdapter = true)
data class ProductDto(
    val id: String,
    val url: String,
    val title: String,
    val imageUrl: String? = "",
    val currentPrice: Int = 0,
    val previousPrice: Int = 0,
    val mrp: Int = 0,
    val targetPrice: Int = 0,
    val lowestPrice: Int = 0,
    val highestPrice: Int = 0,
    val alertOnAnyDrop: Boolean = true,
    val alertOnSizeBackInStock: Boolean = true,
    val alertPriceDropOnlyForSelectedSizes: Boolean = false,
    val selectedSizes: List<String>? = emptyList(),
    val sizes: List<SizeOption>? = emptyList(),
    val isTrackingActive: Boolean = true,
    val lastCheckedAt: Long = 0L,
    val lastStatus: String = "ok",
    val lastErrorMessage: String? = null,
    val createdAt: Long = 0L,
    val priceHistory: List<PricePoint>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class AlertDto(
    val id: String,
    val productId: String,
    val productTitle: String,
    val productUrl: String? = "",
    val sizeLabel: String? = null,
    val oldPrice: Int = 0,
    val newPrice: Int = 0,
    val targetPrice: Int = 0,
    val dropPercent: Double = 0.0,
    val triggerType: String = "price_drop",
    val message: String = "",
    val createdAt: Long = 0L,
    val acknowledged: Boolean = false
)

@JsonClass(generateAdapter = true)
data class ProductsListResponse(
    val products: List<ProductDto> = emptyList(),
    val status: ServerStatus? = null
)

@JsonClass(generateAdapter = true)
data class ProductActionResponse(
    val product: ProductDto? = null,
    val alert: AlertDto? = null,
    val scrapeOk: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class AlertsListResponse(
    val alerts: List<AlertDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AddProductRequest(
    val url: String,
    val targetPrice: Int,
    val title: String? = null,
    val initialPrice: Int? = null,
    val selectedSizes: List<String> = emptyList(),
    val alertOnAnyDrop: Boolean = true,
    val alertOnSizeBackInStock: Boolean = true,
    val alertPriceDropOnlyForSelectedSizes: Boolean = false
)

@JsonClass(generateAdapter = true)
data class UpdateProductRequest(
    val title: String? = null,
    val targetPrice: Int? = null,
    val currentPrice: Int? = null,
    val selectedSizes: List<String>? = null,
    val alertOnAnyDrop: Boolean? = null,
    val alertOnSizeBackInStock: Boolean? = null,
    val alertPriceDropOnlyForSelectedSizes: Boolean? = null,
    val isTrackingActive: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class ManualAlertRequest(
    val message: String? = null
)

@JsonClass(generateAdapter = true)
data class SimulateDropRequest(
    val dropAmount: Int? = null,
    val newPrice: Int? = null
)

@JsonClass(generateAdapter = true)
data class SizeStockRequest(
    val label: String,
    val inStock: Boolean,
    val price: Int? = null
)

@JsonClass(generateAdapter = true)
data class SimulateRestockRequest(
    val sizeLabel: String? = null
)

@JsonClass(generateAdapter = true)
data class UpdateConfigRequest(
    val intervalSeconds: Int? = null,
    val autoScrapeEnabled: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class ConfigResponse(
    val status: ServerStatus? = null
)

@JsonClass(generateAdapter = true)
data class OkResponse(
    val ok: Boolean = true
)

@JsonClass(generateAdapter = true)
data class SseAlertPayload(
    val alert: AlertDto? = null,
    val product: ProductDto? = null
)

@JsonClass(generateAdapter = true)
data class SseProductPayload(
    val product: ProductDto? = null
)

@JsonClass(generateAdapter = true)
data class SseDeletePayload(
    val id: String? = null
)

interface TrackerApi {
    @GET("api/health")
    suspend fun getHealth(): HealthResponse

    @GET("api/status")
    suspend fun getStatus(): ServerStatus

    @PATCH("api/config")
    suspend fun updateConfig(@Body request: UpdateConfigRequest): ConfigResponse

    @GET("api/products")
    suspend fun getProducts(): ProductsListResponse

    @POST("api/products")
    suspend fun addProduct(@Body request: AddProductRequest): ProductActionResponse

    @PATCH("api/products/{id}")
    suspend fun updateProduct(
        @Path("id") id: String,
        @Body request: UpdateProductRequest
    ): ProductActionResponse

    @DELETE("api/products/{id}")
    suspend fun deleteProduct(@Path("id") id: String): OkResponse

    @POST("api/products/{id}/check")
    suspend fun checkProductNow(@Path("id") id: String): ProductActionResponse

    @POST("api/products/{id}/manual-alert")
    suspend fun triggerManualAlert(
        @Path("id") id: String,
        @Body request: ManualAlertRequest = ManualAlertRequest()
    ): ProductActionResponse

    @POST("api/products/{id}/simulate-drop")
    suspend fun simulatePriceDrop(
        @Path("id") id: String,
        @Body request: SimulateDropRequest = SimulateDropRequest()
    ): ProductActionResponse

    @POST("api/products/{id}/size-stock")
    suspend fun setSizeStock(
        @Path("id") id: String,
        @Body request: SizeStockRequest
    ): ProductActionResponse

    @POST("api/products/{id}/simulate-restock")
    suspend fun simulateSizeRestock(
        @Path("id") id: String,
        @Body request: SimulateRestockRequest = SimulateRestockRequest()
    ): ProductActionResponse

    @POST("api/scrape-all")
    suspend fun scrapeAll(): ProductsListResponse

    @GET("api/alerts")
    suspend fun getAlerts(): AlertsListResponse

    @POST("api/alerts/read-all")
    suspend fun markAllAlertsRead(): AlertsListResponse

    @DELETE("api/alerts")
    suspend fun clearAlerts(): OkResponse
}

fun ProductDto.toDomain(): TrackedProduct = TrackedProduct(
    id = id,
    url = url,
    title = title,
    imageUrl = imageUrl.orEmpty(),
    currentPrice = currentPrice,
    previousPrice = previousPrice,
    mrp = mrp,
    targetPrice = targetPrice,
    lowestPrice = lowestPrice,
    highestPrice = highestPrice,
    alertOnAnyDrop = alertOnAnyDrop,
    alertOnSizeBackInStock = alertOnSizeBackInStock,
    alertPriceDropOnlyForSelectedSizes = alertPriceDropOnlyForSelectedSizes,
    selectedSizes = selectedSizes.orEmpty(),
    sizes = sizes.orEmpty(),
    isTrackingActive = isTrackingActive,
    lastCheckedAt = lastCheckedAt,
    lastStatus = lastStatus,
    lastErrorMessage = lastErrorMessage,
    createdAt = createdAt,
    priceHistory = priceHistory.orEmpty()
)

fun AlertDto.toDomain(): AlertEvent = AlertEvent(
    id = id,
    productId = productId,
    productTitle = productTitle,
    productUrl = productUrl.orEmpty(),
    sizeLabel = sizeLabel,
    oldPrice = oldPrice,
    newPrice = newPrice,
    targetPrice = targetPrice,
    dropPercent = dropPercent,
    triggerType = triggerType,
    message = message,
    createdAt = createdAt,
    acknowledged = acknowledged
)
