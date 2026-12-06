package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.model.SizeOption
import com.example.data.model.TrackedProduct
import com.example.ui.theme.LocalDropPulseColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SizeAvailabilityCard(
    product: TrackedProduct,
    isBusy: Boolean,
    onToggleWatchedSize: (String) -> Unit,
    onAddCustomSize: (label: String, inStock: Boolean) -> Unit,
    onToggleAlertOnBackInStock: (Boolean) -> Unit,
    onTogglePriceDropOnlyForSelectedSizes: (Boolean) -> Unit,
    onSimulateRestock: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalDropPulseColors.current
    var newSizeLabel by remember(product.id) { mutableStateOf("") }
    var newSizeInStock by remember(product.id) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extended.border),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Size Availability & Smart Alerts",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Tap any listed size to watch it. Unavailable sizes will ping you the moment they restock.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Legend row
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendDot(color = extended.success, label = "In Stock")
                LegendDot(color = MaterialTheme.colorScheme.error, label = "Unavailable")
                LegendDot(color = MaterialTheme.colorScheme.secondary, label = "Watched")
            }

            // Size chips grid
            if (product.sizes.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, extended.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No sizes were detected from Flipkart yet. Add a size below (like M, L, or UK 8) to watch for restocks and size-specific deals.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    product.sizes.forEach { sizeOption ->
                        SizeChipItem(
                            size = sizeOption,
                            isWatched = product.isSizeWatched(sizeOption.label),
                            enabled = !isBusy,
                            onClick = { onToggleWatchedSize(sizeOption.label) }
                        )
                    }
                }
            }

            // Add custom size row
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newSizeLabel,
                        onValueChange = { newSizeLabel = it.take(18) },
                        label = { Text("Add size (M, XL, UK 9)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_custom_size_input")
                    )
                    OutlinedButton(
                        onClick = {
                            val trimmed = newSizeLabel.trim()
                            if (trimmed.isNotEmpty()) {
                                onAddCustomSize(trimmed, newSizeInStock)
                                newSizeLabel = ""
                            }
                        },
                        enabled = !isBusy && newSizeLabel.isNotBlank(),
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("detail_add_size_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Watch")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !newSizeInStock,
                        onClick = { newSizeInStock = false },
                        label = { Text("Currently Unavailable") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier.testTag("custom_size_unavailable_chip")
                    )
                    FilterChip(
                        selected = newSizeInStock,
                        onClick = { newSizeInStock = true },
                        label = { Text("Currently In Stock") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = extended.successContainer,
                            selectedLabelColor = extended.successOnContainer
                        ),
                        modifier = Modifier.testTag("custom_size_instock_chip")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            // Sophisticated Alert Rules
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Back-in-stock size alerts",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Ping me immediately when any watched unavailable size returns in stock",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = product.alertOnSizeBackInStock,
                    onCheckedChange = onToggleAlertOnBackInStock,
                    modifier = Modifier.testTag("detail_restock_alert_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Price drops only for my selected size(s)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = if (product.alertPriceDropOnlyForSelectedSizes) {
                            "Only notifies price drops when at least one selected size is in stock"
                        } else {
                            "Notifies price drops on this product even if your size is out of stock"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = product.alertPriceDropOnlyForSelectedSizes,
                    onCheckedChange = onTogglePriceDropOnlyForSelectedSizes,
                    modifier = Modifier.testTag("detail_size_scoped_price_switch")
                )
            }

            // Test Size Restock Trigger Button
            val firstUnavailableWatched = product.watchedSizeOptions.firstOrNull { !it.inStock }?.label
                ?: product.selectedSizes.firstOrNull()
            Button(
                onClick = { onSimulateRestock(firstUnavailableWatched) },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("detail_simulate_restock_button")
            ) {
                Icon(Icons.Filled.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (firstUnavailableWatched != null) {
                        "Test Size $firstUnavailableWatched Back-in-Stock Alert"
                    } else {
                        "Test Size Restock Alert"
                    }
                )
            }
        }
    }
}

@Composable
private fun SizeChipItem(
    size: SizeOption,
    isWatched: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val extended = LocalDropPulseColors.current
    val bg = when {
        isWatched -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.background
    }
    val borderColor = when {
        isWatched -> MaterialTheme.colorScheme.secondary
        else -> extended.border
    }
    val dotColor = if (size.inStock) extended.success else MaterialTheme.colorScheme.error

    Surface(
        modifier = Modifier
            .defaultMinSize(minHeight = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("size_chip_${size.label.lowercase()}"),
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(if (isWatched) 1.5.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(dotColor, CircleShape)
            )
            Text(
                text = size.label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    textDecoration = if (size.inStock) TextDecoration.None else TextDecoration.LineThrough
                ),
                color = if (isWatched) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            Text(
                text = if (size.inStock) "In" else "Out",
                style = MaterialTheme.typography.labelSmall,
                color = if (size.inStock) extended.successOnContainer else MaterialTheme.colorScheme.error
            )
            if (isWatched) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Watched size",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun LegendDot(
    color: androidx.compose.ui.graphics.Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
