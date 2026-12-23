package com.example.awancoalledger

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.os.Build
import android.app.AlarmManager
import android.content.Context
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.awancoalledger.data.LedgerDatabase
import com.example.awancoalledger.data.LedgerRepository
import com.example.awancoalledger.data.SettingsRepository
import com.example.awancoalledger.ui.screens.LedgerDetailScreen
import com.example.awancoalledger.ui.screens.PartiesScreen
import com.example.awancoalledger.ui.screens.HomeScreen
import com.example.awancoalledger.ui.screens.ExpensesScreen
import com.example.awancoalledger.ui.screens.LockScreen
import com.example.awancoalledger.ui.screens.SettingsScreen
import com.example.awancoalledger.ui.screens.RemindersScreen
import com.example.awancoalledger.ui.screens.InventoryScreen
import com.example.awancoalledger.ui.screens.StockDetailScreen
import com.example.awancoalledger.ui.screens.FoldersScreen
import com.example.awancoalledger.ui.screens.NotesScreen
import com.example.awancoalledger.ui.screens.NoteEditorScreen
import com.example.awancoalledger.ui.screens.OilCycleDetailScreen
import com.example.awancoalledger.ui.screens.VehicleTrackerScreen
import com.example.awancoalledger.utils.ReminderScheduler
import com.example.awancoalledger.utils.NotificationHelper
import com.example.awancoalledger.ui.components.DockBackdrop
import com.example.awancoalledger.ui.components.DockTabItem
import com.example.awancoalledger.ui.components.IOSAlertDialog
import com.example.awancoalledger.ui.components.IOSDialogButton
import com.example.awancoalledger.ui.components.LiquidGlassBottomBar
import com.example.awancoalledger.ui.components.LocalAppBackdrop
import com.example.awancoalledger.ui.components.LocalGlassIntensity
import com.example.awancoalledger.ui.components.LocalLiquidGlassEnabled
import com.example.awancoalledger.ui.components.LocalNavBarGlass
import com.example.awancoalledger.ui.components.LocalPageBackdrop
import com.example.awancoalledger.ui.components.PopupTapOriginTracker
import com.example.awancoalledger.ui.components.backdrop.backdrops.LayerBackdrop
import com.example.awancoalledger.ui.components.backdrop.backdrops.layerBackdrop
import com.example.awancoalledger.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.example.awancoalledger.ui.components.backdrop.backdrops.rememberSnapshotBackdrop
import com.example.awancoalledger.ui.components.backdrop.backdrops.snapshotBackdropSource
import com.example.awancoalledger.ui.components.isGlassSupported
import com.example.awancoalledger.ui.components.rememberDockBackdrop
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import com.example.awancoalledger.ui.theme.AwanCoalLedgerTheme
import com.example.awancoalledger.ui.theme.DarkBg
import com.example.awancoalledger.ui.theme.PrimaryBlue
import com.example.awancoalledger.ui.theme.SurfaceColor
import com.example.awancoalledger.viewmodel.LedgerViewModelFactory
import androidx.compose.animation.*

