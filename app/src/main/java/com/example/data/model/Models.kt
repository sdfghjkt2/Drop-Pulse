package com.example.data.model

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class PricePoint(
    val timestamp: Long,
    val price: Int,
    val source: String = "live_scrape"
)

data class TrackedProduct(
    val id: String,
    val url: String,
    val title: String,
    val imageUrl: String = "",
    val currentPrice: Int,
    val previousPrice: Int,
    val mrp: Int,
    val targetPrice: Int,
    val lowestPrice: Int,
    val highestPrice: Int,
    val alertOnAnyDrop: Boolean = true,
    val isTrackingActive: Boolean = true,
    val lastCheckedAt: Long = 0L,
    val lastStatus: String = "ok",
    val lastErrorMessage: String? = null,
    val createdAt: Long = 0L,
    val priceHistory: List<PricePoint> = emptyList()
) {
    val isTargetMet: Boolean
        get() = currentPrice > 0 && currentPrice <= targetPrice

    val deltaFromPrevious: Int
        get() = if (previousPrice > 0) currentPrice - previousPrice else 0

    val deltaPercentFromMrp: Int
        get() = if (mrp > currentPrice && mrp > 0) {
            (((mrp - currentPrice).toDouble() / mrp.toDouble()) * 100.0).toInt()
        } else {
            0
        }

    val averagePrice: Int
        get() {
            val valid = priceHistory.map { it.price }.filter { it > 0 }
            return if (valid.isEmpty()) currentPrice else valid.average().toInt()
        }
}

data class AlertEvent(
    val id: String,
    val productId: String,
    val productTitle: String,
    val productUrl: String = "",
    val oldPrice: Int,
    val newPrice: Int,
    val targetPrice: Int,
    val dropPercent: Double = 0.0,
    val triggerType: String = "price_drop",
    val message: String,
    val createdAt: Long,
    val acknowledged: Boolean = false
)

@JsonClass(generateAdapter = true)
data class ServerLog(
    val id: String = "",
    val timestamp: Long = 0L,
    val level: String = "info",
    val message: String = "",
    val productId: String? = null
)

@JsonClass(generateAdapter = true)
data class ServerStatus(
    val running: Boolean = false,
    val isCheckingNow: Boolean = false,
    val intervalSeconds: Int = 60,
    val autoScrapeEnabled: Boolean = true,
    val nextCheckAt: Long? = null,
    val connectedSseClients: Int = 0,
    val trackedCount: Int = 0,
    val activeCount: Int = 0,
    val targetMetCount: Int = 0,
    val alertsCount: Int = 0,
    val unreadAlertsCount: Int = 0,
    val recentLogs: List<ServerLog> = emptyList(),
    val serverTime: Long = 0L
)

enum class ConnectionStatus {
    CONNECTING,
    LIVE_SSE,
    POLLING_ONLY,
    OFFLINE
}

data class ServerConfigPrefs(
    val serverUrl: String = DEFAULT_SERVER_URL,
    val pollIntervalSeconds: Int = 60,
    val sseEnabled: Boolean = true
) {
    companion object {
        const val DEFAULT_SERVER_URL = "http://10.0.2.2:3000"
    }
}
