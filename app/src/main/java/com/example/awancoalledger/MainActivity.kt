package com.example.awancoalledger

import android.os.Bundle
import com.example.awancoalledger.ui.screens.*
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import android.view.WindowManager
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.os.Build
import android.app.AlarmManager
import android.content.Context
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlinx.coroutines.launch

import dev.chrisbanes.haze.*
import androidx.compose.animation.core.*

class MainActivity : FragmentActivity() {
    private var isBiometricPromptActive = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleSharedLocationIntent(intent)
        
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
            val themeMode by settingsViewModel.themeMode.collectAsState()
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val isDarkMode = when (themeMode) {
                SettingsRepository.THEME_DARK -> true
                SettingsRepository.THEME_LIGHT -> false
                else -> systemDark
            }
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
                val hideScreenPreview by settingsViewModel.isHideScreenPreviewEnabled.collectAsState()
                val lifecycleOwner = LocalLifecycleOwner.current

                LaunchedEffect(hideScreenPreview) {
                    if (hideScreenPreview) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_STOP -> {
                                if (!isChangingConfigurations && !isBiometricPromptActive) {
                                    settingsViewModel.onAppBackgrounded()
                                }
                            }
                            Lifecycle.Event.ON_START -> {
                                settingsViewModel.onAppForegrounded()
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }
                
                val needsRestart by authViewModel.needsRestart.collectAsState()
                val isCloudSyncing by authViewModel.isCloudSyncing.collectAsState()
                val cloudSyncError by authViewModel.cloudSyncError.collectAsState()
                val needsBackupFolderSetup by settingsViewModel.needsBackupFolderSetup.collectAsState()
                val appContext = androidx.compose.ui.platform.LocalContext.current

                var backupSetupChecked by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    settingsViewModel.checkBackupFolderSetup(appContext)
                    backupSetupChecked = true
                }

                var backupSetupError by remember { mutableStateOf<String?>(null) }
                var isSettingUpBackupFolder by remember { mutableStateOf(false) }
                val backupFolderLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
                ) { uri ->
                    if (uri == null) {
                        backupSetupError = "No folder selected yet. Tap below to pick a folder."
                    } else {
                        isSettingUpBackupFolder = true
                        backupSetupError = null
                        settingsViewModel.configureBackupFolder(appContext, uri) { result ->
                            isSettingUpBackupFolder = false
                            if (result.success) {
                                val parts = buildList {
                                    if (result.migratedBackupCount > 0) {
                                        add("moved ${result.migratedBackupCount} saved backup${if (result.migratedBackupCount == 1) "" else "s"}")
                                    }
                                    if (result.existingBackupCount > 0) {
                                        add("found ${result.existingBackupCount} existing")
                                    }
                                }
                                val msg = if (parts.isNotEmpty()) {
                                    "Backup folder ready (${parts.joinToString(", ")})."
                                } else {
                                    "Backup folder is set up!"
                                }
                                android.widget.Toast.makeText(appContext, msg, android.widget.Toast.LENGTH_LONG).show()
                            } else {
                                backupSetupError = result.error ?: "Could not use that folder. Please try another one."
                            }
                        }
                    }
                }

                if (!isLocked && !isCloudSyncing && !needsRestart && cloudSyncError == null && needsBackupFolderSetup) {
                    BackupFolderSetupDialog(
                        errorMessage = backupSetupError,
                        isLoading = isSettingUpBackupFolder,
                        onChooseFolder = {
                            runCatching {
                                backupFolderLauncher.launch(null)
                            }.onFailure {
                                backupSetupError = "No folder picker app was found on this phone."
                            }
                        },
                        onSkip = {
                            settingsViewModel.skipBackupFolderSetup()
                        }
                    )
                }

                if (isCloudSyncing) {
                    IOSAlertDialog(
                        onDismissRequest = { /* Wait for cloud restore to finish */ },
                        title = "Restoring Data",
                        message = "Downloading your cloud records. Please keep the app open until finished.",
                        buttons = {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.5.dp,
                                    color = com.example.awancoalledger.ui.theme.PrimaryBlue
                                )
                            }
                        }
                    )
                }

                cloudSyncError?.let { errorMsg ->
                    IOSAlertDialog(
                        onDismissRequest = { authViewModel.dismissCloudSyncError() },
                        title = "Cloud Sync Incomplete",
                        message = errorMsg,
                        buttons = {
                            IOSDialogButton(
                                text = "Retry",
                                color = com.example.awancoalledger.ui.theme.PrimaryBlue,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                onClick = { authViewModel.retryCloudRestore() }
                            )
                            IOSDialogButton(
                                text = "Dismiss",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                isLast = true,
                                onClick = { authViewModel.dismissCloudSyncError() }
                            )
                        }
                    )
                }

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
                    SharedPlacePromptHost(appContext, factory)
                    val pendingPlace by com.example.awancoalledger.ui.screens.SharedPlaceInbox.pending.collectAsState()
                    if (backupSetupChecked && !needsBackupFolderSetup && !isCloudSyncing &&
                        !needsRestart && cloudSyncError == null && pendingPlace == null
                    ) {
                        com.example.awancoalledger.ui.components.WhatsNewOnLaunch()
                    }
                }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSharedLocationIntent(intent)
    }

    private fun handleSharedLocationIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            com.example.awancoalledger.ui.screens.SharedPlaceInbox.submit(
                intent.getStringExtra(Intent.EXTRA_TEXT)
            )
        }
    }

    private fun showBiometricPrompt(onSuccess: () -> Unit) {
        val authenticators =
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
        val biometricManager = BiometricManager.from(this)
        when (biometricManager.canAuthenticate(authenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> Unit
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                Toast.makeText(
                    this,
                    "No biometrics enrolled on this device. Use your passcode.",
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
            else -> {
                Toast.makeText(
                    this,
                    "Biometric unlock isn't available. Use your passcode.",
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
        }

        val executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(this, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    isBiometricPromptActive = false
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    isBiometricPromptActive = false
                    if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_USER_CANCELED
                    ) {
                        Toast.makeText(this@MainActivity, errString, Toast.LENGTH_SHORT).show()
                    }
                }
            })

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Coal Ledger")
            .setSubtitle("Verify your identity to continue")
            .setAllowedAuthenticators(authenticators)
            .setNegativeButtonText("Use Passcode")
            .build()

        isBiometricPromptActive = true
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

    // Hide bottom bar on detail screens and unpinned modules (e.g. opened from Settings -> More Apps)
    val showBottomBar =
        currentRoute == "summary" || currentRoute == "settings" || currentRoute in dockItems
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
                    }, onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate("summary") { popUpTo(0) }
                        }
                    }) 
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

