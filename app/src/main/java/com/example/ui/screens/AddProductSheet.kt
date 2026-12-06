package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddProductSheet(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (url: String, targetPrice: Int, title: String?, initialPrice: Int?, alertOnAnyDrop: Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var url by remember { mutableStateOf("") }
    var targetPriceText by remember { mutableStateOf("") }
    var fallbackPriceText by remember { mutableStateOf("") }
    var customTitle by remember { mutableStateOf("") }
    var alertOnAnyDrop by remember { mutableStateOf(true) }
    var validationError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Track a Flipkart Listing",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Your Node.js server scrapes the live Flipkart listing immediately and watches it on every scheduled cycle.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = url,
                onValueChange = {
                    url = it
                    validationError = null
                },
                label = { Text("Flipkart Product URL *") },
                placeholder = { Text("https://www.flipkart.com/...") },
                leadingIcon = { Icon(Icons.Outlined.Link, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_url_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = targetPriceText,
                    onValueChange = {
                        targetPriceText = it.filter(Char::isDigit)
                        validationError = null
                    },
                    label = { Text("Target Price (₹) *") },
                    placeholder = { Text("24999") },
                    prefix = { Text("₹") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("add_target_price_input")
                )

                OutlinedTextField(
                    value = fallbackPriceText,
                    onValueChange = { fallbackPriceText = it.filter(Char::isDigit) },
                    label = { Text("Fallback Price") },
                    placeholder = { Text("Auto") },
                    prefix = { Text("₹") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("add_fallback_price_input")
                )
            }

            OutlinedTextField(
                value = customTitle,
                onValueChange = { customTitle = it },
                label = { Text("Custom Title (optional)") },
                placeholder = { Text("Auto-extracted from Flipkart") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_title_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Alert on any price drop",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Push notify even before reaching your target threshold",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = alertOnAnyDrop,
                    onCheckedChange = { alertOnAnyDrop = it },
                    modifier = Modifier.testTag("add_any_drop_switch")
                )
            }

            if (validationError != null) {
                Text(
                    text = validationError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    val trimmedUrl = url.trim()
                    val isFlipkart = trimmedUrl.contains("flipkart.com", ignoreCase = true) ||
                        trimmedUrl.contains("fkrt.it", ignoreCase = true)
                    val target = targetPriceText.toIntOrNull()
                    when {
                        !isFlipkart -> validationError = "Enter a valid Flipkart product URL (flipkart.com or fkrt.it)."
                        target == null || target <= 0 -> validationError = "Enter a valid positive target price in ₹."
                        else -> {
                            onSubmit(
                                trimmedUrl,
                                target,
                                customTitle.trim().takeIf { it.isNotEmpty() },
                                fallbackPriceText.toIntOrNull()?.takeIf { it > 0 },
                                alertOnAnyDrop
                            )
                        }
                    }
                },
                enabled = !isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("add_submit_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Scraping Flipkart…")
                } else {
                    Text("Add & Start Tracking")
                }
            }
        }
    }
}
