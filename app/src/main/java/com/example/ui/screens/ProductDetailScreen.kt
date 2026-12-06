package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.TrackedProduct
import com.example.ui.components.PriceHistoryChart
import com.example.ui.components.PriceMetricTile
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.SizeAvailabilityCard
import com.example.ui.components.StatusTag
import com.example.ui.components.formatInr
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.LocalDropPulseColors
import com.example.ui.theme.PriceHeroTextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductDetailScreen(
    product: TrackedProduct?,
    isBusy: Boolean,
    onBack: () -> Unit,
    onUpdateTarget: (Int) -> Unit,
    onUpdateCurrentPrice: (Int) -> Unit,
    onToggleAnyDrop: (Boolean) -> Unit,
    onToggleTracking: (Boolean) -> Unit,
    onToggleWatchedSize: (String) -> Unit,
    onAddCustomSize: (label: String, inStock: Boolean) -> Unit,
    onToggleAlertOnBackInStock: (Boolean) -> Unit,
    onTogglePriceDropOnlyForSelectedSizes: (Boolean) -> Unit,
    onSimulateRestock: (String?) -> Unit,
    onCheckNow: () -> Unit,
    onTriggerManualAlert: (String?) -> Unit,
    onSimulateDrop: (Int?) -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val extended = LocalDropPulseColors.current
    var showDeleteDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Product Details", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    if (product != null) {
                        IconButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(product.url)))
                                }
                            },
                            modifier = Modifier.testTag("detail_open_flipkart_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = stringResource(R.string.action_open_flipkart)
                            )
                        }
                        IconButton(
                            onClick = { showDeleteDialog = true },
                            modifier = Modifier.testTag("detail_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        if (product == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Product not found or removed.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Scaffold
        }

        var targetInput by remember(product.id, product.targetPrice) {
            mutableStateOf(product.targetPrice.toString())
        }
        var manualPriceInput by remember(product.id, product.currentPrice) {
            mutableStateOf(product.currentPrice.toString())
        }
        var customAlertNote by remember(product.id) { mutableStateOf("") }
        var customDropAmount by remember(product.id) { mutableStateOf("") }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Hero card
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extended.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                ProductThumbnail(imageUrl = product.imageUrl, size = 72.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = product.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (product.isTargetMet) {
                                            StatusTag(
                                                text = "Target Met",
                                                containerColor = extended.successContainer,
                                                contentColor = extended.successOnContainer
                                            )
                                        }
                                        if (product.deltaPercentFromMrp > 0) {
                                            StatusTag(
                                                text = "${product.deltaPercentFromMrp}% off MRP",
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Column {
                                    Text(
                                        text = "CURRENT PRICE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatInr(product.currentPrice),
                                        style = PriceHeroTextStyle,
                                        color = if (product.isTargetMet) extended.successOnContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "Last checked ${formatRelativeTime(product.lastCheckedAt)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (product.mrp > product.currentPrice) {
                                        Text(
                                            text = "MRP ${formatInr(product.mrp)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            if (!product.lastErrorMessage.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = extended.warningContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.WarningAmber,
                                            contentDescription = null,
                                            tint = extended.warningOnContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = product.lastErrorMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = extended.warningOnContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4 Metric Tiles
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PriceMetricTile(
                            label = "Lowest",
                            value = formatInr(product.lowestPrice),
                            highlightColor = extended.successOnContainer,
                            modifier = Modifier.weight(1f)
                        )
                        PriceMetricTile(
                            label = "Average",
                            value = formatInr(product.averagePrice),
                            modifier = Modifier.weight(1f)
                        )
                        PriceMetricTile(
                            label = "Highest",
                            value = formatInr(product.highestPrice),
                            modifier = Modifier.weight(1f)
                        )
                        PriceMetricTile(
                            label = "Target",
                            value = formatInr(product.targetPrice),
                            highlightColor = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Interactive Price History Graph
                item {
                    PriceHistoryChart(
                        history = product.priceHistory,
                        targetPrice = product.targetPrice,
                        currentPrice = product.currentPrice
                    )
                }

                // Sophisticated Size Availability & Restock Alert Rules
                item {
                    SizeAvailabilityCard(
                        product = product,
                        isBusy = isBusy,
                        onToggleWatchedSize = onToggleWatchedSize,
                        onAddCustomSize = onAddCustomSize,
                        onToggleAlertOnBackInStock = onToggleAlertOnBackInStock,
                        onTogglePriceDropOnlyForSelectedSizes = onTogglePriceDropOnlyForSelectedSizes,
                        onSimulateRestock = onSimulateRestock
                    )
                }

                // Manual Alert Triggers & Live Check Card
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extended.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Manual Alert Triggers & Price Check",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Run an immediate live scrape, send a manual push notification to this phone, or simulate a price drop below your threshold.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            OutlinedButton(
                                onClick = onCheckNow,
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("detail_check_now_button")
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                } else {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(stringResource(R.string.action_check_now))
                            }

                            OutlinedTextField(
                                value = customAlertNote,
                                onValueChange = { customAlertNote = it },
                                label = { Text("Custom manual alert message (optional)") },
                                placeholder = { Text("e.g. Flash sale check — grab now!") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("detail_manual_alert_note")
                            )

                            Button(
                                onClick = {
                                    onTriggerManualAlert(customAlertNote.trim().takeIf { it.isNotEmpty() })
                                    customAlertNote = ""
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("detail_manual_alert_button")
                            ) {
                                Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Send Manual Push Alert Now")
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = customDropAmount,
                                    onValueChange = { customDropAmount = it.filter(Char::isDigit) },
                                    label = { Text("Drop ₹ (auto)") },
                                    prefix = { Text("₹") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("detail_simulate_amount_input")
                                )
                                Button(
                                    onClick = {
                                        onSimulateDrop(customDropAmount.toIntOrNull()?.takeIf { it > 0 })
                                        customDropAmount = ""
                                    },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = extended.warningContainer,
                                        contentColor = extended.warningOnContainer
                                    ),
                                    modifier = Modifier
                                        .height(54.dp)
                                        .testTag("detail_simulate_drop_button")
                                ) {
                                    Icon(Icons.Outlined.TrendingDown, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Test Drop")
                                }
                            }
                        }
                    }
                }

                // Target Threshold & Tracking Settings Card
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extended.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Threshold & Tracking Rules",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = targetInput,
                                    onValueChange = { targetInput = it.filter(Char::isDigit) },
                                    label = { Text("Target Threshold (₹)") },
                                    prefix = { Text("₹") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("detail_target_input")
                                )
                                Button(
                                    onClick = {
                                        targetInput.toIntOrNull()?.takeIf { it > 0 }?.let(onUpdateTarget)
                                    },
                                    enabled = !isBusy && (targetInput.toIntOrNull() ?: 0) > 0,
                                    modifier = Modifier
                                        .height(54.dp)
                                        .testTag("detail_save_target_button")
                                ) {
                                    Text("Save")
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = manualPriceInput,
                                    onValueChange = { manualPriceInput = it.filter(Char::isDigit) },
                                    label = { Text("Manual Price Override (₹)") },
                                    prefix = { Text("₹") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("detail_manual_price_input")
                                )
                                OutlinedButton(
                                    onClick = {
                                        manualPriceInput.toIntOrNull()?.takeIf { it > 0 }?.let(onUpdateCurrentPrice)
                                    },
                                    enabled = !isBusy && (manualPriceInput.toIntOrNull() ?: 0) > 0,
                                    modifier = Modifier
                                        .height(54.dp)
                                        .testTag("detail_save_manual_price_button")
                                ) {
                                    Text("Record")
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Alert on any price drop", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Notify whenever price dips below the previous observation",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = product.alertOnAnyDrop,
                                    onCheckedChange = onToggleAnyDrop,
                                    modifier = Modifier.testTag("detail_any_drop_switch")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Active background tracking", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Include in the Node.js server's automatic scrape cycle",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = product.isTrackingActive,
                                    onCheckedChange = onToggleTracking,
                                    modifier = Modifier.testTag("detail_tracking_active_switch")
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Remove tracked item?") },
            text = { Text("This deletes the product and its price history from your DropPulse server.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDelete()
                    }
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
