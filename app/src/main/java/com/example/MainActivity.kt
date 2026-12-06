package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.notifications.DropNotificationHelper
import com.example.ui.TrackerViewModel
import com.example.ui.screens.AddProductSheet
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.ProductDetailScreen
import com.example.ui.screens.ServerScreen
import com.example.ui.screens.WatchlistScreen
import com.example.ui.theme.DropPulseTheme
import kotlinx.coroutines.flow.MutableStateFlow

private const val ROUTE_WATCHLIST = "watchlist"
private const val ROUTE_ALERTS = "alerts"
private const val ROUTE_SERVER = "server"
private const val ROUTE_PRODUCT_DETAIL = "product/{productId}"

private data class NavDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TopLevelDestinations = listOf(
    NavDestination(
        route = ROUTE_WATCHLIST,
        labelRes = R.string.nav_watchlist,
        selectedIcon = Icons.Filled.TrendingDown,
        unselectedIcon = Icons.Outlined.TrendingDown,
        testTag = "nav_watchlist"
    ),
    NavDestination(
        route = ROUTE_ALERTS,
        labelRes = R.string.nav_alerts,
        selectedIcon = Icons.Filled.Notifications,
        unselectedIcon = Icons.Outlined.Notifications,
        testTag = "nav_alerts"
    ),
    NavDestination(
        route = ROUTE_SERVER,
        labelRes = R.string.nav_server,
        selectedIcon = Icons.Filled.Dns,
        unselectedIcon = Icons.Outlined.Dns,
        testTag = "nav_server"
    )
)

class MainActivity : ComponentActivity() {

    private val deepLinkProductId = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleDeepLink(intent)