import dev.chrisbanes.haze.*
import androidx.compose.animation.core.*

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        val database = LedgerDatabase.getDatabase(this)
        val repository = LedgerRepository(database.ledgerDao())
        val settingsRepository = SettingsRepository(this)
        val scheduler = ReminderScheduler(this)
        
        // Firebase & Sync
        val firebaseManager = com.example.awancoalledger.data.FirebaseManager()
        val syncManager = com.example.awancoalledger.data.SyncManager(
            this,
            firebaseManager.firestore,
            repository,
            database,
            firebaseManager,
            settingsRepository
        )
        
        val factory = LedgerViewModelFactory(repository, settingsRepository, scheduler, firebaseManager, syncManager)
        
        // Initialize Notifications
        val notificationHelper = NotificationHelper(this)
        notificationHelper.initNotificationChannels()
        
        // Request Permissions
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
        
        // Exact Alarm Permission for Android 12+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!alarmManager.canScheduleExactAlarms()) {
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.fromParts("package", packageName, null)
                }
                startActivity(intent)
            }
        }

        // Enable Edge-to-Edge
        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            val settingsViewModel: com.example.awancoalledger.viewmodel.features.SettingsViewModel = viewModel(factory = factory)
            val authViewModel: com.example.awancoalledger.viewmodel.features.AuthViewModel = viewModel(factory = factory)
            val isDarkMode by settingsViewModel.isDarkMode.collectAsState()
            val accentColorHex by settingsViewModel.accentColorHex.collectAsState()
            val liquidGlass by settingsViewModel.isLiquidGlassEnabled.collectAsState()
            val glassIntensity by settingsViewModel.liquidGlassIntensity.collectAsState()

            AwanCoalLedgerTheme(darkTheme = isDarkMode, accentColorHex = accentColorHex) {
                val windowBackground = MaterialTheme.colorScheme.background
                val paintBackdrop: ContentDrawScope.() -> Unit = remember(windowBackground) {
                    {
                        drawRect(windowBackground)
                        drawContent()
                    }
                }
                val appBackdrop = rememberLayerBackdrop(onDraw = paintBackdrop)
                PopupTapOriginTracker()
                CompositionLocalProvider(
                    LocalLiquidGlassEnabled provides liquidGlass,
                    LocalNavBarGlass provides liquidGlass,
                    LocalGlassIntensity provides glassIntensity,
                    LocalAppBackdrop provides appBackdrop,
                ) {
                val isLocked by settingsViewModel.isLocked.collectAsState()
                val ownerName by settingsViewModel.ownerName.collectAsState()
                val biometricsEnabled by settingsViewModel.isBiometricsEnabled.collectAsState()
                
                val needsRestart by authViewModel.needsRestart.collectAsState()
                
                if (needsRestart) {
                    IOSAlertDialog(
                        onDismissRequest = { /* Force restart */ },
                        title = "Sync Successful",
                        message = "Your data has been restored from the cloud. A restart is required to load the new database records.",
                        buttons = {
                            IOSDialogButton(
                                text = "Restart Now",
                                color = com.example.awancoalledger.ui.theme.PrimaryBlue,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                isLast = true,
                                onClick = {
                                    val intent = packageManager.getLaunchIntentForPackage(packageName)
                                    intent?.addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
                                    startActivity(intent)
                                    finishAffinity()
                                }
                            )
                        }
                    )
                }

                if (isLocked) {
                    LockScreen(
                        onUnlock = { pin -> settingsViewModel.unlock(pin) },
                        ownerName = ownerName,
                        biometricEnabled = biometricsEnabled,
                        onBiometricTrigger = {
                            showBiometricPrompt {
                                settingsViewModel.unlockWithBiometrics()
                            }
                        }
                    )
                } else {
                    MainAppContainer(factory, appBackdrop)
                }
                }
            }
        }
    }

    private fun showBiometricPrompt(onSuccess: () -> Unit) {
        val executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(this, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }
            })

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Biometric Login")
            .setSubtitle("Log in using your biometric credential")
            .setNegativeButtonText("Use PIN")
            .build()

        biometricPrompt.authenticate(promptInfo)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppContainer(factory: LedgerViewModelFactory, appBackdrop: LayerBackdrop) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val hazeState = remember { HazeState() }
    val pageBackdrop = rememberSnapshotBackdrop()
    val settingsViewModel: com.example.awancoalledger.viewmodel.features.SettingsViewModel = viewModel(factory = factory)
    val dashboardViewModel: com.example.awancoalledger.viewmodel.features.DashboardViewModel = viewModel(factory = factory)
    val liquidGlass by settingsViewModel.isLiquidGlassEnabled.collectAsState()
    val glassIntensity by settingsViewModel.liquidGlassIntensity.collectAsState()
    val dockItems by settingsViewModel.dockItems.collectAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    // Hide bottom bar on detail screens
    val showBottomBar = currentRoute in listOf("summary", "parties", "expenses", "inventory", "notes", "settings", "vehicle_tracker")
    val glassSupported = isGlassSupported()
    val rememberedDockBackdrop = remember(appBackdrop) { DockBackdrop(appBackdrop) }
    val dockBackdrop = if (showBottomBar && liquidGlass && glassSupported) {
        rememberedDockBackdrop
    } else {
        null
    }
    val useFrostedFallback = showBottomBar && liquidGlass && !glassSupported

    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current


    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                val availableTabs = mapOf(
                    "parties" to DockTabItem("Contacts", "parties", Icons.Rounded.People),
                    "expenses" to DockTabItem("Expenses", "expenses", Icons.Rounded.Payments),
                    "inventory" to DockTabItem("Inventory", "inventory", Icons.Rounded.Layers),
                    "notes" to DockTabItem("Notes", "notes", Icons.Rounded.Description),
                    "vehicle_tracker" to DockTabItem("Vehicles", "vehicle_tracker", Icons.Rounded.LocalShipping)
                )
                val items = buildList {
                    add(DockTabItem("Home", "summary", Icons.Rounded.Home))
                    dockItems.mapNotNullTo(this) { availableTabs[it] }
                    add(DockTabItem("Settings", "settings", Icons.Rounded.Settings))
                }
                val selectedIndex = items.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)

                LiquidGlassBottomBar(
                    tabs = items,
                    selectedIndex = selectedIndex,
                    liquidGlassEnabled = liquidGlass,
                    glassIntensity = glassIntensity,
                    dockBackdrop = dockBackdrop,
                    hazeState = hazeState,
                    onTabSelected = { item ->
                        if (item.route != currentRoute) {
                            if (item.route == "summary") {
                                navController.popBackStack(
                                    navController.graph.findStartDestination().id,
                                    inclusive = false,
                                    saveState = true
                                )
                            } else {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }
                    }
                )
            }
        }
    ) { padding ->
        val backdropModifier = when {
            liquidGlass && glassSupported -> Modifier.layerBackdrop(appBackdrop).snapshotBackdropSource(pageBackdrop)
            useFrostedFallback -> Modifier.haze(hazeState)
            else -> Modifier.padding(padding)
        }
        CompositionLocalProvider(LocalPageBackdrop provides pageBackdrop) {
        Box(modifier = Modifier.fillMaxSize().then(backdropModifier)) {
            NavHost(
                navController = navController, 
                startDestination = "summary",
                enterTransition = { androidx.compose.animation.EnterTransition.None },
                exitTransition = { androidx.compose.animation.ExitTransition.None },
                popEnterTransition = { androidx.compose.animation.EnterTransition.None },
                popExitTransition = { androidx.compose.animation.ExitTransition.None }
            ) {
                composable("summary") {
                    val vm: com.example.awancoalledger.viewmodel.features.DashboardViewModel = viewModel(factory = factory)
                    HomeScreen(
                        viewModel = vm,
                        onNavigateToLedger = { partyId ->
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            navController.navigate("ledger/$partyId")
                        },
                        onNavigateToParties = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            navController.navigate("parties") {
                                popUpTo("summary") { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onNavigateToStock = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            navController.navigate("inventory") {
                                popUpTo("summary") { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onNavigateToExpenses = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            navController.navigate("expenses") {
                                popUpTo("summary") { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onNavigateToNotes = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            navController.navigate("notes") {
                                popUpTo("summary") { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onNavigateToReminders = {
                            /*
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            navController.navigate("reminders") {
                                popUpTo("summary") { saveState = true }
                                launchSingleTop = true
                            }
                            */
                        },
                        onNavigateToVehicleTracker = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            navController.navigate("vehicle_tracker")
                        }
                    )
                }
                composable("parties") {
                    val vm: com.example.awancoalledger.viewmodel.features.PartiesViewModel = viewModel(factory = factory)
                    PartiesScreen(vm, onNavigateToLedger = { partyId ->
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        navController.navigate("ledger/$partyId")
                    })
                }
                composable("expenses") { val vm: com.example.awancoalledger.viewmodel.features.ExpensesViewModel = viewModel(factory = factory); ExpensesScreen(vm) }
                composable("inventory") { 
                    val vm: com.example.awancoalledger.viewmodel.features.StockViewModel = viewModel(factory = factory)
                    InventoryScreen(vm, onNavigateToStockDetail = { stockId ->
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        navController.navigate("stock_detail/$stockId")
                    }) 
                }
                composable("notes") { 
                    val vm: com.example.awancoalledger.viewmodel.features.NotesViewModel = viewModel(factory = factory)
                    FoldersScreen(vm, onNavigateToFolder = { folderId ->
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        navController.navigate("folder_notes/$folderId")
                    }, onNavigateToEditor = { noteId ->
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        val route = if (noteId == null) "note_editor/new" else "note_editor/$noteId"
                        navController.navigate(route)
                    }, onBack = { navController.navigate("summary") { popUpTo(0) } }) 
                }
                
                composable(
                    "folder_notes/{folderId}",
                    arguments = listOf(navArgument("folderId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val folderIdStr = backStackEntry.arguments?.getString("folderId") ?: "all"
                    val folderId = if (folderIdStr == "all") null else folderIdStr.toIntOrNull()
                    val vm: com.example.awancoalledger.viewmodel.features.NotesViewModel = viewModel(factory = factory)
                    NotesScreen(vm, folderId, onNavigateToEditor = { noteId ->
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        val route = if (noteId == null) {
                            "note_editor/new" + (if (folderId != null) "?folderId=$folderId" else "")
                        } else {
                            "note_editor/$noteId"
                        }
                        navController.navigate(route)
                    }, onBack = { navController.popBackStack() })
                }
                
                composable("settings") { 
                    val vm: com.example.awancoalledger.viewmodel.features.SettingsViewModel = viewModel(factory = factory)
                    val authVm: com.example.awancoalledger.viewmodel.features.AuthViewModel = viewModel(factory = factory)
                    SettingsScreen(
                        authVm,
                        vm, 
                        onNavigateToShortcut = { route ->
                            navController.navigate(route) {
                                launchSingleTop = true
                            }
                        }
                    ) 
                }
                composable("vehicle_tracker") { backStackEntry ->
                    val vm: com.example.awancoalledger.viewmodel.features.VehicleViewModel = viewModel(factory = factory)
                    val openOilLogRequested by backStackEntry.savedStateHandle
                        .getStateFlow("open_oil_log", false)
                        .collectAsState()
                    VehicleTrackerScreen(
                        viewModel = vm,
                        onNavigateBack = { navController.popBackStack() },
                        onOpenOilCycleDetail = { oilChangeId ->
                            navController.navigate("oil_cycle_detail/$oilChangeId")
                        },
                        openOilLogRequested = openOilLogRequested,
                        onOilLogRequestHandled = {
                            backStackEntry.savedStateHandle["open_oil_log"] = false
                        }
                    )
                }
                composable(
                    "oil_cycle_detail/{oilChangeId}",
                    arguments = listOf(navArgument("oilChangeId") { type = NavType.IntType })
                ) { backStackEntry ->
                    val oilChangeId = backStackEntry.arguments?.getInt("oilChangeId") ?: return@composable
                    val parentEntry = remember(backStackEntry) {
                        runCatching { navController.getBackStackEntry("vehicle_tracker") }.getOrNull()
                    }
                    val vm: com.example.awancoalledger.viewmodel.features.VehicleViewModel =
                        if (parentEntry != null) viewModel(parentEntry, factory = factory)
                        else viewModel(factory = factory)
                    OilCycleDetailScreen(
                        viewModel = vm,
                        oilChangeId = oilChangeId,
                        onNavigateBack = {
                            if (navController.currentDestination?.route == "oil_cycle_detail/{oilChangeId}") {
                                navController.popBackStack()
                            }
                        },
                        onLogOilChange = {
                            if (navController.currentDestination?.route == "oil_cycle_detail/{oilChangeId}") {
                                navController.previousBackStackEntry?.savedStateHandle?.set("open_oil_log", true)
                                navController.popBackStack()
                            }
                        }
                    )
                }
                // composable("reminders") { RemindersScreen(viewModel, onBack = { navController.popBackStack() }) }
                
                composable(
                    "note_editor/{noteId}?folderId={folderId}",
                    arguments = listOf(
                        navArgument("noteId") { type = NavType.StringType },
                        navArgument("folderId") { type = NavType.StringType; nullable = true; defaultValue = null }
                    )
                ) { backStackEntry ->
                    val noteIdStr = backStackEntry.arguments?.getString("noteId") ?: "new"
                    val noteId = if (noteIdStr == "new") null else noteIdStr.toIntOrNull()
                    val folderId = backStackEntry.arguments?.getString("folderId")?.toIntOrNull()
                    val vm: com.example.awancoalledger.viewmodel.features.NotesViewModel = viewModel(factory = factory)
                    NoteEditorScreen(vm, noteId, folderId, onBack = {
                        navController.popBackStack()
                    })
                }
                
                composable(
                    "stock_detail/{stockId}",
                    arguments = listOf(navArgument("stockId") { type = NavType.IntType })
                ) { backStackEntry ->
                    val stockId = backStackEntry.arguments?.getInt("stockId") ?: 0
                    val vm: com.example.awancoalledger.viewmodel.features.StockViewModel = viewModel(factory = factory)
                    StockDetailScreen(vm, stockId, onBack = {
                        navController.popBackStack()
                    })
                }
                
                composable(
                    "ledger/{partyId}",
                    arguments = listOf(navArgument("partyId") { type = NavType.IntType })
                ) { backStackEntry ->
                    val partyId = backStackEntry.arguments?.getInt("partyId") ?: 0
                    val vm: com.example.awancoalledger.viewmodel.features.LedgerDetailViewModel = viewModel(factory = factory)
                    vm.selectParty(partyId)
                    LedgerDetailScreen(vm, partyId, onBack = {
                        navController.popBackStack()
                    })
                }
            }
        }
        }
    }
}

data class NavTab(val title: String, val route: String, val icon: ImageVector)

@Composable
fun PlaceholderScreen(title: String) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(contentAlignment = Alignment.Center) {
            Text("$title Screen Coming Soon", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
