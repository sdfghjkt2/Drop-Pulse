package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.TrackerUiState
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.components.PriceMetricTile
import com.example.ui.components.formatClockTime
import com.example.ui.theme.LocalDropPulseColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun ServerScreen(
    state: TrackerUiState,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onTestAndSaveUrl: (String) -> Unit,
    onPollIntervalChange: (Int) -> Unit,
    onToggleSse: (Boolean) -> Unit,
    onUpdateServerSchedule: (intervalSeconds: Int?, autoScrapeEnabled: Boolean?) -> Unit,
    onScrapeAllNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val extended = LocalDropPulseColors.current
    var urlInput by remember(state.config.serverUrl) { mutableStateOf(state.config.serverUrl) }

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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Node.js Server",
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = "Scraper backend, SSE stream & dashboard",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ConnectionStatusPill(
                        status = state.connectionStatus,
                        pollSeconds = state.config.pollIntervalSeconds,
                        onClick = { onTestAndSaveUrl(urlInput) }
                    )
                }
            }

            // Server URL Configuration Card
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
                            text = "Server Endpoint",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Connected by default to your published FlipDip server (https://flipdip.ai.studio). Switch to a local Node.js instance anytime.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            label = { Text("DropPulse Server URL") },
                            placeholder = { Text("https://flipdip.ai.studio") },
                            leadingIcon = { Icon(Icons.Outlined.Dns, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("server_url_input")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AssistChip(
                                onClick = { urlInput = "https://flipdip.ai.studio" },
                                label = { Text("FlipDip Cloud (flipdip.ai.studio)") },
                                modifier = Modifier.testTag("preset_cloud_chip")
                            )
                            AssistChip(
                                onClick = { urlInput = "http://10.0.2.2:3000" },
                                label = { Text("Emulator (10.0.2.2:3000)") },
                                modifier = Modifier.testTag("preset_emulator_chip")
                            )
                            AssistChip(
                                onClick = { urlInput = "http://127.0.0.1:3000" },
                                label = { Text("Localhost (127.0.0.1:3000)") },
                                modifier = Modifier.testTag("preset_localhost_chip")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onTestAndSaveUrl(urlInput) },
                                enabled = !state.isTestingConnection && urlInput.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("server_connect_button")
                            ) {
                                if (state.isTestingConnection) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                } else {
                                    Icon(Icons.Filled.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text("Test & Save")
                            }

                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val clean = urlInput.trim().ifEmpty { state.config.serverUrl }
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(clean)))
                                    }
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("server_open_dashboard_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Dashboard")
                            }
                        }
                    }
                }
            }

            // Android Sync & Push Settings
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
                            text = "App Polling & Live Push Stream",
                            style = MaterialTheme.typography.titleMedium
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Real-time SSE Push Stream", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Receive instant price-drop notifications from /api/events",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.config.sseEnabled,
                                onCheckedChange = onToggleSse,
                                modifier = Modifier.testTag("server_sse_switch")
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Periodic App Polling Interval (Next in ${state.secondsUntilNextPoll}s)",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(15, 30, 60, 180).forEach { sec ->
                                    val label = if (sec < 60) "${sec}s" else "${sec / 60}m"
                                    FilterChip(
                                        selected = state.config.pollIntervalSeconds == sec,
                                        onClick = { onPollIntervalChange(sec) },
                                        label = { Text(label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        modifier = Modifier.testTag("app_poll_${sec}s")
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Android System Notifications", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (hasNotificationPermission) "Granted — price drops appear immediately" else "Permission needed to display alerts",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!hasNotificationPermission) {
                                Button(
                                    onClick = onRequestNotificationPermission,
                                    modifier = Modifier.testTag("server_grant_notif_button")
                                ) {
                                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Allow")
                                }
                            } else {
                                Text(
                                    text = "Enabled",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = extended.successOnContainer
                                )
                            }
                        }
                    }
                }
            }

            // Remote Node.js Scheduler Controls
            item {
                val status = state.serverStatus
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
                            text = "Remote Node.js Scraper Scheduler",
                            style = MaterialTheme.typography.titleMedium
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PriceMetricTile(
                                label = "SSE Clients",
                                value = (status?.connectedSseClients ?: 0).toString(),
                                modifier = Modifier.weight(1f)
                            )
                            PriceMetricTile(
                                label = "Active Items",
                                value = (status?.activeCount ?: 0).toString(),
                                modifier = Modifier.weight(1f)
                            )
                            PriceMetricTile(
                                label = "Scrape Cycle",
                                value = "${status?.intervalSeconds ?: 60}s",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Server Auto-Scraping", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Background Flipkart checking inside Node.js",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = status?.autoScrapeEnabled ?: true,
                                onCheckedChange = { enabled ->
                                    onUpdateServerSchedule(null, enabled)
                                },
                                modifier = Modifier.testTag("remote_autoscrape_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(15, 30, 60, 300).forEach { sec ->
                                val label = if (sec < 60) "${sec}s" else "${sec / 60}m"
                                FilterChip(
                                    selected = (status?.intervalSeconds ?: 60) == sec,
                                    onClick = { onUpdateServerSchedule(sec, null) },
                                    label = { Text("Server $label") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ),
                                    modifier = Modifier.testTag("remote_interval_${sec}s")
                                )
                            }
                        }

                        Button(
                            onClick = onScrapeAllNow,
                            enabled = !state.isSyncing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("server_scrape_all_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Trigger Server Scrape All Now")
                        }
                    }
                }
            }

            // Live Server Logs Terminal
            item {
                val logs = state.serverStatus?.recentLogs.orEmpty()
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = extended.logTerminalBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "LIVE NODE.JS SCRAPER LOGS",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF94A3B8)
                        )
                        if (logs.isEmpty()) {
                            Text(
                                text = "Connect to your Node.js server to view live scraper logs…",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                color = extended.logTerminalText.copy(alpha = 0.7f)
                            )
                        } else {
                            logs.take(15).forEach { entry ->
                                val color = when (entry.level) {
                                    "success" -> Color(0xFF34D399)
                                    "warn" -> Color(0xFFFBBF24)
                                    else -> Color(0xFF93C5FD)
                                }
                                Text(
                                    text = "[${formatClockTime(entry.timestamp)}] ${entry.message}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                    color = color
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
