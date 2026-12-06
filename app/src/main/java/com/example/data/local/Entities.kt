package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.example.data.model.AlertEvent
import com.example.data.model.PricePoint
import com.example.data.model.SizeOption
import com.example.data.model.TrackedProduct
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

@Entity(tableName = "tracked_products")
data class ProductEntity(
    @PrimaryKey val id: String,
    val url: String,
    val title: String,
    val imageUrl: String,
    val currentPrice: Int,
    val previousPrice: Int,
    val mrp: Int,
    val targetPrice: Int,
    val lowestPrice: Int,
    val highestPrice: Int,
    val alertOnAnyDrop: Boolean,
    val alertOnSizeBackInStock: Boolean,
    val alertPriceDropOnlyForSelectedSizes: Boolean,
    val selectedSizes: List<String>,
    val sizes: List<SizeOption>,
    val isTrackingActive: Boolean,
    val lastCheckedAt: Long,
    val lastStatus: String,
    val lastErrorMessage: String?,
    val createdAt: Long,
    val priceHistory: List<PricePoint>
)

@Entity(tableName = "alert_events")
data class AlertEntity(
    @PrimaryKey val id: String,
    val productId: String,
    val productTitle: String,
    val productUrl: String,
    val sizeLabel: String?,
    val oldPrice: Int,
    val newPrice: Int,
    val targetPrice: Int,
    val dropPercent: Double,
    val triggerType: String,
    val message: String,
    val createdAt: Long,
    val acknowledged: Boolean
)

class PriceHistoryConverters {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val pricePointsAdapter = moshi.adapter<List<PricePoint>>(
        Types.newParameterizedType(List::class.java, PricePoint::class.java)
    )
    private val sizeOptionsAdapter = moshi.adapter<List<SizeOption>>(
        Types.newParameterizedType(List::class.java, SizeOption::class.java)
    )
    private val stringListAdapter = moshi.adapter<List<String>>(
        Types.newParameterizedType(List::class.java, String::class.java)
    )

    @TypeConverter
    fun fromPricePoints(points: List<PricePoint>?): String =
        pricePointsAdapter.toJson(points ?: emptyList())

    @TypeConverter
    fun toPricePoints(json: String?): List<PricePoint> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching { pricePointsAdapter.fromJson(json) ?: emptyList() }.getOrDefault(emptyList())
    }

    @TypeConverter
    fun fromSizeOptions(sizes: List<SizeOption>?): String =
        sizeOptionsAdapter.toJson(sizes ?: emptyList())

    @TypeConverter
    fun toSizeOptions(json: String?): List<SizeOption> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching { sizeOptionsAdapter.fromJson(json) ?: emptyList() }.getOrDefault(emptyList())
    }

    @TypeConverter
    fun fromStringList(list: List<String>?): String =
        stringListAdapter.toJson(list ?: emptyList())

    @TypeConverter
    fun toStringList(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching { stringListAdapter.fromJson(json) ?: emptyList() }.getOrDefault(emptyList())
    }
}

fun ProductEntity.toDomain(): TrackedProduct = TrackedProduct(
    id = id,
    url = url,
    title = title,
    imageUrl = imageUrl,
    currentPrice = currentPrice,
    previousPrice = previousPrice,
    mrp = mrp,
    targetPrice = targetPrice,
    lowestPrice = lowestPrice,
    highestPrice = highestPrice,
    alertOnAnyDrop = alertOnAnyDrop,
    alertOnSizeBackInStock = alertOnSizeBackInStock,
    alertPriceDropOnlyForSelectedSizes = alertPriceDropOnlyForSelectedSizes,
    selectedSizes = selectedSizes,
    sizes = sizes,
    isTrackingActive = isTrackingActive,
    lastCheckedAt = lastCheckedAt,
    lastStatus = lastStatus,
    lastErrorMessage = lastErrorMessage,
    createdAt = createdAt,
    priceHistory = priceHistory
)

fun TrackedProduct.toEntity(): ProductEntity = ProductEntity(
    id = id,
    url = url,
    title = title,
    imageUrl = imageUrl,
    currentPrice = currentPrice,
    previousPrice = previousPrice,
    mrp = mrp,
    targetPrice = targetPrice,
    lowestPrice = lowestPrice,
    highestPrice = highestPrice,
    alertOnAnyDrop = alertOnAnyDrop,
    alertOnSizeBackInStock = alertOnSizeBackInStock,
    alertPriceDropOnlyForSelectedSizes = alertPriceDropOnlyForSelectedSizes,
    selectedSizes = selectedSizes,
    sizes = sizes,
    isTrackingActive = isTrackingActive,
    lastCheckedAt = lastCheckedAt,
    lastStatus = lastStatus,
    lastErrorMessage = lastErrorMessage,
    createdAt = createdAt,
    priceHistory = priceHistory
)

fun AlertEntity.toDomain(): AlertEvent = AlertEvent(
    id = id,
    productId = productId,
    productTitle = productTitle,
    productUrl = productUrl,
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

fun AlertEvent.toEntity(): AlertEntity = AlertEntity(
    id = id,
    productId = productId,
    productTitle = productTitle,
    productUrl = productUrl,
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
