package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AlertEvent
import com.example.ui.components.StatusTag
import com.example.ui.components.formatInr
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.LocalDropPulseColors
import com.example.ui.theme.MonoMetricTextStyle

@Composable
fun AlertsScreen(
    alerts: List<AlertEvent>,
    unreadCount: Int,
    onAlertClick: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalDropPulseColors.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Price Drop Alerts",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (unreadCount > 0) "$unreadCount unread alert(s) from server" else "Real-time SSE & scheduled drop feed",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (alerts.isNotEmpty()) {
                        Row {
                            IconButton(
                                onClick = onMarkAllRead,
                                modifier = Modifier.testTag("alerts_mark_read_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DoneAll,
                                    contentDescription = "Mark all alerts as read"
                                )
                            }
                            IconButton(
                                onClick = onClearAll,
                                modifier = Modifier.testTag("alerts_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteSweep,
                                    contentDescription = "Clear alert history",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            if (alerts.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extended.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsNone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "No alerts triggered yet",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "When your Node.js server detects a Flipkart price drop—or when you fire a manual alert or test drop—it appears here and sends a push notification.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(alerts, key = { it.id }) { alert ->
                    AlertFeedCard(
                        alert = alert,
                        onClick = { onAlertClick(alert.productId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AlertFeedCard(
    alert: AlertEvent,
    onClick: () -> Unit
) {
    val extended = LocalDropPulseColors.current
    val (tagText, tagBg, tagFg) = when (alert.triggerType) {
        "size_back_in_stock" -> Triple("Back in Stock", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        "size_back_in_stock_and_drop" -> Triple("Restock + Deal", extended.successContainer, extended.successOnContainer)
        "threshold_met" -> Triple("Target Met", extended.successContainer, extended.successOnContainer)
        "manual_alert" -> Triple("Manual Alert", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        "simulated_drop" -> Triple("Test Drop", extended.warningContainer, extended.warningOnContainer)
        else -> Triple("Price Drop", extended.successContainer, extended.successOnContainer)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("alert_card_${alert.id}"),
        shape = RoundedCornerShape(18.dp),
        color = if (!alert.acknowledged) extended.successContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (!alert.acknowledged) extended.success.copy(alpha = 0.45f) else extended.border
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusTag(text = tagText, containerColor = tagBg, contentColor = tagFg)
                    if (!alert.sizeLabel.isNullOrBlank()) {
                        StatusTag(
                            text = "Size ${alert.sizeLabel}",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Text(
                    text = formatRelativeTime(alert.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = alert.productTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = alert.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val priceLine = if (alert.oldPrice > 0 && alert.oldPrice != alert.newPrice) {
                    "${formatInr(alert.oldPrice)} → ${formatInr(alert.newPrice)}"
                } else {
                    formatInr(alert.newPrice)
                }
                Text(
                    text = priceLine,
                    style = MonoMetricTextStyle.copy(fontWeight = FontWeight.Bold),
                    color = extended.successOnContainer
                )
                if (alert.dropPercent > 0.0) {
                    StatusTag(
                        text = "-${alert.dropPercent}%",
                        containerColor = extended.successContainer,
                        contentColor = extended.successOnContainer
                    )
                }
            }
        }
    }
}
