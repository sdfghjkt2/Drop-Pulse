package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ConnectionStatus
import com.example.data.model.TrackedProduct
import com.example.ui.TrackerUiState
import com.example.ui.WatchlistFilter
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.components.PriceMetricTile
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.StatusTag
import com.example.ui.components.formatInr
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.LocalDropPulseColors
import com.example.ui.theme.MonoMetricTextStyle
import com.example.ui.theme.PriceCardTextStyle

@Composable
fun WatchlistScreen(
    state: TrackerUiState,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onProductClick: (String) -> Unit,
    onAddClick: () -> Unit,
    onOpenServerSettings: () -> Unit,
    onRefreshClick: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (WatchlistFilter) -> Unit,
    onQuickCheck: (String) -> Unit,
    onQuickManualAlert: (String) -> Unit,
    onQuickTestDrop: (String) -> Unit,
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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "DropPulse",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Flipkart Price Watchlist",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ConnectionStatusPill(
                            status = state.connectionStatus,
                            pollSeconds = state.config.pollIntervalSeconds,
                            onClick = onOpenServerSettings
                        )
                        IconButton(
                            onClick = onRefreshClick,
                            modifier = Modifier.testTag("watchlist_refresh_button")
                        ) {
                            if (state.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.cd_refresh)
                                )
                            }
                        }
                    }
                }
            }

            // Notification permission banner on Android 13+
            item {
                AnimatedVisibility(visible = !hasNotificationPermission) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = extended.warningContainer,
                        border = BorderStroke(1.dp, extended.warning.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsOff,
                                contentDescription = null,
                                tint = extended.warningOnContainer
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Enable Push Alerts",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = extended.warningOnContainer
                                )
                                Text(
                                    text = "Allow notifications so price drops alert you immediately.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extended.warningOnContainer
                                )
                            }
                            Button(
                                onClick = onRequestNotificationPermission,
                                modifier = Modifier.testTag("grant_notification_button")
                            ) {
                                Text("Enable")
                            }
                        }
                    }
                }
            }

            // Offline info strip if server isn't reachable
            item {
                AnimatedVisibility(visible = state.connectionStatus == ConnectionStatus.OFFLINE) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extended.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Server temporarily unreachable",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Showing cached data. Check your internet connection or verify server URL (${state.config.serverUrl}).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = onOpenServerSettings,
                                modifier = Modifier.testTag("offline_configure_server_button")
                            ) {
                                Text("Configure")
                            }
                        }
                    }
                }
            }

            // Summary KPI Strip
            item {
                val targetMetCount = state.products.count { it.isTargetMet }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PriceMetricTile(
                        label = "Tracked",
                        value = state.products.size.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    PriceMetricTile(
                        label = "Target Met",
                        value = targetMetCount.toString(),
                        highlightColor = if (targetMetCount > 0) extended.successOnContainer else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    PriceMetricTile(
                        label = "Next Poll",
                        value = "${state.secondsUntilNextPoll}s",
                        highlightColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Search & Filter Bar (when products exist)
            if (state.products.isNotEmpty()) {
                item {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text("Search tracked Flipkart items…") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (state.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("watchlist_search_input")
                    )
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WatchlistFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = state.selectedFilter == filter,
                                onClick = { onFilterSelect(filter) },
                                label = { Text(filter.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Empty State vs Product List
            if (state.products.isEmpty()) {
                item {
                    EmptyWatchlistCard(
                        serverUrl = state.config.serverUrl,
                        onAddClick = onAddClick,
                        onOpenServerSettings = onOpenServerSettings
                    )
                }
            } else if (state.filteredProducts.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extended.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No matching items",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Try clearing your search filter to see all tracked listings.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(state.filteredProducts, key = { it.id }) { product ->
                    TrackedProductCard(
                        product = product,
                        isBusy = state.busyProductIds.contains(product.id),
                        onClick = { onProductClick(product.id) },
                        onCheckNow = { onQuickCheck(product.id) },
                        onManualAlert = { onQuickManualAlert(product.id) },
                        onTestDrop = { onQuickTestDrop(product.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackedProductCard(
    product: TrackedProduct,
    isBusy: Boolean,
    onClick: () -> Unit,
    onCheckNow: () -> Unit,
    onManualAlert: () -> Unit,
    onTestDrop: () -> Unit
) {
    val extended = LocalDropPulseColors.current
    val targetMet = product.isTargetMet

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("product_card_${product.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (targetMet) 1.5.dp else 1.dp,
            color = if (targetMet) extended.success.copy(alpha = 0.6f) else extended.border
        ),
        shadowElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                ProductThumbnail(imageUrl = product.imageUrl, size = 56.dp)

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = product.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when {
                            product.lastStatus != "ok" -> StatusTag(
                                text = product.lastStatus.replaceFirstChar { it.uppercase() },
                                containerColor = extended.warningContainer,
                                contentColor = extended.warningOnContainer
                            )
                            targetMet -> StatusTag(
                                text = "Target Met",
                                containerColor = extended.successContainer,
                                contentColor = extended.successOnContainer
                            )
                            !product.isTrackingActive -> StatusTag(
                                text = "Paused",
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            else -> StatusTag(
                                text = "Tracking",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Text(
                            text = formatRelativeTime(product.lastCheckedAt),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatInr(product.currentPrice),
                        style = PriceCardTextStyle,
                        color = if (targetMet) extended.successOnContainer else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Goal ${formatInr(product.targetPrice)}",
                        style = MonoMetricTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Watched size availability pills
            val watchedSizes = product.watchedSizeOptions
            if (watchedSizes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    watchedSizes.forEach { size ->
                        StatusTag(
                            text = "Size ${size.label} • ${if (size.inStock) "In Stock" else "Out of Stock"}",
                            containerColor = if (size.inStock) extended.successContainer else MaterialTheme.colorScheme.errorContainer,
                            contentColor = if (size.inStock) extended.successOnContainer else MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    if (product.alertPriceDropOnlyForSelectedSizes) {
                        StatusTag(
                            text = "Drops: Selected Size Only",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            // Target proximity bar
            if (product.currentPrice > 0 && product.targetPrice > 0) {
                Spacer(modifier = Modifier.height(10.dp))
                val progress = if (targetMet) {
                    1f
                } else {
                    (product.targetPrice.toFloat() / product.currentPrice.toFloat()).coerceIn(0.15f, 0.98f)
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = if (targetMet) extended.success else MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onCheckNow,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("quick_check_${product.id}")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Check")
                }

                TextButton(
                    onClick = onManualAlert,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("quick_alert_${product.id}")
                ) {
                    Icon(
                        Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = extended.success,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Alert", color = extended.successOnContainer)
                }

                TextButton(
                    onClick = onTestDrop,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("quick_drop_${product.id}")
                ) {
                    Icon(
                        Icons.Outlined.TrendingDown,
                        contentDescription = null,
                        tint = extended.warning,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Test Drop", color = extended.warningOnContainer)
                }
            }
        }
    }
}

@Composable
private fun EmptyWatchlistCard(
    serverUrl: String,
    onAddClick: () -> Unit,
    onOpenServerSettings: () -> Unit
) {
    val extended = LocalDropPulseColors.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extended.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_watchlist_1796544907889),
                contentDescription = stringResource(R.string.cd_empty_watchlist),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Start Tracking Flipkart Deals",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Paste any Flipkart listing URL and target price. Your Node.js server ($serverUrl) will monitor prices every minute and push instant alerts.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onAddClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("empty_add_product_button")
                ) {
                    Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Track Item")
                }
                OutlinedButton(
                    onClick = onOpenServerSettings,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("empty_server_settings_button")
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Server")
                }
            }
        }
    }
}
