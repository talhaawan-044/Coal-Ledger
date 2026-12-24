package com.example.awancoalledger.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.awancoalledger.data.*
import com.example.awancoalledger.ui.components.*
import com.example.awancoalledger.ui.components.IOSDialogButton
import com.example.awancoalledger.ui.theme.*
import com.example.awancoalledger.utils.BackupChecksumStatus
import com.example.awancoalledger.utils.ParsedBackup
import com.example.awancoalledger.viewmodel.features.SettingsViewModel
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

enum class SettingsCategory(
        val title: String,
        val icon: androidx.compose.ui.graphics.vector.ImageVector,
        val color: androidx.compose.ui.graphics.Color,
        val subtitle: String
) {
        BACKUPS_AND_SYNC(
                "Backups & Sync",
                androidx.compose.material.icons.Icons.Outlined.CloudUpload,
                androidx.compose.ui.graphics.Color(0xFF007AFF),
                "Sync & Recovery"
        ),
        BUSINESS_PROFILE(
                "Business Profile",
                androidx.compose.material.icons.Icons.Outlined.Business,
                androidx.compose.ui.graphics.Color(0xFF007AFF),
                "Name, phone, logo"
        ),
        PRIVACY_SECURITY(
                "Privacy & Security",
                androidx.compose.material.icons.Icons.Outlined.Lock,
                ErrorRed,
                "App Pin, biometrics"
        ),
        PREFERENCES(
                "Preferences",
                androidx.compose.material.icons.Icons.Outlined.SettingsSuggest,
                iOSPurple,
                "Dark mode, dock"
        )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
        authViewModel: com.example.awancoalledger.viewmodel.features.AuthViewModel,
        viewModel: SettingsViewModel,
        onNavigateToShortcut: (String) -> Unit = {}
) {
        val haptic = LocalHapticFeedback.current
        val context = LocalContext.current

        val activeRemindersCount = 0

        val bizName by viewModel.businessName.collectAsState(initial = "")
        val ownerName by viewModel.ownerName.collectAsState(initial = "")
        val phone by viewModel.businessPhone.collectAsState(initial = "")
        val countryConfig by viewModel.countryConfig.collectAsState()
        val address by viewModel.businessAddress.collectAsState(initial = "")
        val appLock by viewModel.isAppLockEnabled.collectAsState(initial = false)
        val biometrics by viewModel.isBiometricsEnabled.collectAsState(initial = false)
        val autoLockTimeout by viewModel.autoLockTimeoutSeconds.collectAsState()
        val hideScreenPreview by viewModel.isHideScreenPreviewEnabled.collectAsState()
        val isUsingDefaultPin by viewModel.isUsingDefaultPin.collectAsState()
        val themeMode by viewModel.themeMode.collectAsState()
        val liquidGlass by viewModel.isLiquidGlassEnabled.collectAsState()
        val glassIntensity by viewModel.liquidGlassIntensity.collectAsState()
        val logoUri by viewModel.companyLogoUri.collectAsState(initial = null)
        val signatureUri by viewModel.signatureUri.collectAsState(initial = null)
        val oilInterval by viewModel.oilChangeInterval.collectAsState()

        val isAnonymous by authViewModel.isAnonymous.collectAsState(initial = true)
        val showConflictDialog by authViewModel.showConflictDialog.collectAsState()

        // Launchers
        val logoPicker =
                rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri
                        ->
                        uri?.let { viewModel.updateCompanyLogoUri(context, it) }
                }

        val signaturePicker =
                rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri
                        ->
                        uri?.let { viewModel.updateSignatureUri(context, it) }
                }

        val user by authViewModel.currentUser.collectAsState(initial = null)
        var showRestoreWarning by remember { mutableStateOf(false) }

        val googleSignInLauncher =
                rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.StartActivityForResult()
                ) { result ->
                        val task =
                                com.google.android.gms.auth.api.signin.GoogleSignIn
                                        .getSignedInAccountFromIntent(result.data)
                        try {
                                val account =
                                        task.getResult(
                                                com.google.android.gms.common.api
                                                                .ApiException::class
                                                        .java
                                        )
                                val idToken =
                                        account.idToken ?: return@rememberLauncherForActivityResult
                                val credential =
                                        com.google.firebase.auth.GoogleAuthProvider.getCredential(
                                                idToken,
                                                null
                                        )

                                if (isAnonymous) {
                                        authViewModel.linkAccount(credential) { success, error ->
                                                if (success) {
                                                        Toast.makeText(
                                                                        context,
                                                                        "Account Linked Successfully!",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                } else if (error != "COLLISION") {
                                                        Toast.makeText(
                                                                        context,
                                                                        "Linking Failed: $error",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                }
                                        }
                                } else {
                                        authViewModel.signInWithFirebase(credential) {
                                                success,
                                                isNewUser ->
                                                if (success) {
                                                        haptic.performHapticFeedback(
                                                                HapticFeedbackType.LongPress
                                                        )
                                                        if (isNewUser) {
                                                                authViewModel.confirmLogin(true)
                                                                Toast.makeText(
                                                                                context,
                                                                                "Cloud Sync Enabled!",
                                                                                Toast.LENGTH_SHORT
                                                                        )
                                                                        .show()
                                                        } else {
                                                                authViewModel.confirmLogin(false)
                                                        }
                                                } else {
                                                        Toast.makeText(
                                                                        context,
                                                                        "Sign In Failed",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                }
                                        }
                                }
                        } catch (e: Exception) {
                                Toast.makeText(
                                                context,
                                                "Error: ${e.localizedMessage}",
                                                Toast.LENGTH_LONG
                                        )
                                        .show()
                        }
                }

        val lastExportAt by viewModel.lastExportAt.collectAsState()
        val lastSnapshotAt by viewModel.lastSnapshotAt.collectAsState()
        val autoSnapshots by viewModel.autoSnapshots.collectAsState()
        val backupFolderLabel by viewModel.backupFolderLabel.collectAsState()
        LaunchedEffect(Unit) { viewModel.refreshSnapshots(context) }

        val folderPickerLauncher =
                rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                        uri?.let { treeUri ->
                                viewModel.configureBackupFolder(context, treeUri) { result ->
                                        if (result.success) {
                                                val parts = buildList {
                                                        if (result.migratedBackupCount > 0) {
                                                                add("moved ${result.migratedBackupCount} backup${if (result.migratedBackupCount == 1) "" else "s"}")
                                                        }
                                                        if (result.existingBackupCount > 0) {
                                                                add("found ${result.existingBackupCount} existing")
                                                        }
                                                }
                                                val msg = if (parts.isNotEmpty()) {
                                                        "Folder ready (${parts.joinToString(", ")})."
                                                } else {
                                                        "Backup folder updated: ${result.displayLabel}"
                                                }
                                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                        } else {
                                                Toast.makeText(
                                                        context,
                                                        result.error ?: "Could not set backup folder",
                                                        Toast.LENGTH_LONG
                                                ).show()
                                        }
                                }
                        }
                }

        var pendingRestore by remember { mutableStateOf<Pair<ParsedBackup, String>?>(null) }
        var isExportingBackup by remember { mutableStateOf(false) }
        var isPerformingRestore by remember { mutableStateOf(false) }

        val saveBackupLauncher =
                rememberLauncherForActivityResult(
                        ActivityResultContracts.CreateDocument("application/json")
                ) { uri ->
                        uri?.let { destination ->
                                isExportingBackup = true
                                authViewModel.saveBackupToUri(
                                        context = context,
                                        uri = destination,
                                        onSuccess = {
                                                isExportingBackup = false
                                                Toast.makeText(
                                                                context,
                                                                "Backup Saved to Device",
                                                                Toast.LENGTH_SHORT
                                                        )
                                                        .show()
                                        },
                                        onError = { error ->
                                                isExportingBackup = false
                                                Toast.makeText(
                                                                context,
                                                                "Save Failed: $error",
                                                                Toast.LENGTH_LONG
                                                        )
                                                        .show()
                                        }
                                )
                        }
                }

        val restoreLauncher =
                rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                        uri?.let {
                                authViewModel.prepareRestoreFromUri(
                                        context = context,
                                        uri = it,
                                        onReady = { parsed, sourceLabel ->
                                                pendingRestore = parsed to sourceLabel
                                        },
                                        onError = { error ->
                                                Toast.makeText(
                                                                context,
                                                                "Cannot Open Backup: $error",
                                                                Toast.LENGTH_LONG
                                                        )
                                                        .show()
                                        }
                                )
                        }
                }

        // State for Modals
        var editingField by remember { mutableStateOf<Pair<String, String>?>(null) }
        var pinModalMode by remember { mutableStateOf<PinModalMode?>(null) }
        var showBackupsModal by remember { mutableStateOf(false) }
        var showLoginDialog by remember { mutableStateOf(false) }
        var showLogoutDialog by remember { mutableStateOf(false) }
        var showCountryDialog by remember { mutableStateOf(false) }
        var showDockCustomizationModal by remember { mutableStateOf(false) }
        var lastClickTime by remember { mutableLongStateOf(0L) }
        var currentCategory by remember { mutableStateOf<SettingsCategory?>(null) }

        val dockItems by viewModel.dockItems.collectAsState()

        BackHandler(enabled = currentCategory != null) { currentCategory = null }

        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                Column(
                        modifier =
                                Modifier.fillMaxSize()
                                        .statusBarsPadding()
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                        AnimatedContent(
                                targetState = currentCategory,
                                label = "SettingsNav",
                                transitionSpec = {
                                        if (targetState != null && initialState == null) {
                                                slideInHorizontally(initialOffsetX = { it }) +
                                                        fadeIn() togetherWith
                                                        slideOutHorizontally(
                                                                targetOffsetX = { -it / 2 }
                                                        ) + fadeOut()
                                        } else if (targetState == null && initialState != null) {
                                                slideInHorizontally(initialOffsetX = { -it / 2 }) +
                                                        fadeIn() togetherWith
                                                        slideOutHorizontally(
                                                                targetOffsetX = { it }
                                                        ) + fadeOut()
                                        } else {
                                                fadeIn() togetherWith fadeOut()
                                        }
                                }
                        ) { targetCategory ->
                                if (targetCategory == null) {
                                        Column(modifier = Modifier.fillMaxSize()) {
                                                val backDispatcher =
                                                        androidx.activity.compose
                                                                .LocalOnBackPressedDispatcherOwner
                                                                .current
                                                                ?.onBackPressedDispatcher
                                                com.example.awancoalledger.ui.components
                                                        .ScreenHeader(
                                                                title = "Settings",
                                                                onBack = {
                                                                        backDispatcher
                                                                                ?.onBackPressed()
                                                                },
                                                                modifier =
                                                                        Modifier.padding(
                                                                                horizontal = 0.dp
                                                                        ) // already padded in
                                                                // parent
                                                                )
                                                Spacer(modifier = Modifier.height(20.dp))

                                                val companyLogoUri by
                                                        viewModel.companyLogoUri.collectAsState()
                                                val isLogoUploading by
                                                        viewModel.isLogoUploading.collectAsState()
                                                val appVersion =
                                                        remember(context) {
                                                                com.example.awancoalledger.utils
                                                                        .DataExchangeUtils
                                                                        .getAppVersionName(context)
                                                        }

                                                // Profile Header (Flat iOS Settings Card)
                                                ProfileHeader(
                                                        owner = ownerName,
                                                        biz = bizName,
                                                        accountLabel =
                                                                if (user == null || isAnonymous)
                                                                        "Guest Mode"
                                                                else
                                                                        user?.email
                                                                                ?.takeIf {
                                                                                        it.isNotBlank()
                                                                                }
                                                                                ?: "Cloud Synced",
                                                        isSignedIn = user != null && !isAnonymous,
                                                        logoUri = companyLogoUri,
                                                        isUploading = isLogoUploading,
                                                        onLogoClick = {
                                                                logoPicker.launch(
                                                                        androidx.activity.result
                                                                                .PickVisualMediaRequest(
                                                                                        androidx.activity
                                                                                                .result
                                                                                                .contract
                                                                                                .ActivityResultContracts
                                                                                                .PickVisualMedia
                                                                                                .ImageOnly
                                                                                )
                                                                )
                                                        },
                                                        onCardClick = {
                                                                currentCategory =
                                                                        SettingsCategory
                                                                                .BUSINESS_PROFILE
                                                        }
                                                )

                                                Spacer(modifier = Modifier.height(24.dp))

                                                // Quick shortcuts for modules not pinned to the dock
                                                val allModules =
                                                        listOf(
                                                                com.example.awancoalledger.NavTab(
                                                                        "Contacts",
                                                                        "parties",
                                                                        Icons.Outlined.People
                                                                ),
                                                                com.example.awancoalledger.NavTab(
                                                                        "Expenses",
                                                                        "expenses",
                                                                        Icons.Outlined.Payments
                                                                ),
                                                                com.example.awancoalledger.NavTab(
                                                                        "Inventory",
                                                                        "inventory",
                                                                        Icons.Outlined.Layers
                                                                ),
                                                                com.example.awancoalledger.NavTab(
                                                                        "Notes",
                                                                        "notes",
                                                                        Icons.Outlined.Description
                                                                ),
                                                                com.example.awancoalledger.NavTab(
                                                                        "Vehicles",
                                                                        "vehicle_tracker",
                                                                        Icons.Outlined.DirectionsCar
                                                                )
                                                        )
                                                val unusedModules =
                                                        allModules.filter { it.route !in dockItems }
                                                if (unusedModules.isNotEmpty()) {
                                                        SettingsShortcutsGrid(
                                                                modules = unusedModules,
                                                                onSelect = { route ->
                                                                        val currentTime =
                                                                                System.currentTimeMillis()
                                                                        if (currentTime -
                                                                                        lastClickTime >
                                                                                        1000
                                                                        ) {
                                                                                lastClickTime =
                                                                                        currentTime
                                                                                onNavigateToShortcut(
                                                                                        route
                                                                                )
                                                                        }
                                                                }
                                                        )
                                                        Spacer(modifier = Modifier.height(24.dp))
                                                }

                                                SettingsSection(title = "SETTINGS") {
                                                        SettingsCategory.entries.forEachIndexed {
                                                                index,
                                                                category ->
                                                                val badgeText: String?
                                                                val badgeColor: Color?
                                                                when (category) {
                                                                        SettingsCategory
                                                                                .BACKUPS_AND_SYNC -> {
                                                                                if (user == null ||
                                                                                                isAnonymous
                                                                                ) {
                                                                                        badgeText =
                                                                                                "Guest"
                                                                                        badgeColor =
                                                                                                MaterialTheme
                                                                                                        .colorScheme
                                                                                                        .onSurfaceVariant
                                                                                } else {
                                                                                        badgeText =
                                                                                                "Synced"
                                                                                        badgeColor =
                                                                                                SuccessGreen
                                                                                }
                                                                        }
                                                                        SettingsCategory
                                                                                .BUSINESS_PROFILE -> {
                                                                                badgeText =
                                                                                        bizName.takeIf {
                                                                                                it.isNotBlank()
                                                                                        }
                                                                                                ?: "Set up"
                                                                                badgeColor = null
                                                                        }
                                                                        SettingsCategory
                                                                                .PRIVACY_SECURITY -> {
                                                                                badgeText =
                                                                                        if (appLock)
                                                                                                "On"
                                                                                        else "Off"
                                                                                badgeColor =
                                                                                        if (appLock)
                                                                                                SuccessGreen
                                                                                        else
                                                                                                MaterialTheme
                                                                                                        .colorScheme
                                                                                                        .onSurfaceVariant
                                                                        }
                                                                        SettingsCategory
                                                                                .PREFERENCES -> {
                                                                                badgeText =
                                                                                        when (themeMode) {
                                                                                                SettingsRepository
                                                                                                        .THEME_LIGHT ->
                                                                                                        "Light"
                                                                                                SettingsRepository
                                                                                                        .THEME_DARK ->
                                                                                                        "Dark"
                                                                                                else ->
                                                                                                        "System"
                                                                                        }
                                                                                badgeColor = null
                                                                        }
                                                                }
                                                                SettingsHubRow(
                                                                        icon = category.icon,
                                                                        iconTint =
                                                                                if (category ==
                                                                                                SettingsCategory
                                                                                                        .BACKUPS_AND_SYNC ||
                                                                                                category ==
                                                                                                        SettingsCategory
                                                                                                                .BUSINESS_PROFILE
                                                                                )
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .primary
                                                                                else category.color,
                                                                        title = category.title,
                                                                        subtitle =
                                                                                category.subtitle,
                                                                        trailingLabel = badgeText,
                                                                        badgeColor = badgeColor,
                                                                        isLast =
                                                                                index ==
                                                                                        SettingsCategory
                                                                                                .entries
                                                                                                .lastIndex,
                                                                        onClick = {
                                                                                currentCategory =
                                                                                        category
                                                                        }
                                                                )
                                                        }
                                                }

                                                if (!appVersion.isNullOrBlank()) {
                                                        Text(
                                                                text = "Coal Ledger · v$appVersion",
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurfaceVariant
                                                                                .copy(alpha = 0.6f),
                                                                fontSize = 12.sp,
                                                                fontWeight = FontWeight.Medium,
                                                                modifier =
                                                                        Modifier.fillMaxWidth()
                                                                                .padding(
                                                                                        top = 4.dp,
                                                                                        bottom =
                                                                                                8.dp
                                                                                ),
                                                                textAlign =
                                                                        androidx.compose.ui.text
                                                                                .style.TextAlign
                                                                                .Center
                                                        )
                                                }
                                        }
                                } else {
                                        Column(modifier = Modifier.fillMaxSize()) {
                                                Row(
                                                        verticalAlignment =
                                                                Alignment.CenterVertically,
                                                        modifier =
                                                                Modifier.fillMaxWidth()
                                                                        .padding(
                                                                                top = 4.dp,
                                                                                bottom = 20.dp
                                                                        )
                                                ) {
                                                        Surface(
                                                                onClick = {
                                                                        currentCategory = null
                                                                },
                                                                shape = CircleShape,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .surface,
                                                                border =
                                                                        BorderStroke(
                                                                                0.5.dp,
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .outlineVariant
                                                                                        .copy(
                                                                                                alpha =
                                                                                                        0.25f
                                                                                        )
                                                                        ),
                                                                modifier = Modifier.size(38.dp)
                                                        ) {
                                                                Box(
                                                                        contentAlignment =
                                                                                Alignment.Center
                                                                ) {
                                                                        Icon(
                                                                                imageVector =
                                                                                        Icons.AutoMirrored
                                                                                                .Outlined
                                                                                                .ArrowBack,
                                                                                contentDescription =
                                                                                        "Back",
                                                                                tint =
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .onSurface,
                                                                                modifier =
                                                                                        Modifier.size(
                                                                                                20.dp
                                                                                        )
                                                                        )
                                                                }
                                                        }
                                                        Spacer(modifier = Modifier.width(14.dp))
                                                        Text(
                                                                text = targetCategory.title,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onBackground,
                                                                fontSize = 24.sp,
                                                                fontWeight = FontWeight.Bold
                                                        )
                                                }
                                                when (targetCategory) {
                                                        SettingsCategory.BACKUPS_AND_SYNC -> {
                                                                SettingsSection(
                                                                        title = "CLOUD BACKUP"
                                                                ) {
                                                                        if (user == null ||
                                                                                        isAnonymous
                                                                        ) {
                                                                                PremiumAccountCard(
                                                                                        title =
                                                                                                "Guest Mode",
                                                                                        subtitle =
                                                                                                "Sign in to back up and sync across devices",
                                                                                        isLoggedIn =
                                                                                                false,
                                                                                        onClick = {
                                                                                                showLoginDialog =
                                                                                                        true
                                                                                        }
                                                                                )
                                                                        } else {
                                                                                PremiumAccountCard(
                                                                                        title =
                                                                                                user?.displayName
                                                                                                        ?.takeIf {
                                                                                                                it.isNotBlank()
                                                                                                        }
                                                                                                        ?: user?.email
                                                                                                                ?.substringBefore(
                                                                                                                        "@"
                                                                                                                )
                                                                                                                ?: "Account Active",
                                                                                        subtitle =
                                                                                                user?.email
                                                                                                        ?: "Your data is secured in the cloud",
                                                                                        photoUrl =
                                                                                                user?.photoUrl
                                                                                                        ?.toString(),
                                                                                        isLoggedIn =
                                                                                                true,
                                                                                        onLogout = {
                                                                                                showLogoutDialog =
                                                                                                        true
                                                                                        }
                                                                                )
                                                                        }
                                                                }

                                                                SettingsSection(
                                                                        title =
                                                                                "LOCAL BACKUPS & DATA"
                                                                ) {
                                                                        val exportSubtitle =
                                                                                remember(
                                                                                        lastExportAt
                                                                                ) {
                                                                                        formatRelativeBackupTime(
                                                                                                lastExportAt,
                                                                                                "Never exported"
                                                                                        )
                                                                                }
                                                                        val isExportStale =
                                                                                lastExportAt ==
                                                                                        0L ||
                                                                                        (System.currentTimeMillis() -
                                                                                                lastExportAt) >
                                                                                                7L *
                                                                                                        24 *
                                                                                                        60 *
                                                                                                        60 *
                                                                                                        1000
                                                                        val snapshotSubtitle =
                                                                                remember(
                                                                                        autoSnapshots
                                                                                                .size,
                                                                                        lastSnapshotAt
                                                                                ) {
                                                                                        val countLabel =
                                                                                                when (autoSnapshots
                                                                                                                .size
                                                                                                ) {
                                                                                                        0 ->
                                                                                                                "No snapshots yet"
                                                                                                        1 ->
                                                                                                                "1 snapshot"
                                                                                                        else ->
                                                                                                                "${autoSnapshots.size} snapshots"
                                                                                                }
                                                                                        if (lastSnapshotAt >
                                                                                                        0L
                                                                                        )
                                                                                                "$countLabel • ${formatRelativeBackupTime(lastSnapshotAt, "")}"
                                                                                        else
                                                                                                countLabel
                                                                                }

                                                                        Column(
                                                                                modifier =
                                                                                        Modifier.fillMaxWidth()
                                                                                                .padding(
                                                                                                        16.dp
                                                                                                )
                                                                        ) {
                                                                                Row(
                                                                                        modifier =
                                                                                                Modifier.fillMaxWidth(),
                                                                                        verticalAlignment =
                                                                                                Alignment
                                                                                                        .CenterVertically
                                                                                ) {
                                                                                        Box(
                                                                                                modifier =
                                                                                                        Modifier.size(
                                                                                                                        40.dp
                                                                                                                )
                                                                                                                .clip(
                                                                                                                        RoundedCornerShape(
                                                                                                                                12.dp
                                                                                                                        )
                                                                                                                )
                                                                                                                .background(
                                                                                                                        (if (isExportStale
                                                                                                                                )
                                                                                                                                        iOSOrange
                                                                                                                                else
                                                                                                                                        SuccessGreen)
                                                                                                                                .copy(
                                                                                                                                        alpha =
                                                                                                                                                0.14f
                                                                                                                                )
                                                                                                                ),
                                                                                                contentAlignment =
                                                                                                        Alignment
                                                                                                                .Center
                                                                                        ) {
                                                                                                Icon(
                                                                                                        imageVector =
                                                                                                                if (isExportStale
                                                                                                                )
                                                                                                                        Icons.Outlined
                                                                                                                                .Schedule
                                                                                                                else
                                                                                                                        Icons.Outlined
                                                                                                                                .VerifiedUser,
                                                                                                        contentDescription =
                                                                                                                null,
                                                                                                        tint =
                                                                                                                if (isExportStale
                                                                                                                )
                                                                                                                        iOSOrange
                                                                                                                else
                                                                                                                        SuccessGreen,
                                                                                                        modifier =
                                                                                                                Modifier.size(
                                                                                                                        21.dp
                                                                                                                )
                                                                                                )
                                                                                        }
                                                                                        Spacer(
                                                                                                modifier =
                                                                                                        Modifier.width(
                                                                                                                12.dp
                                                                                                        )
                                                                                        )
                                                                                        Column(
                                                                                                modifier =
                                                                                                        Modifier.weight(
                                                                                                                1f
                                                                                                        )
                                                                                        ) {
                                                                                                Text(
                                                                                                        text =
                                                                                                                "Manual Backup",
                                                                                                        fontWeight =
                                                                                                                FontWeight
                                                                                                                        .SemiBold,
                                                                                                        fontSize =
                                                                                                                15.sp,
                                                                                                        color =
                                                                                                                MaterialTheme
                                                                                                                        .colorScheme
                                                                                                                        .onSurface
                                                                                                )
                                                                                                Text(
                                                                                                        text =
                                                                                                                if (lastExportAt ==
                                                                                                                                0L
                                                                                                                )
                                                                                                                        "Save a copy outside the app"
                                                                                                                else
                                                                                                                        "Last exported $exportSubtitle",
                                                                                                        fontSize =
                                                                                                                12.sp,
                                                                                                        color =
                                                                                                                if (isExportStale &&
                                                                                                                                lastExportAt ==
                                                                                                                                        0L
                                                                                                                )
                                                                                                                        iOSOrange
                                                                                                                else
                                                                                                                        MaterialTheme
                                                                                                                                .colorScheme
                                                                                                                                .onSurfaceVariant
                                                                                                )
                                                                                        }
                                                                                        if (isExportingBackup
                                                                                        ) {
                                                                                                CircularProgressIndicator(
                                                                                                        modifier =
                                                                                                                Modifier.size(
                                                                                                                        18.dp
                                                                                                                ),
                                                                                                        strokeWidth =
                                                                                                                2.dp
                                                                                                )
                                                                                        }
                                                                                }

                                                                                Spacer(
                                                                                        modifier =
                                                                                                Modifier.height(
                                                                                                        14.dp
                                                                                                )
                                                                                )

                                                                                Row(
                                                                                        modifier =
                                                                                                Modifier.fillMaxWidth(),
                                                                                        horizontalArrangement =
                                                                                                Arrangement
                                                                                                        .spacedBy(
                                                                                                                10.dp
                                                                                                        )
                                                                                ) {
                                                                                        Button(
                                                                                                onClick = {
                                                                                                        isExportingBackup =
                                                                                                                true
                                                                                                        authViewModel
                                                                                                                .shareBackup(
                                                                                                                        context =
                                                                                                                                context,
                                                                                                                        onSuccess = {
                                                                                                                                isExportingBackup =
                                                                                                                                        false
                                                                                                                        },
                                                                                                                        onError = {
                                                                                                                                error
                                                                                                                                ->
                                                                                                                                isExportingBackup =
                                                                                                                                        false
                                                                                                                                Toast.makeText(
                                                                                                                                                context,
                                                                                                                                                "Export Failed: $error",
                                                                                                                                                Toast.LENGTH_LONG
                                                                                                                                        )
                                                                                                                                        .show()
                                                                                                                        }
                                                                                                                )
                                                                                                },
                                                                                                enabled =
                                                                                                        !isExportingBackup,
                                                                                                shape =
                                                                                                        RoundedCornerShape(
                                                                                                                14.dp
                                                                                                        ),
                                                                                                colors =
                                                                                                        ButtonDefaults
                                                                                                                .buttonColors(
                                                                                                                        containerColor =
                                                                                                                                MaterialTheme
                                                                                                                                        .colorScheme
                                                                                                                                        .primary,
                                                                                                                        contentColor =
                                                                                                                                Color.White
                                                                                                                ),
                                                                                                elevation =
                                                                                                        ButtonDefaults
                                                                                                                .buttonElevation(
                                                                                                                        0.dp,
                                                                                                                        0.dp,
                                                                                                                        0.dp,
                                                                                                                        0.dp,
                                                                                                                        0.dp
                                                                                                                ),
                                                                                                modifier =
                                                                                                        Modifier.weight(
                                                                                                                        1f
                                                                                                                )
                                                                                                                .height(
                                                                                                                        44.dp
                                                                                                                ),
                                                                                                contentPadding =
                                                                                                        PaddingValues(
                                                                                                                horizontal =
                                                                                                                        12.dp
                                                                                                        )
                                                                                        ) {
                                                                                                Icon(
                                                                                                        imageVector =
                                                                                                                Icons.Outlined
                                                                                                                        .Share,
                                                                                                        contentDescription =
                                                                                                                null,
                                                                                                        modifier =
                                                                                                                Modifier.size(
                                                                                                                        17.dp
                                                                                                                )
                                                                                                )
                                                                                                Spacer(
                                                                                                        modifier =
                                                                                                                Modifier.width(
                                                                                                                        6.dp
                                                                                                                )
                                                                                                )
                                                                                                Text(
                                                                                                        "Share",
                                                                                                        fontSize =
                                                                                                                14.sp,
                                                                                                        fontWeight =
                                                                                                                FontWeight
                                                                                                                        .SemiBold
                                                                                                )
                                                                                        }

                                                                                        FilledTonalButton(
                                                                                                onClick = {
                                                                                                        saveBackupLauncher
                                                                                                                .launch(
                                                                                                                        authViewModel
                                                                                                                                .getExportFileName(
                                                                                                                                        context
                                                                                                                                )
                                                                                                                )
                                                                                                },
                                                                                                enabled =
                                                                                                        !isExportingBackup,
                                                                                                shape =
                                                                                                        RoundedCornerShape(
                                                                                                                14.dp
                                                                                                        ),
                                                                                                colors =
                                                                                                        ButtonDefaults
                                                                                                                .filledTonalButtonColors(
                                                                                                                        containerColor =
                                                                                                                                MaterialTheme
                                                                                                                                        .colorScheme
                                                                                                                                        .surfaceVariant
                                                                                                                                        .copy(
                                                                                                                                                alpha =
                                                                                                                                                        0.7f
                                                                                                                                        ),
                                                                                                                        contentColor =
                                                                                                                                MaterialTheme
                                                                                                                                        .colorScheme
                                                                                                                                        .onSurface
                                                                                                                ),
                                                                                                elevation =
                                                                                                        ButtonDefaults
                                                                                                                .buttonElevation(
                                                                                                                        0.dp,
                                                                                                                        0.dp,
                                                                                                                        0.dp,
                                                                                                                        0.dp,
                                                                                                                        0.dp
                                                                                                                ),
                                                                                                modifier =
                                                                                                        Modifier.weight(
                                                                                                                        1f
                                                                                                                )
                                                                                                                .height(
                                                                                                                        44.dp
                                                                                                                ),
                                                                                                contentPadding =
                                                                                                        PaddingValues(
                                                                                                                horizontal =
                                                                                                                        12.dp
                                                                                                        )
                                                                                        ) {
                                                                                                Icon(
                                                                                                        imageVector =
                                                                                                                Icons.Outlined
                                                                                                                        .SaveAlt,
                                                                                                        contentDescription =
                                                                                                                null,
                                                                                                        modifier =
                                                                                                                Modifier.size(
                                                                                                                        17.dp
                                                                                                                )
                                                                                                )
                                                                                                Spacer(
                                                                                                        modifier =
                                                                                                                Modifier.width(
                                                                                                                        6.dp
                                                                                                                )
                                                                                                )
                                                                                                Text(
                                                                                                        "Save Copy",
                                                                                                        fontSize =
                                                                                                                14.sp,
                                                                                                        fontWeight =
                                                                                                                FontWeight
                                                                                                                        .SemiBold
                                                                                                )
                                                                                        }
                                                                                }
                                                                        }
                                                                        HorizontalDivider(
                                                                                modifier =
                                                                                        Modifier.padding(
                                                                                                start =
                                                                                                        16.dp
                                                                                        ),
                                                                                thickness = 0.5.dp,
                                                                                color =
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .outlineVariant
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.5f
                                                                                                )
                                                                        )
                                                                        Row(
                                                                                modifier =
                                                                                        Modifier.fillMaxWidth()
                                                                                                .clickable {
                                                                                                        runCatching {
                                                                                                                folderPickerLauncher.launch(null)
                                                                                                        }.onFailure {
                                                                                                                Toast.makeText(
                                                                                                                        context,
                                                                                                                        "No folder picker found on this device.",
                                                                                                                        Toast.LENGTH_LONG
                                                                                                                ).show()
                                                                                                        }
                                                                                                }
                                                                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                                                                verticalAlignment = Alignment.CenterVertically
                                                                        ) {
                                                                                Box(
                                                                                        modifier =
                                                                                                Modifier.size(30.dp)
                                                                                                        .clip(RoundedCornerShape(8.dp))
                                                                                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                                                                        contentAlignment = Alignment.Center
                                                                                ) {
                                                                                        Icon(
                                                                                                imageVector = Icons.Outlined.FolderOpen,
                                                                                                contentDescription = null,
                                                                                                tint = MaterialTheme.colorScheme.primary,
                                                                                                modifier = Modifier.size(18.dp)
                                                                                        )
                                                                                }
                                                                                Spacer(modifier = Modifier.width(12.dp))
                                                                                Column(modifier = Modifier.weight(1f)) {
                                                                                        Text(
                                                                                                text = "Backup Folder",
                                                                                                fontSize = 16.sp,
                                                                                                fontWeight = FontWeight.Medium,
                                                                                                color = MaterialTheme.colorScheme.onSurface
                                                                                        )
                                                                                        Spacer(modifier = Modifier.height(1.dp))
                                                                                        Text(
                                                                                                text = backupFolderLabel.ifBlank { "In-app only" },
                                                                                                fontSize = 12.sp,
                                                                                                color = if (backupFolderLabel.isBlank()) iOSOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                                                                                                maxLines = 1,
                                                                                                overflow = TextOverflow.Ellipsis
                                                                                        )
                                                                                }
                                                                                Spacer(modifier = Modifier.width(8.dp))
                                                                                Icon(
                                                                                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                                                                        contentDescription = null,
                                                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                                                                        modifier = Modifier.size(20.dp)
                                                                                )
                                                                        }
                                                                        HorizontalDivider(
                                                                                modifier = Modifier.padding(start = 58.dp),
                                                                                thickness = 0.5.dp,
                                                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                                                        )
                                                                        SettingsRow(
                                                                                Icons.Outlined
                                                                                        .History,
                                                                                "Auto-Backups",
                                                                                snapshotSubtitle,
                                                                                color = iOSOrange
                                                                        ) {
                                                                                showBackupsModal =
                                                                                        true
                                                                        }
                                                                        SettingsRow(
                                                                                Icons.Outlined
                                                                                        .UploadFile,
                                                                                "Restore from File",
                                                                                color = ErrorRed,
                                                                                textColor =
                                                                                        ErrorRed,
                                                                                isLast = true
                                                                        ) {
                                                                                restoreLauncher
                                                                                        .launch(
                                                                                                arrayOf(
                                                                                                        "application/json",
                                                                                                        "*/*"
                                                                                                )
                                                                                        )
                                                                        }
                                                                }

                                                                if (showLogoutDialog) {
                                                                        IOSAlertDialog(
                                                                                title = "Sign Out",
                                                                                message =
                                                                                        "Are you sure you want to sign out? Your data will remain safely in the cloud, but you won't be able to sync until you sign back in.",
                                                                                onDismissRequest = {
                                                                                        showLogoutDialog =
                                                                                                false
                                                                                },
                                                                                buttons = {
                                                                                        IOSDialogButton(
                                                                                                text =
                                                                                                        "Cancel",
                                                                                                onClick = {
                                                                                                        showLogoutDialog =
                                                                                                                false
                                                                                                }
                                                                                        )
                                                                                        IOSDialogButton(
                                                                                                text =
                                                                                                        "Sign Out",
                                                                                                onClick = {
                                                                                                        showLogoutDialog =
                                                                                                                false
                                                                                                        authViewModel
                                                                                                                .signOut(
                                                                                                                        context
                                                                                                                )
                                                                                                },
                                                                                                color =
                                                                                                        ErrorRed,
                                                                                                fontWeight =
                                                                                                        FontWeight
                                                                                                                .Bold,
                                                                                                isLast =
                                                                                                        true
                                                                                        )
                                                                                }
                                                                        )
                                                                }
                                                        }
                                                        SettingsCategory.BUSINESS_PROFILE -> {
                                                                val isLogoUploading by
                                                                        viewModel.isLogoUploading
                                                                                .collectAsState()
                                                                val isSignatureUploading by
                                                                        viewModel
                                                                                .isSignatureUploading
                                                                                .collectAsState()
                                                                val displayBizName =
                                                                        bizName.ifBlank {
                                                                                "Your Business"
                                                                        }
                                                                val displayOwnerName =
                                                                        ownerName.ifBlank {
                                                                                "Add owner name"
                                                                        }
                                                                val bizInitials =
                                                                        remember(bizName) {
                                                                                bizName.trim()
                                                                                        .split(
                                                                                                Regex(
                                                                                                        "\\s+"
                                                                                                )
                                                                                        )
                                                                                        .filter {
                                                                                                it.isNotEmpty()
                                                                                        }
                                                                                        .take(2)
                                                                                        .joinToString(
                                                                                                ""
                                                                                        ) {
                                                                                                it.first()
                                                                                                        .uppercaseChar()
                                                                                                        .toString()
                                                                                        }
                                                                        }

                                                                // 1. Identity Preview Card
                                                                SettingsSection(title = "PREVIEW") {
                                                                        Row(
                                                                                modifier =
                                                                                        Modifier.fillMaxWidth()
                                                                                                .padding(
                                                                                                        16.dp
                                                                                                ),
                                                                                verticalAlignment =
                                                                                        Alignment
                                                                                                .CenterVertically
                                                                        ) {
                                                                                Box(
                                                                                        modifier =
                                                                                                Modifier.size(
                                                                                                                68.dp
                                                                                                        )
                                                                                                        .clip(
                                                                                                                RoundedCornerShape(
                                                                                                                        18.dp
                                                                                                                )
                                                                                                        )
                                                                                                        .background(
                                                                                                                if (logoUri !=
                                                                                                                                null
                                                                                                                )
                                                                                                                        MaterialTheme
                                                                                                                                .colorScheme
                                                                                                                                .surfaceVariant
                                                                                                                                .copy(
                                                                                                                                        alpha =
                                                                                                                                                0.65f
                                                                                                                                )
                                                                                                                else
                                                                                                                        MaterialTheme
                                                                                                                                .colorScheme
                                                                                                                                .primary
                                                                                                                                .copy(
                                                                                                                                        alpha =
                                                                                                                                                0.14f
                                                                                                                                )
                                                                                                        )
                                                                                                        .clickable(
                                                                                                                enabled =
                                                                                                                        !isLogoUploading
                                                                                                        ) {
                                                                                                                logoPicker
                                                                                                                        .launch(
                                                                                                                                PickVisualMediaRequest(
                                                                                                                                        ActivityResultContracts
                                                                                                                                                .PickVisualMedia
                                                                                                                                                .ImageOnly
                                                                                                                                )
                                                                                                                        )
                                                                                                        },
                                                                                        contentAlignment =
                                                                                                Alignment
                                                                                                        .Center
                                                                                ) {
                                                                                        if (logoUri !=
                                                                                                        null
                                                                                        ) {
                                                                                                AsyncImage(
                                                                                                        model =
                                                                                                                logoUri,
                                                                                                        contentDescription =
                                                                                                                "Company Logo",
                                                                                                        modifier =
                                                                                                                Modifier.fillMaxSize()
                                                                                                                        .padding(
                                                                                                                                6.dp
                                                                                                                        )
                                                                                                                        .clip(
                                                                                                                                RoundedCornerShape(
                                                                                                                                        12.dp
                                                                                                                                )
                                                                                                                        ),
                                                                                                        contentScale =
                                                                                                                ContentScale
                                                                                                                        .Fit,
                                                                                                        alpha =
                                                                                                                if (isLogoUploading
                                                                                                                )
                                                                                                                        0.45f
                                                                                                                else
                                                                                                                        1f
                                                                                                )
                                                                                        } else if (bizInitials
                                                                                                        .isNotEmpty()
                                                                                        ) {
                                                                                                Text(
                                                                                                        text =
                                                                                                                bizInitials,
                                                                                                        fontSize =
                                                                                                                22.sp,
                                                                                                        fontWeight =
                                                                                                                FontWeight
                                                                                                                        .Bold,
                                                                                                        color =
                                                                                                                MaterialTheme
                                                                                                                        .colorScheme
                                                                                                                        .primary
                                                                                                )
                                                                                        } else {
                                                                                                Icon(
                                                                                                        imageVector =
                                                                                                                Icons.Outlined
                                                                                                                        .Business,
                                                                                                        contentDescription =
                                                                                                                null,
                                                                                                        tint =
                                                                                                                MaterialTheme
                                                                                                                        .colorScheme
                                                                                                                        .primary,
                                                                                                        modifier =
                                                                                                                Modifier.size(
                                                                                                                        28.dp
                                                                                                                )
                                                                                                )
                                                                                        }
                                                                                        if (isLogoUploading
                                                                                        ) {
                                                                                                CircularProgressIndicator(
                                                                                                        modifier =
                                                                                                                Modifier.size(
                                                                                                                        22.dp
                                                                                                                ),
                                                                                                        strokeWidth =
                                                                                                                2.dp,
                                                                                                        color =
                                                                                                                MaterialTheme
                                                                                                                        .colorScheme
                                                                                                                        .primary
                                                                                                )
                                                                                        }
                                                                                }

                                                                                Spacer(
                                                                                        modifier =
                                                                                                Modifier.width(
                                                                                                        14.dp
                                                                                                )
                                                                                )

                                                                                Column(
                                                                                        modifier =
                                                                                                Modifier.weight(
                                                                                                        1f
                                                                                                )
                                                                                ) {
                                                                                        Text(
                                                                                                text =
                                                                                                        displayBizName,
                                                                                                fontSize =
                                                                                                        19.sp,
                                                                                                fontWeight =
                                                                                                        FontWeight
                                                                                                                .Bold,
                                                                                                color =
                                                                                                        if (bizName.isBlank()
                                                                                                        )
                                                                                                                MaterialTheme
                                                                                                                        .colorScheme
                                                                                                                        .onSurfaceVariant
                                                                                                        else
                                                                                                                MaterialTheme
                                                                                                                        .colorScheme
                                                                                                                        .onSurface,
                                                                                                maxLines =
                                                                                                        1,
                                                                                                overflow =
                                                                                                        TextOverflow
                                                                                                                .Ellipsis
                                                                                        )
                                                                                        Spacer(
                                                                                                modifier =
                                                                                                        Modifier.height(
                                                                                                                2.dp
                                                                                                        )
                                                                                        )
                                                                                        Text(
                                                                                                text =
                                                                                                        displayOwnerName,
                                                                                                fontSize =
                                                                                                        13.sp,
                                                                                                color =
                                                                                                        MaterialTheme
                                                                                                                .colorScheme
                                                                                                                .onSurfaceVariant,
                                                                                                maxLines =
                                                                                                        1,
                                                                                                overflow =
                                                                                                        TextOverflow
                                                                                                                .Ellipsis
                                                                                        )
                                                                                        if (phone.isNotBlank()
                                                                                        ) {
                                                                                                Spacer(
                                                                                                        modifier =
                                                                                                                Modifier.height(
                                                                                                                        6.dp
                                                                                                                )
                                                                                                )
                                                                                                Surface(
                                                                                                        shape =
                                                                                                                RoundedCornerShape(
                                                                                                                        50
                                                                                                                ),
                                                                                                        color =
                                                                                                                SuccessGreen
                                                                                                                        .copy(
                                                                                                                                alpha =
                                                                                                                                        0.12f
                                                                                                                        )
                                                                                                ) {
                                                                                                        Row(
                                                                                                                modifier =
                                                                                                                        Modifier.padding(
                                                                                                                                horizontal =
                                                                                                                                        8.dp,
                                                                                                                                vertical =
                                                                                                                                        3.dp
                                                                                                                        ),
                                                                                                                verticalAlignment =
                                                                                                                        Alignment
                                                                                                                                .CenterVertically,
                                                                                                                horizontalArrangement =
                                                                                                                        Arrangement
                                                                                                                                .spacedBy(
                                                                                                                                        4.dp
                                                                                                                                )
                                                                                                        ) {
                                                                                                                Icon(
                                                                                                                        imageVector =
                                                                                                                                Icons.Outlined
                                                                                                                                        .Phone,
                                                                                                                        contentDescription =
                                                                                                                                null,
                                                                                                                        tint =
                                                                                                                                SuccessGreen,
                                                                                                                        modifier =
                                                                                                                                Modifier.size(
                                                                                                                                        12.dp
                                                                                                                                )
                                                                                                                )
                                                                                                                Text(
                                                                                                                        text =
                                                                                                                                phone,
                                                                                                                        fontSize =
                                                                                                                                11.sp,
                                                                                                                        fontWeight =
                                                                                                                                FontWeight
                                                                                                                                        .Medium,
                                                                                                                        color =
                                                                                                                                SuccessGreen,
                                                                                                                        maxLines =
                                                                                                                                1,
                                                                                                                        overflow =
                                                                                                                                TextOverflow
                                                                                                                                        .Ellipsis
                                                                                                                )
                                                                                                        }
                                                                                                }
                                                                                        }
                                                                                }
                                                                        }
                                                                }

                                                                // 2. Details Section
                                                                SettingsSection(
                                                                        title = "BUSINESS DETAILS"
                                                                ) {
                                                                        SettingsRow(
                                                                                Icons.Outlined
                                                                                        .Business,
                                                                                "Business Name",
                                                                                bizName.ifBlank {
                                                                                        "Not set"
                                                                                },
                                                                                color =
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .primary
                                                                        ) {
                                                                                editingField =
                                                                                        "Business Name" to
                                                                                                bizName
                                                                        }
                                                                        SettingsRow(
                                                                                Icons.Outlined
                                                                                        .Person,
                                                                                "Owner Name",
                                                                                ownerName.ifBlank {
                                                                                        "Not set"
                                                                                },
                                                                                color = iOSOrange
                                                                        ) {
                                                                                editingField =
                                                                                        "Owner Name" to
                                                                                                ownerName
                                                                        }
                                                                        SettingsRow(
                                                                                Icons.Outlined
                                                                                        .Public,
                                                                                "Country Code",
                                                                                "${countryConfig.name} (${countryConfig.code})",
                                                                                color =
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .primary
                                                                        ) {
                                                                                showCountryDialog =
                                                                                        true
                                                                        }
                                                                        SettingsRow(
                                                                                Icons.Outlined
                                                                                        .Phone,
                                                                                "Phone",
                                                                                phone.ifBlank {
                                                                                        "Not set"
                                                                                },
                                                                                color =
                                                                                        SuccessGreen,
                                                                                isLast = true
                                                                        ) {
                                                                                editingField =
                                                                                        "Phone" to
                                                                                                phone
                                                                        }
                                                                }

                                                                // 3. Branding & Invoice Assets
                                                                // (Logo & Signature side-by-side)
                                                                SettingsSection(
                                                                        title =
                                                                                "BRANDING & INVOICES"
                                                                ) {
                                                                        Row(
                                                                                modifier =
                                                                                        Modifier.fillMaxWidth()
                                                                                                .padding(
                                                                                                        14.dp
                                                                                                ),
                                                                                horizontalArrangement =
                                                                                        Arrangement
                                                                                                .spacedBy(
                                                                                                        10.dp
                                                                                                )
                                                                        ) {
                                                                                @Composable
                                                                                fun BrandingAssetTile(
                                                                                        title:
                                                                                                String,
                                                                                        icon:
                                                                                                ImageVector,
                                                                                        accent:
                                                                                                Color,
                                                                                        imageUri:
                                                                                                android.net.Uri?,
                                                                                        isUploading:
                                                                                                Boolean,
                                                                                        onPick:
                                                                                                () -> Unit,
                                                                                        onDelete:
                                                                                                () -> Unit,
                                                                                        modifier:
                                                                                                Modifier =
                                                                                                Modifier
                                                                                ) {
                                                                                        Surface(
                                                                                                modifier =
                                                                                                        modifier,
                                                                                                shape =
                                                                                                        RoundedCornerShape(
                                                                                                                16.dp
                                                                                                        ),
                                                                                                color =
                                                                                                        MaterialTheme
                                                                                                                .colorScheme
                                                                                                                .surfaceVariant
                                                                                                                .copy(
                                                                                                                        alpha =
                                                                                                                                0.4f
                                                                                                                )
                                                                                        ) {
                                                                                                Column(
                                                                                                        modifier =
                                                                                                                Modifier.padding(
                                                                                                                        12.dp
                                                                                                                ),
                                                                                                        verticalArrangement =
                                                                                                                Arrangement
                                                                                                                        .spacedBy(
                                                                                                                                10.dp
                                                                                                                        )
                                                                                                ) {
                                                                                                        Row(
                                                                                                                verticalAlignment =
                                                                                                                        Alignment
                                                                                                                                .CenterVertically
                                                                                                        ) {
                                                                                                                Box(
                                                                                                                        modifier =
                                                                                                                                Modifier.size(
                                                                                                                                                26.dp
                                                                                                                                        )
                                                                                                                                        .clip(
                                                                                                                                                RoundedCornerShape(
                                                                                                                                                        8.dp
                                                                                                                                                )
                                                                                                                                        )
                                                                                                                                        .background(
                                                                                                                                                accent.copy(
                                                                                                                                                        alpha =
                                                                                                                                                                0.14f
                                                                                                                                                )
                                                                                                                                        ),
                                                                                                                        contentAlignment =
                                                                                                                                Alignment
                                                                                                                                        .Center
                                                                                                                ) {
                                                                                                                        Icon(
                                                                                                                                imageVector =
                                                                                                                                        icon,
                                                                                                                                contentDescription =
                                                                                                                                        null,
                                                                                                                                tint =
                                                                                                                                        accent,
                                                                                                                                modifier =
                                                                                                                                        Modifier.size(
                                                                                                                                                15.dp
                                                                                                                                        )
                                                                                                                        )
                                                                                                                }
                                                                                                                Spacer(
                                                                                                                        modifier =
                                                                                                                                Modifier.width(
                                                                                                                                        8.dp
                                                                                                                                )
                                                                                                                )
                                                                                                                Text(
                                                                                                                        text =
                                                                                                                                title,
                                                                                                                        fontSize =
                                                                                                                                13.sp,
                                                                                                                        fontWeight =
                                                                                                                                FontWeight
                                                                                                                                        .SemiBold,
                                                                                                                        color =
                                                                                                                                MaterialTheme
                                                                                                                                        .colorScheme
                                                                                                                                        .onSurface,
                                                                                                                        maxLines =
                                                                                                                                1,
                                                                                                                        overflow =
                                                                                                                                TextOverflow
                                                                                                                                        .Ellipsis
                                                                                                                )
                                                                                                        }

                                                                                                        Box(
                                                                                                                modifier =
                                                                                                                        Modifier.fillMaxWidth()
                                                                                                                                .height(
                                                                                                                                        76.dp
                                                                                                                                )
                                                                                                                                .clip(
                                                                                                                                        RoundedCornerShape(
                                                                                                                                                12.dp
                                                                                                                                        )
                                                                                                                                )
                                                                                                                                .background(
                                                                                                                                        if (imageUri !=
                                                                                                                                                        null
                                                                                                                                        )
                                                                                                                                                Color.White
                                                                                                                                        else
                                                                                                                                                MaterialTheme
                                                                                                                                                        .colorScheme
                                                                                                                                                        .surface
                                                                                                                                                        .copy(
                                                                                                                                                                alpha =
                                                                                                                                                                        0.7f
                                                                                                                                                        )
                                                                                                                                )
                                                                                                                                .clickable(
                                                                                                                                        enabled =
                                                                                                                                                !isUploading,
                                                                                                                                        onClick =
                                                                                                                                                onPick
                                                                                                                                ),
                                                                                                                contentAlignment =
                                                                                                                        Alignment
                                                                                                                                .Center
                                                                                                        ) {
                                                                                                                if (imageUri !=
                                                                                                                                null
                                                                                                                ) {
                                                                                                                        AsyncImage(
                                                                                                                                model =
                                                                                                                                        imageUri,
                                                                                                                                contentDescription =
                                                                                                                                        title,
                                                                                                                                modifier =
                                                                                                                                        Modifier.fillMaxSize()
                                                                                                                                                .padding(
                                                                                                                                                        8.dp
                                                                                                                                                ),
                                                                                                                                contentScale =
                                                                                                                                        ContentScale
                                                                                                                                                .Fit,
                                                                                                                                alpha =
                                                                                                                                        if (isUploading
                                                                                                                                        )
                                                                                                                                                0.4f
                                                                                                                                        else
                                                                                                                                                1f
                                                                                                                        )
                                                                                                                } else if (!isUploading
                                                                                                                ) {
                                                                                                                        Column(
                                                                                                                                horizontalAlignment =
                                                                                                                                        Alignment
                                                                                                                                                .CenterHorizontally
                                                                                                                        ) {
                                                                                                                                Icon(
                                                                                                                                        imageVector =
                                                                                                                                                Icons.Outlined
                                                                                                                                                        .AddPhotoAlternate,
                                                                                                                                        contentDescription =
                                                                                                                                                null,
                                                                                                                                        tint =
                                                                                                                                                MaterialTheme
                                                                                                                                                        .colorScheme
                                                                                                                                                        .onSurfaceVariant
                                                                                                                                                        .copy(
                                                                                                                                                                alpha =
                                                                                                                                                                        0.7f
                                                                                                                                                        ),
                                                                                                                                        modifier =
                                                                                                                                                Modifier.size(
                                                                                                                                                        22.dp
                                                                                                                                                )
                                                                                                                                )
                                                                                                                                Spacer(
                                                                                                                                        modifier =
                                                                                                                                                Modifier.height(
                                                                                                                                                        2.dp
                                                                                                                                                )
                                                                                                                                )
                                                                                                                                Text(
                                                                                                                                        text =
                                                                                                                                                "Tap to add",
                                                                                                                                        fontSize =
                                                                                                                                                11.sp,
                                                                                                                                        color =
                                                                                                                                                MaterialTheme
                                                                                                                                                        .colorScheme
                                                                                                                                                        .onSurfaceVariant
                                                                                                                                )
                                                                                                                        }
                                                                                                                }
                                                                                                                if (isUploading
                                                                                                                ) {
                                                                                                                        CircularProgressIndicator(
                                                                                                                                modifier =
                                                                                                                                        Modifier.size(
                                                                                                                                                20.dp
                                                                                                                                        ),
                                                                                                                                strokeWidth =
                                                                                                                                        2.dp,
                                                                                                                                color =
                                                                                                                                        MaterialTheme
                                                                                                                                                .colorScheme
                                                                                                                                                .primary
                                                                                                                        )
                                                                                                                }
                                                                                                        }

                                                                                                        Row(
                                                                                                                modifier =
                                                                                                                        Modifier.fillMaxWidth(),
                                                                                                                horizontalArrangement =
                                                                                                                        Arrangement
                                                                                                                                .spacedBy(
                                                                                                                                        6.dp
                                                                                                                                ),
                                                                                                                verticalAlignment =
                                                                                                                        Alignment
                                                                                                                                .CenterVertically
                                                                                                        ) {
                                                                                                                FilledTonalButton(
                                                                                                                        onClick =
                                                                                                                                onPick,
                                                                                                                        enabled =
                                                                                                                                !isUploading,
                                                                                                                        shape =
                                                                                                                                RoundedCornerShape(
                                                                                                                                        10.dp
                                                                                                                                ),
                                                                                                                        colors =
                                                                                                                                ButtonDefaults
                                                                                                                                        .filledTonalButtonColors(
                                                                                                                                                containerColor =
                                                                                                                                                        MaterialTheme
                                                                                                                                                                .colorScheme
                                                                                                                                                                .primary
                                                                                                                                                                .copy(
                                                                                                                                                                        alpha =
                                                                                                                                                                                0.12f
                                                                                                                                                                ),
                                                                                                                                                contentColor =
                                                                                                                                                        MaterialTheme
                                                                                                                                                                .colorScheme
                                                                                                                                                                .primary
                                                                                                                                        ),
                                                                                                                        elevation =
                                                                                                                                ButtonDefaults
                                                                                                                                        .buttonElevation(
                                                                                                                                                0.dp,
                                                                                                                                                0.dp,
                                                                                                                                                0.dp,
                                                                                                                                                0.dp,
                                                                                                                                                0.dp
                                                                                                                                        ),
                                                                                                                        contentPadding =
                                                                                                                                PaddingValues(
                                                                                                                                        horizontal =
                                                                                                                                                8.dp,
                                                                                                                                        vertical =
                                                                                                                                                4.dp
                                                                                                                                ),
                                                                                                                        modifier =
                                                                                                                                Modifier.weight(
                                                                                                                                                1f
                                                                                                                                        )
                                                                                                                                        .height(
                                                                                                                                                34.dp
                                                                                                                                        )
                                                                                                                ) {
                                                                                                                        Text(
                                                                                                                                text =
                                                                                                                                        if (imageUri !=
                                                                                                                                                        null
                                                                                                                                        )
                                                                                                                                                "Replace"
                                                                                                                                        else
                                                                                                                                                "Upload",
                                                                                                                                fontSize =
                                                                                                                                        12.sp,
                                                                                                                                fontWeight =
                                                                                                                                        FontWeight
                                                                                                                                                .SemiBold,
                                                                                                                                maxLines =
                                                                                                                                        1
                                                                                                                        )
                                                                                                                }
                                                                                                                if (imageUri !=
                                                                                                                                null
                                                                                                                ) {
                                                                                                                        Surface(
                                                                                                                                onClick =
                                                                                                                                        onDelete,
                                                                                                                                enabled =
                                                                                                                                        !isUploading,
                                                                                                                                modifier =
                                                                                                                                        Modifier.size(
                                                                                                                                                34.dp
                                                                                                                                        ),
                                                                                                                                shape =
                                                                                                                                        RoundedCornerShape(
                                                                                                                                                10.dp
                                                                                                                                        ),
                                                                                                                                color =
                                                                                                                                        ErrorRed.copy(
                                                                                                                                                alpha =
                                                                                                                                                        0.10f
                                                                                                                                        )
                                                                                                                        ) {
                                                                                                                                Box(
                                                                                                                                        contentAlignment =
                                                                                                                                                Alignment
                                                                                                                                                        .Center
                                                                                                                                ) {
                                                                                                                                        Icon(
                                                                                                                                                imageVector =
                                                                                                                                                        Icons.Outlined
                                                                                                                                                                .Delete,
                                                                                                                                                contentDescription =
                                                                                                                                                        "Remove $title",
                                                                                                                                                tint =
                                                                                                                                                        ErrorRed,
                                                                                                                                                modifier =
                                                                                                                                                        Modifier.size(
                                                                                                                                                                16.dp
                                                                                                                                                        )
                                                                                                                                        )
                                                                                                                                }
                                                                                                                        }
                                                                                                                }
                                                                                                        }
                                                                                                }
                                                                                        }
                                                                                }

                                                                                BrandingAssetTile(
                                                                                        title =
                                                                                                "Logo",
                                                                                        icon =
                                                                                                Icons.Outlined
                                                                                                        .Image,
                                                                                        accent =
                                                                                                ErrorRed,
                                                                                        imageUri =
                                                                                                logoUri,
                                                                                        isUploading =
                                                                                                isLogoUploading,
                                                                                        onPick = {
                                                                                                logoPicker
                                                                                                        .launch(
                                                                                                                PickVisualMediaRequest(
                                                                                                                        ActivityResultContracts
                                                                                                                                .PickVisualMedia
                                                                                                                                .ImageOnly
                                                                                                                )
                                                                                                        )
                                                                                        },
                                                                                        onDelete = {
                                                                                                viewModel
                                                                                                        .updateCompanyLogoUri(
                                                                                                                context,
                                                                                                                null
                                                                                                        )
                                                                                        },
                                                                                        modifier =
                                                                                                Modifier.weight(
                                                                                                        1f
                                                                                                )
                                                                                )

                                                                                BrandingAssetTile(
                                                                                        title =
                                                                                                "Signature",
                                                                                        icon =
                                                                                                Icons.Outlined
                                                                                                        .Edit,
                                                                                        accent =
                                                                                                iOSPurple,
                                                                                        imageUri =
                                                                                                signatureUri,
                                                                                        isUploading =
                                                                                                isSignatureUploading,
                                                                                        onPick = {
                                                                                                signaturePicker
                                                                                                        .launch(
                                                                                                                PickVisualMediaRequest(
                                                                                                                        ActivityResultContracts
                                                                                                                                .PickVisualMedia
                                                                                                                                .ImageOnly
                                                                                                                )
                                                                                                        )
                                                                                        },
                                                                                        onDelete = {
                                                                                                viewModel
                                                                                                        .updateSignatureUri(
                                                                                                                context,
                                                                                                                null
                                                                                                        )
                                                                                        },
                                                                                        modifier =
                                                                                                Modifier.weight(
                                                                                                        1f
                                                                                                )
                                                                                )
                                                                        }
                                                                }
                                                        }
                                                        SettingsCategory.PRIVACY_SECURITY -> {
                                                                val biometricStatus =
                                                                        rememberBiometricAvailability(
                                                                                context
                                                                        )
                                                                PrivacySecurityContent(
                                                                        appLock = appLock,
                                                                        biometrics = biometrics,
                                                                        biometricStatus =
                                                                                biometricStatus,
                                                                        autoLockTimeoutSeconds =
                                                                                autoLockTimeout,
                                                                        hideScreenPreview =
                                                                                hideScreenPreview,
                                                                        isUsingDefaultPin =
                                                                                isUsingDefaultPin,
                                                                        onToggleAppLock = { enabled ->
                                                                                haptic.performHapticFeedback(
                                                                                        HapticFeedbackType
                                                                                                .LongPress
                                                                                )
                                                                                pinModalMode =
                                                                                        if (enabled)
                                                                                                PinModalMode
                                                                                                        .SETUP
                                                                                        else
                                                                                                PinModalMode
                                                                                                        .VERIFY_DISABLE
                                                                        },
                                                                        onToggleBiometrics = {
                                                                                enabled ->
                                                                                haptic.performHapticFeedback(
                                                                                        HapticFeedbackType
                                                                                                .LongPress
                                                                                )
                                                                                viewModel
                                                                                        .toggleBiometrics(
                                                                                                enabled
                                                                                        )
                                                                        },
                                                                        onOpenDeviceSecurity = {
                                                                                runCatching {
                                                                                        context.startActivity(
                                                                                                android.content
                                                                                                        .Intent(
                                                                                                                android.provider
                                                                                                                        .Settings
                                                                                                                        .ACTION_SECURITY_SETTINGS
                                                                                                        )
                                                                                        )
                                                                                }.onFailure {
                                                                                        Toast.makeText(
                                                                                                context,
                                                                                                "Open device Settings to enroll biometrics.",
                                                                                                Toast.LENGTH_SHORT
                                                                                        )
                                                                                                .show()
                                                                                }
                                                                        },
                                                                        onChangePin = {
                                                                                pinModalMode =
                                                                                        PinModalMode
                                                                                                .CHANGE
                                                                        },
                                                                        onAutoLockSelected = {
                                                                                seconds ->
                                                                                haptic.performHapticFeedback(
                                                                                        HapticFeedbackType
                                                                                                .TextHandleMove
                                                                                )
                                                                                viewModel
                                                                                        .setAutoLockTimeoutSeconds(
                                                                                                seconds
                                                                                        )
                                                                        },
                                                                        onToggleHidePreview = {
                                                                                enabled ->
                                                                                haptic.performHapticFeedback(
                                                                                        HapticFeedbackType
                                                                                                .LongPress
                                                                                )
                                                                                viewModel
                                                                                        .toggleHideScreenPreview(
                                                                                                enabled
                                                                                        )
                                                                        },
                                                                        onLockNow = {
                                                                                haptic.performHapticFeedback(
                                                                                        HapticFeedbackType
                                                                                                .TextHandleMove
                                                                                )
                                                                                viewModel.lock()
                                                                        }
                                                                )
                                                        }
                                                        SettingsCategory.PREFERENCES -> {
                                                                SettingsSection(
                                                                        title = "APPEARANCE"
                                                                ) {
                                                                        ThemeModeRow(
                                                                                currentMode =
                                                                                        themeMode,
                                                                                onModeSelected = {
                                                                                        mode ->
                                                                                        haptic.performHapticFeedback(
                                                                                                HapticFeedbackType
                                                                                                        .TextHandleMove
                                                                                        )
                                                                                        viewModel
                                                                                                .setThemeMode(
                                                                                                        mode
                                                                                                )
                                                                                }
                                                                        )
                                                                }

                                                                SettingsSection(
                                                                        title = "DOCK & NAVIGATION"
                                                                ) {
                                                                        SettingsRow(
                                                                                Icons.Outlined
                                                                                        .ViewCarousel,
                                                                                "Customize Dock",
                                                                                color = SuccessGreen
                                                                        ) {
                                                                                showDockCustomizationModal =
                                                                                        true
                                                                        }
                                                                        SettingsToggleRow(
                                                                                Icons.Outlined
                                                                                        .BlurOn,
                                                                                "Liquid Glass Dock",
                                                                                liquidGlass,
                                                                                color =
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .primary,
                                                                                isLast =
                                                                                        !liquidGlass
                                                                        ) {
                                                                                haptic.performHapticFeedback(
                                                                                        HapticFeedbackType
                                                                                                .LongPress
                                                                                )
                                                                                viewModel
                                                                                        .toggleLiquidGlass(
                                                                                                it
                                                                                        )
                                                                        }
                                                                        if (liquidGlass) {
                                                                                DockGlassIntensityRow(
                                                                                        glassIntensity,
                                                                                        viewModel::setLiquidGlassIntensity
                                                                                )
                                                                        }
                                                                }

                                                                SettingsSection(
                                                                        title = "DEFAULTS"
                                                                ) {
                                                                        SettingsRow(
                                                                                Icons.Outlined
                                                                                        .LocalShipping,
                                                                                "Oil Change Interval",
                                                                                "$oilInterval km",
                                                                                color = iOSOrange,
                                                                                isLast = true
                                                                        ) {
                                                                                editingField =
                                                                                        "Oil Interval" to
                                                                                                oilInterval
                                                                                                        .toString()
                                                                        }
                                                                }
                                                        }
                                                }
                                        }
                                }
                        }
                        Spacer(modifier = Modifier.height(100.dp))
                }

                // Modals
                editingField?.let { field ->
                        EditFieldDialog(field, onDismiss = { editingField = null }) {
                                when (field.first) {
                                        "Business Name" -> viewModel.updateBusinessName(it)
                                        "Owner Name" -> viewModel.updateOwnerName(it)
                                        "Phone" -> viewModel.updateBusinessPhone(it)
                                        "Oil Interval" ->
                                                viewModel.setOilChangeIntervalKm(
                                                        it.toIntOrNull() ?: 3000
                                                )
                                }
                                editingField = null
                        }
                }

                pinModalMode?.let { mode ->
                        PinKeypadModal(
                                mode = mode,
                                onVerifyCurrentPin = { entered -> viewModel.verifyPin(entered) },
                                onDismiss = { pinModalMode = null },
                                onComplete = { pin ->
                                        when (mode) {
                                                PinModalMode.SETUP -> {
                                                        viewModel.setPinAndEnable(pin)
                                                        Toast.makeText(
                                                                        context,
                                                                        "App Lock enabled",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                }
                                                PinModalMode.CHANGE -> {
                                                        viewModel.changePin(pin)
                                                        Toast.makeText(
                                                                        context,
                                                                        "Passcode updated",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                }
                                                PinModalMode.VERIFY_DISABLE -> {
                                                        viewModel.toggleAppLock(false)
                                                        Toast.makeText(
                                                                        context,
                                                                        "App Lock turned off",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                }
                                        }
                                        pinModalMode = null
                                }
                        )
                }

                if (showBackupsModal) {
                        AutoBackupsModal(
                                viewModel = viewModel,
                                authViewModel = authViewModel,
                                onSelectSnapshotForPreview = { parsed, label ->
                                        showBackupsModal = false
                                        pendingRestore = parsed to label
                                },
                                onDismiss = { showBackupsModal = false }
                        )
                }

                pendingRestore?.let { (parsed, sourceLabel) ->
                        RestorePreviewSheet(
                                parsed = parsed,
                                sourceLabel = sourceLabel,
                                canPushToCloud = authViewModel.canPushToCloud(),
                                currentAccountUid = authViewModel.currentAccountUid(),
                                isRestoring = isPerformingRestore,
                                onConfirmRestore = { pushToCloud ->
                                        isPerformingRestore = true
                                        authViewModel.performRestore(
                                                context = context,
                                                parsed = parsed,
                                                pushToCloud = pushToCloud,
                                                onSuccess = { safetySaved ->
                                                        isPerformingRestore = false
                                                        pendingRestore = null
                                                        viewModel.refreshSnapshots(context)
                                                        val msg =
                                                                if (safetySaved) {
                                                                        "Restore complete. Safety snapshot saved."
                                                                } else {
                                                                        "Restore complete!"
                                                                }
                                                        Toast.makeText(
                                                                        context,
                                                                        msg,
                                                                        Toast.LENGTH_LONG
                                                                )
                                                                .show()
                                                },
                                                onError = { error ->
                                                        isPerformingRestore = false
                                                        Toast.makeText(
                                                                        context,
                                                                        "Restore Failed: $error",
                                                                        Toast.LENGTH_LONG
                                                                )
                                                                .show()
                                                }
                                        )
                                },
                                onDismiss = { if (!isPerformingRestore) pendingRestore = null }
                        )
                }

                if (showDockCustomizationModal) {
                        DockCustomizationDialog(
                                currentItems = dockItems,
                                onDismiss = { showDockCustomizationModal = false },
                                onSave = { selected -> viewModel.updateDockItems(selected) }
                        )
                }

                if (showLoginDialog) {
                        LoginDialog(
                                viewModel = authViewModel,
                                onDismiss = { showLoginDialog = false },
                                onGoogleSignIn = {
                                        showLoginDialog = false
                                        googleSignInLauncher.launch(
                                                authViewModel.getGoogleSignInClient(context)
                                                        .signInIntent
                                        )
                                },
                                onAuthSuccess = { isNewUser ->
                                        if (isNewUser) {
                                                authViewModel.confirmLogin(true)
                                                Toast.makeText(
                                                                context,
                                                                "Cloud Sync Enabled!",
                                                                Toast.LENGTH_SHORT
                                                        )
                                                        .show()
                                        } else {
                                                showRestoreWarning = true
                                        }
                                }
                        )
                }

                if (showRestoreWarning) {
                        IOSAlertDialog(
                                onDismissRequest = { showRestoreWarning = false },
                                title = "Restore Cloud Data?",
                                message =
                                        "We found existing data on the cloud. This will REPLACE all guest data on this device with your cloud backup. A restart will be required.",
                                buttons = {
                                        IOSDialogButton(
                                                text = "Cancel",
                                                onClick = { showRestoreWarning = false }
                                        )
                                        IOSDialogButton(
                                                text = "Restore",
                                                fontWeight = FontWeight.Bold,
                                                isLast = true,
                                                onClick = {
                                                        showRestoreWarning = false
                                                        authViewModel.confirmLogin(false)
                                                        Toast.makeText(
                                                                        context,
                                                                        "Restoring from Cloud...",
                                                                        Toast.LENGTH_SHORT
                                                                )
                                                                .show()
                                                }
                                        )
                                }
                        )
                }

                if (showConflictDialog) {
                        IOSAlertDialog(
                                onDismissRequest = { authViewModel.handleCollisionCancel() },
                                title = "Account Already Exists",
                                message =
                                        "This Google account already has backed-up data. Do you want to Erase Guest Data & Restore Cloud Data or Cancel?",
                                buttons = {
                                        IOSDialogButton(
                                                text = "Cancel",
                                                onClick = { authViewModel.handleCollisionCancel() }
                                        )
                                        IOSDialogButton(
                                                text = "Restore Cloud Data",
                                                color = ErrorRed,
                                                fontWeight = FontWeight.Bold,
                                                isLast = true,
                                                onClick = {
                                                        authViewModel.handleCollisionRestore(
                                                                context
                                                        ) {
                                                                Toast.makeText(
                                                                                context,
                                                                                "Data Restored from Cloud!",
                                                                                Toast.LENGTH_SHORT
                                                                        )
                                                                        .show()
                                                        }
                                                }
                                        )
                                }
                        )
                }

                var showCustomCountryDialog by remember { mutableStateOf(false) }
                var customCountryCodeInput by remember { mutableStateOf("") }

                if (showCustomCountryDialog) {
                        com.example.awancoalledger.ui.components.IOSAlertDialog(
                                onDismissRequest = { showCustomCountryDialog = false },
                                title = "Custom Country Code",
                                message = "Enter your custom country code (e.g., +33)",
                                content = {
                                        androidx.compose.material3.OutlinedTextField(
                                                value = customCountryCodeInput,
                                                onValueChange = { customCountryCodeInput = it },
                                                modifier =
                                                        Modifier.fillMaxWidth()
                                                                .padding(
                                                                        horizontal = 16.dp,
                                                                        vertical = 8.dp
                                                                ),
                                                keyboardOptions =
                                                        androidx.compose.foundation.text
                                                                .KeyboardOptions(
                                                                        keyboardType =
                                                                                androidx.compose.ui
                                                                                        .text.input
                                                                                        .KeyboardType
                                                                                        .Phone
                                                                ),
                                                singleLine = true
                                        )
                                },
                                buttons = {
                                        IOSDialogButton(
                                                text = "Cancel",
                                                onClick = { showCustomCountryDialog = false },
                                                color = ErrorRed
                                        )
                                        IOSDialogButton(
                                                text = "Save",
                                                onClick = {
                                                        val code = customCountryCodeInput.trim()
                                                        if (code.isNotEmpty()) {
                                                                val finalCode =
                                                                        if (code.startsWith("+"))
                                                                                code
                                                                        else "+$code"
                                                                viewModel.updateCountryCode(
                                                                        finalCode
                                                                )
                                                        }
                                                        showCustomCountryDialog = false
                                                        showCountryDialog = false
                                                },
                                                fontWeight =
                                                        androidx.compose.ui.text.font.FontWeight
                                                                .Bold,
                                                isLast = true
                                        )
                                }
                        )
                }

                if (showCountryDialog) {
                        CountrySelectionModal(
                                onDismiss = { showCountryDialog = false },
                                onCustomRequest = { showCustomCountryDialog = true },
                                onCountrySelected = { config ->
                                        viewModel.updateCountryCode(config.code)
                                        showCountryDialog = false
                                }
                        )
                }
        }
}