@Composable
private fun SharedPlacePromptHost(context: Context, factory: LedgerViewModelFactory) {
    val pendingRaw by com.example.awancoalledger.ui.screens.SharedPlaceInbox.pending.collectAsState()
    val item = pendingRaw ?: return
    key(item.id) {
        if (item.owner != importOwner()) {
            LaunchedEffect(item) { SharedPlaceInbox.consume() }
        } else SharedMapsReview(context, factory, item)
    }
}

@Composable
private fun SharedMapsReview(context: Context, factory: LedgerViewModelFactory, item: SharedMapsItem) {
    val raw = item.raw
    var routeDraft by remember { mutableStateOf<ImportDraft?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var useRoute by remember { mutableStateOf<ImportDraft?>(null) }
    DisposableEffect(item) {
        val auth = com.google.firebase.auth.FirebaseAuth.getInstance()
        val listener = com.google.firebase.auth.FirebaseAuth.AuthStateListener {
            if (item.owner != importOwner() && SharedPlaceInbox.pending.value == item) SharedPlaceInbox.consume()
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }
    useRoute?.let {
        ImportedTripEntry(it, factory, SharedPlaceInbox::consume)
        return
    }
    routeDraft?.let {
        RouteImportDialog(it, onClose = {
            if (SharedPlaceInbox.pending.value == item) SharedPlaceInbox.consume()
        }, onUse = { chosen -> useRoute = chosen }, initialMessage = problem)
        return
    }
    val scope = rememberCoroutineScope()

    var resolving by remember(raw) { mutableStateOf(true) }
    var resolved by remember(raw) { mutableStateOf<com.example.awancoalledger.ui.screens.PlacePoint?>(null) }
    var placeName by remember(raw) { mutableStateOf("") }
    var manualCoords by remember(raw) { mutableStateOf("") }
    var saving by remember(raw) { mutableStateOf(false) }

    LaunchedEffect(raw) {
        val store = RouteImportStore(context, item.owner)
        val previous = try { store.access().find { it.id == item.id } }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { null }
        if (previous != null && previous.stops.isNotEmpty()) {
            routeDraft = previous
            return@LaunchedEffect
        }
        val short = shortMapsLink(raw)
        if (short != null && previous == null) {
            try { store.put(ImportDraft(id = item.id, link = short)) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { /* Resolution still works when storage is unavailable. */ }
        }
        val result = resolveGoogleMapsLinkWithHint(raw, importDirections = true)
        val directions = result.directions
        if (directions != null || result.retryLink != null) {
            val stops = directions?.stops.orEmpty()
            problem = directions?.error ?: result.retryLink?.let { "Could not open the short link. Retry when online." }
            routeDraft = ImportDraft(id = item.id, link = result.retryLink.orEmpty(), stops = stops, turn = inferTurn(stops))
            return@LaunchedEffect
        }
        if (short != null) {
            try { store.remove(item.id) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { /* Keep the unresolved draft for retry. */ }
        }
        resolved = result.place
        placeName = result.place?.title ?: result.nameHint.orEmpty()
        resolving = false
    }

    val parsedManual = remember(manualCoords) {
        if (manualCoords.isBlank()) null
        else com.example.awancoalledger.ui.screens.parseMapsLocation(manualCoords)
    }
    val activePoint = resolved ?: parsedManual

    androidx.compose.ui.window.Dialog(
        onDismissRequest = {
            if (!saving) com.example.awancoalledger.ui.screens.SharedPlaceInbox.consume()
        }
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (resolving) "Google Maps" else "Save Shared Place",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (resolving) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "Reading Google Maps link…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    if (resolved == null) {
                        Text(
                            text = "This link didn't include exact coordinates. Long-press the spot in Google Maps to copy the numbers (like 32.6594, 72.5517) and paste them below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = manualCoords,
                            onValueChange = { manualCoords = it },
                            label = { Text("Coordinates (lat, lon)") },
                            placeholder = { Text("32.6594, 72.5517") },
                            singleLine = true,
                            isError = manualCoords.isNotBlank() && parsedManual == null,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    activePoint?.let { point ->
                        Text(
                            text = String.format(java.util.Locale.US, "%.5f, %.5f", point.lat, point.lon),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedTextField(
                        value = placeName,
                        onValueChange = { placeName = it },
                        label = { Text("Place name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            enabled = !saving,
                            onClick = { com.example.awancoalledger.ui.screens.SharedPlaceInbox.consume() }
                        ) {
                            Text("Cancel")
                        }
                        Spacer(Modifier.width(6.dp))
                        Button(
                            enabled = !saving && activePoint != null && placeName.isNotBlank(),
                            shape = RoundedCornerShape(50),
                            onClick = {
                                val point = activePoint ?: return@Button
                                saving = true
                                val savedPoint = point.copy(
                                    title = placeName.trim(),
                                    subtitle = "Saved pin · Pakistan"
                                )
                                scope.launch {
                                    try {
                                        com.example.awancoalledger.ui.screens.saveSharedFavoritePlace(context, savedPoint)
                                        Toast.makeText(context, "Saved \"${savedPoint.title}\" to Favorites", Toast.LENGTH_SHORT).show()
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "Could not save place", Toast.LENGTH_SHORT).show()
                                    } finally {
                                        saving = false
                                        com.example.awancoalledger.ui.screens.SharedPlaceInbox.consume()
                                    }
                                }
                            }
                        ) {
                            Text("Save")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupFolderSetupDialog(
    errorMessage: String?,
    isLoading: Boolean,
    onChooseFolder: () -> Unit,
    onSkip: () -> Unit
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = { /* Required once on install */ },
        properties = androidx.compose.ui.window.DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(PrimaryBlue.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = PrimaryBlue,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Protect Your Data",
                    fontSize = 21.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Pick a folder on your phone where the app can save automatic backups. They stay safe even if you uninstall the app or change phones.",
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BackupSetupInfoRow(
                            icon = Icons.Rounded.Schedule,
                            tint = PrimaryBlue,
                            title = "Automatic",
                            subtitle = "Saved every 6 hours"
                        )
                        BackupSetupInfoRow(
                            icon = Icons.Rounded.Bookmark,
                            tint = com.example.awancoalledger.ui.theme.iOSOrange,
                            title = "Manual",
                            subtitle = "When you tap \"Back up now\""
                        )
                        BackupSetupInfoRow(
                            icon = Icons.Rounded.VerifiedUser,
                            tint = com.example.awancoalledger.ui.theme.SuccessGreen,
                            title = "Safety",
                            subtitle = "Saved before every restore"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Only the latest 5 backups of each type are kept so your phone stays clean.",
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = com.example.awancoalledger.ui.theme.ErrorRed.copy(alpha = 0.10f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage,
                            fontSize = 12.sp,
                            color = com.example.awancoalledger.ui.theme.ErrorRed,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = onChooseFolder,
                    enabled = !isLoading,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryBlue,
                        contentColor = androidx.compose.ui.graphics.Color.White
                    ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = androidx.compose.ui.graphics.Color.White
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Choose Backup Folder",
                            fontSize = 15.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                TextButton(
                    onClick = onSkip,
                    enabled = !isLoading
                ) {
                    Text(
                        text = "Skip for now",
                        fontSize = 14.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = "If you skip, backups stay in the app until you pick a folder in Settings.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun BackupSetupInfoRow(
    icon: ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