        setContent {
            DropPulseTheme {
                DropPulseApp(
                    deepLinkProductIdFlow = deepLinkProductId,
                    onDeepLinkConsumed = { deepLinkProductId.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDeepLink(intent)
    }

    private fun handleDeepLink(intent: Intent?) {
        val productId = intent?.getStringExtra(DropNotificationHelper.EXTRA_PRODUCT_ID)
        if (!productId.isNullOrBlank()) {
            deepLinkProductId.value = productId
        }
    }
}

@Composable
private fun DropPulseApp(
    deepLinkProductIdFlow: MutableStateFlow<String?>,
    onDeepLinkConsumed: () -> Unit,
    viewModel: TrackerViewModel = viewModel()
) {
    val navController = rememberNavController()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingDeepLink by deepLinkProductIdFlow.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showAddSheet by remember { mutableStateOf(false) }
    var hasNotifPermission by remember {
        mutableStateOf(viewModel.notificationHelper.hasNotificationPermission())
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted || viewModel.notificationHelper.hasNotificationPermission()
    }

    val requestNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            hasNotifPermission = true
        }
    }

    // Collect one-shot messages for snackbars
    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Navigate directly to product detail when opened from a price-drop notification
    LaunchedEffect(pendingDeepLink) {
        val targetId = pendingDeepLink
        if (!targetId.isNullOrBlank()) {
            navController.navigate("product/$targetId") {
                launchSingleTop = true
            }
            onDeepLinkConsumed()
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isTopLevel = currentRoute in TopLevelDestinations.map { it.route }

    val navigateTopLevel: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                if (currentRoute == ROUTE_WATCHLIST) {
                    ExtendedFloatingActionButton(
                        onClick = { showAddSheet = true },
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = stringResource(R.string.cd_add_product)
                            )
                        },
                        text = { Text(stringResource(R.string.action_track_item)) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_add_product")
                    )
                }
            },
            bottomBar = {
                if (isTopLevel && !useNavRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        TopLevelDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    NavIconWithBadge(
                                        icon = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        label = stringResource(dest.labelRes),
                                        badgeCount = if (dest.route == ROUTE_ALERTS) state.unreadAlertCount else 0
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTopLevel && useNavRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        TopLevelDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    NavIconWithBadge(
                                        icon = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        label = stringResource(dest.labelRes),
                                        badgeCount = if (dest.route == ROUTE_ALERTS) state.unreadAlertCount else 0
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_WATCHLIST
                    ) {
                        composable(ROUTE_WATCHLIST) {
                            WatchlistScreen(
                                state = state,
                                hasNotificationPermission = hasNotifPermission,
                                onRequestNotificationPermission = requestNotifications,
                                onProductClick = { id ->
                                    navController.navigate("product/$id")
                                },
                                onAddClick = { showAddSheet = true },
                                onOpenServerSettings = { navigateTopLevel(ROUTE_SERVER) },
                                onRefreshClick = viewModel::refreshNow,
                                onSearchChange = viewModel::setSearchQuery,
                                onFilterSelect = viewModel::setFilter,
                                onQuickCheck = viewModel::checkProductNow,
                                onQuickManualAlert = { id -> viewModel.triggerManualAlert(id) },
                                onQuickTestDrop = { id -> viewModel.simulatePriceDrop(id) }
                            )
                        }

                        composable(ROUTE_ALERTS) {
                            AlertsScreen(
                                alerts = state.alerts,
                                unreadCount = state.unreadAlertCount,
                                onAlertClick = { productId ->
                                    if (productId.isNotBlank()) {
                                        navController.navigate("product/$productId")
                                    }
                                },
                                onMarkAllRead = viewModel::markAllAlertsRead,
                                onClearAll = viewModel::clearAlerts
                            )
                        }

                        composable(ROUTE_SERVER) {
                            ServerScreen(
                                state = state,
                                hasNotificationPermission = hasNotifPermission,
                                onRequestNotificationPermission = requestNotifications,
                                onTestAndSaveUrl = viewModel::testAndSaveServerUrl,
                                onPollIntervalChange = viewModel::updatePollInterval,
                                onToggleSse = viewModel::toggleSseEnabled,
                                onUpdateServerSchedule = viewModel::updateServerSchedule,
                                onScrapeAllNow = viewModel::scrapeAllOnServer
                            )
                        }

                        composable(
                            route = ROUTE_PRODUCT_DETAIL,
                            arguments = listOf(navArgument("productId") { type = NavType.StringType })
                        ) { entry ->
                            val productId = entry.arguments?.getString("productId").orEmpty()
                            val productFlow = remember(productId) { viewModel.observeProduct(productId) }
                            val product by productFlow.collectAsStateWithLifecycle(initialValue = null)

                            ProductDetailScreen(
                                product = product,
                                isBusy = state.busyProductIds.contains(productId),
                                onBack = { navController.popBackStack() },
                                onUpdateTarget = { target -> viewModel.updateTargetPrice(productId, target) },
                                onUpdateCurrentPrice = { price -> viewModel.updateCurrentPriceManually(productId, price) },
                                onToggleAnyDrop = { enabled -> viewModel.toggleAlertOnAnyDrop(productId, enabled) },
                                onToggleTracking = { active -> viewModel.toggleTrackingActive(productId, active) },
                                onToggleWatchedSize = { sizeLabel ->
                                    product?.let { viewModel.toggleWatchedSize(it, sizeLabel) }
                                },
                                onAddCustomSize = { label, inStock ->
                                    product?.let { viewModel.addCustomSize(it, label, inStock) }
                                },
                                onToggleAlertOnBackInStock = { enabled ->
                                    viewModel.toggleAlertOnSizeBackInStock(productId, enabled)
                                },
                                onTogglePriceDropOnlyForSelectedSizes = { enabled ->
                                    viewModel.togglePriceDropOnlyForSelectedSizes(productId, enabled)
                                },
                                onSimulateRestock = { sizeLabel ->
                                    viewModel.simulateSizeRestock(productId, sizeLabel)
                                },
                                onCheckNow = { viewModel.checkProductNow(productId) },
                                onTriggerManualAlert = { note -> viewModel.triggerManualAlert(productId, note) },
                                onSimulateDrop = { drop -> viewModel.simulatePriceDrop(productId, drop) },
                                onDelete = {
                                    viewModel.deleteProduct(productId) {
                                        navController.popBackStack()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        AddProductSheet(
            isSubmitting = state.isAddingProduct,
            onDismiss = { showAddSheet = false },
            onSubmit = { url, target, title, initialPrice, selectedSizes, anyDrop, restockAlert, priceOnlySelectedSizes ->
                viewModel.addProduct(
                    url = url,
                    targetPrice = target,
                    title = title,
                    initialPrice = initialPrice,
                    selectedSizes = selectedSizes,
                    alertOnAnyDrop = anyDrop,
                    alertOnSizeBackInStock = restockAlert,
                    alertPriceDropOnlyForSelectedSizes = priceOnlySelectedSizes
                ) { createdId ->
                    showAddSheet = false
                    navController.navigate("product/$createdId")
                }
            }
        )
    }
}

@Composable
private fun NavIconWithBadge(
    icon: ImageVector,
    label: String,
    badgeCount: Int
) {
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (badgeCount > 99) "99+" else badgeCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = label)
    }
}
