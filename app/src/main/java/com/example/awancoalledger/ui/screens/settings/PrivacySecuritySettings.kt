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

enum class PinModalMode {
        SETUP,
        CHANGE,
        VERIFY_DISABLE
}

internal enum class BiometricAvailability {
        AVAILABLE,
        NONE_ENROLLED,
        UNAVAILABLE
}

@Composable
internal fun rememberBiometricAvailability(context: android.content.Context): BiometricAvailability {
        val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        fun check(): BiometricAvailability {
                val authenticators =
                        androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                                androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
                return when (
                        androidx.biometric.BiometricManager.from(context)
                                .canAuthenticate(authenticators)
                ) {
                        androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS ->
                                BiometricAvailability.AVAILABLE
                        androidx.biometric.BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
                                BiometricAvailability.NONE_ENROLLED
                        else -> BiometricAvailability.UNAVAILABLE
                }
        }
        var status by remember { mutableStateOf(check()) }
        DisposableEffect(lifecycleOwner, context) {
                val observer =
                        androidx.lifecycle.LifecycleEventObserver { _, event ->
                                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                                        status = check()
                                }
                        }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
        return status
}

private fun autoLockLabel(seconds: Int): String =
        when (seconds) {
                SettingsRepository.AUTO_LOCK_IMMEDIATE -> "Immediately"
                SettingsRepository.AUTO_LOCK_1_MIN -> "1 min"
                SettingsRepository.AUTO_LOCK_5_MIN -> "5 min"
                SettingsRepository.AUTO_LOCK_15_MIN -> "15 min"
                SettingsRepository.AUTO_LOCK_ON_RESTART -> "On restart"
                else -> "1 min"
        }

@Composable
internal fun PrivacySecurityContent(
        appLock: Boolean,
        biometrics: Boolean,
        biometricStatus: BiometricAvailability,
        autoLockTimeoutSeconds: Int,
        hideScreenPreview: Boolean,
        isUsingDefaultPin: Boolean,
        onToggleAppLock: (Boolean) -> Unit,
        onToggleBiometrics: (Boolean) -> Unit,
        onOpenDeviceSecurity: () -> Unit,
        onChangePin: () -> Unit,
        onAutoLockSelected: (Int) -> Unit,
        onToggleHidePreview: (Boolean) -> Unit,
        onLockNow: () -> Unit
) {
        val colors = MaterialTheme.colorScheme
        val isDark = colors.background.luminance() < 0.5f
        val accent = if (appLock) SuccessGreen else iOSOrange
        val statusTitle = if (appLock) "App Lock Active" else "App Lock Is Off"
        val statusSubtitle =
                when {
                        !appLock ->
                                "Set a 4-digit passcode to protect balances and records on this device."
                        isUsingDefaultPin ->
                                "Using the default passcode — tap Change Passcode below to personalize it."
                        biometrics && biometricStatus == BiometricAvailability.AVAILABLE ->
                                "Passcode & biometrics enabled · Locks ${autoLockLabel(autoLockTimeoutSeconds).lowercase()}"
                        else ->
                                "Passcode enabled · Locks ${autoLockLabel(autoLockTimeoutSeconds).lowercase()}"
                }

        SettingsSection(title = "") {
                Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Box(
                                        modifier =
                                                Modifier.size(46.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(accent.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Icon(
                                                imageVector =
                                                        if (appLock) Icons.Outlined.VerifiedUser
                                                        else Icons.Outlined.Shield,
                                                contentDescription = null,
                                                tint = accent,
                                                modifier = Modifier.size(24.dp)
                                        )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                                Text(
                                                        text = statusTitle,
                                                        fontSize = 17.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colors.onSurface
                                                )
                                                Box(
                                                        modifier =
                                                                Modifier.clip(CircleShape)
                                                                        .background(
                                                                                accent.copy(
                                                                                        alpha =
                                                                                                0.14f
                                                                                )
                                                                        )
                                                                        .padding(
                                                                                horizontal = 8.dp,
                                                                                vertical = 2.dp
                                                                        )
                                                ) {
                                                        Text(
                                                                text =
                                                                        if (appLock) "Protected"
                                                                        else "Off",
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = accent
                                                        )
                                                }
                                        }
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                                text = statusSubtitle,
                                                fontSize = 13.sp,
                                                lineHeight = 18.sp,
                                                color = colors.onSurfaceVariant
                                        )
                                }
                        }
                        if (appLock) {
                                Spacer(modifier = Modifier.height(14.dp))
                                Surface(
                                        onClick = onLockNow,
                                        shape = RoundedCornerShape(12.dp),
                                        color =
                                                if (isDark) Color.White.copy(alpha = 0.08f)
                                                else Color.Black.copy(alpha = 0.05f),
                                        modifier = Modifier.fillMaxWidth()
                                ) {
                                        Row(
                                                modifier =
                                                        Modifier.fillMaxWidth()
                                                                .padding(vertical = 10.dp),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                        ) {
                                                Icon(
                                                        imageVector = Icons.Outlined.Lock,
                                                        contentDescription = null,
                                                        tint = colors.primary,
                                                        modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                        text = "Lock App Now",
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colors.primary
                                                )
                                        }
                                }
                        }
                }
        }

        SettingsSection(title = "APP LOCK") {
                SecurityToggleRow(
                        icon = Icons.Outlined.Lock,
                        iconTint = colors.primary,
                        title = "App Lock",
                        subtitle =
                                if (appLock) "4-digit passcode required"
                                else "Protect app with a 4-digit passcode",
                        checked = appLock,
                        isLast = !appLock,
                        onCheckedChange = onToggleAppLock
                )
                AnimatedVisibility(visible = appLock) {
                        Column {
                                val bioEnabledOnDevice =
                                        biometricStatus == BiometricAvailability.AVAILABLE
                                val bioSubtitle =
                                        when (biometricStatus) {
                                                BiometricAvailability.AVAILABLE ->
                                                        "Use fingerprint or face to unlock"
                                                BiometricAvailability.NONE_ENROLLED ->
                                                        "Not set up yet · Tap to open device settings"
                                                BiometricAvailability.UNAVAILABLE ->
                                                        "Not available on this device"
                                        }
                                SecurityToggleRow(
                                        icon = Icons.Outlined.Fingerprint,
                                        iconTint = SuccessGreen,
                                        title = "Biometric Unlock",
                                        subtitle = bioSubtitle,
                                        checked = biometrics && bioEnabledOnDevice,
                                        enabled = bioEnabledOnDevice,
                                        onRowClick =
                                                if (biometricStatus ==
                                                                BiometricAvailability.NONE_ENROLLED
                                                )
                                                        onOpenDeviceSecurity
                                                else null,
                                        onCheckedChange = onToggleBiometrics
                                )
                                SecurityActionRow(
                                        icon = Icons.Outlined.Password,
                                        iconTint = iOSPurple,
                                        title = "Change Passcode",
                                        subtitle =
                                                if (isUsingDefaultPin)
                                                        "Replace default 1234 passcode"
                                                else "Verify current passcode first",
                                        trailingText = if (isUsingDefaultPin) "Default" else "••••",
                                        trailingColor =
                                                if (isUsingDefaultPin) iOSOrange
                                                else colors.onSurfaceVariant,
                                        onClick = onChangePin
                                )
                                AutoLockTimeoutRow(
                                        currentTimeoutSeconds = autoLockTimeoutSeconds,
                                        onTimeoutSelected = onAutoLockSelected
                                )
                        }
                }
        }

        SettingsSection(title = "PRIVACY") {
                SecurityToggleRow(
                        icon = Icons.Outlined.VisibilityOff,
                        iconTint = iOSOrange,
                        title = "Hide Screen Preview",
                        subtitle = "Masks balances in Recents & blocks screenshots",
                        checked = hideScreenPreview,
                        isLast = true,
                        onCheckedChange = onToggleHidePreview
                )
        }

        Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.Top
        ) {
                Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.padding(top = 1.dp).size(15.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                        text =
                                "Biometric verification stays strictly on your device and is never stored or synced by Coal Ledger. Auto-lock only triggers after leaving the app for the chosen duration.",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = colors.onSurfaceVariant.copy(alpha = 0.8f)
                )
        }
}

@Composable
private fun SecurityToggleRow(
        icon: ImageVector,
        iconTint: Color,
        title: String,
        subtitle: String,
        checked: Boolean,
        enabled: Boolean = true,
        isLast: Boolean = false,
        onRowClick: (() -> Unit)? = null,
        onCheckedChange: (Boolean) -> Unit
) {
        val colors = MaterialTheme.colorScheme
        Column {
                Row(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .then(
                                                if (onRowClick != null)
                                                        Modifier.clickable(onClick = onRowClick)
                                                else Modifier
                                        )
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        Box(
                                modifier =
                                        Modifier.size(30.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                        iconTint.copy(
                                                                alpha = if (enabled) 0.14f else 0.08f
                                                        )
                                                ),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint =
                                                if (enabled) iconTint
                                                else iconTint.copy(alpha = 0.45f),
                                        modifier = Modifier.size(17.dp)
                                )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                        text = title,
                                        color =
                                                if (enabled) colors.onSurface
                                                else colors.onSurface.copy(alpha = 0.5f),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium
                                )
                                Text(
                                        text = subtitle,
                                        color = colors.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                )
                        }
                        IosSwitch(
                                checked = checked,
                                onCheckedChange = { newVal ->
                                        if (enabled) onCheckedChange(newVal)
                                },
                                enabled = enabled
                        )
                }
                if (!isLast) {
                        HorizontalDivider(
                                modifier = Modifier.padding(start = 58.dp),
                                color = colors.outline.copy(alpha = 0.1f)
                        )
                }
        }
}

@Composable
private fun SecurityActionRow(
        icon: ImageVector,
        iconTint: Color,
        title: String,
        subtitle: String,
        trailingText: String? = null,
        trailingColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
        isLast: Boolean = false,
        onClick: () -> Unit
) {
        val colors = MaterialTheme.colorScheme
        Column {
                Row(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .clickable(onClick = onClick)
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        Box(
                                modifier =
                                        Modifier.size(30.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(iconTint.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = iconTint,
                                        modifier = Modifier.size(17.dp)
                                )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                        text = title,
                                        color = colors.onSurface,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium
                                )
                                Text(
                                        text = subtitle,
                                        color = colors.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                )
                        }
                        if (!trailingText.isNullOrBlank()) {
                                Text(
                                        text = trailingText,
                                        color = trailingColor,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(end = 4.dp)
                                )
                        }
                        Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.size(18.dp)
                        )
                }
                if (!isLast) {
                        HorizontalDivider(
                                modifier = Modifier.padding(start = 58.dp),
                                color = colors.outline.copy(alpha = 0.1f)
                        )
                }
        }
}

@Composable
private fun AutoLockTimeoutRow(
        currentTimeoutSeconds: Int,
        onTimeoutSelected: (Int) -> Unit
) {
        val options =
                listOf(
                        SettingsRepository.AUTO_LOCK_IMMEDIATE to "Now",
                        SettingsRepository.AUTO_LOCK_1_MIN to "1m",
                        SettingsRepository.AUTO_LOCK_5_MIN to "5m",
                        SettingsRepository.AUTO_LOCK_15_MIN to "15m",
                        SettingsRepository.AUTO_LOCK_ON_RESTART to "Restart"
                )
        val colors = MaterialTheme.colorScheme
        val isDark = colors.background.luminance() < 0.5f
        val trackColor =
                if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.055f)
        val activeBg = if (isDark) Color(0xFF3A3A3C) else Color.White

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        Box(
                                modifier =
                                        Modifier.size(30.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(colors.primary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(
                                        imageVector = Icons.Outlined.Timer,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(17.dp)
                                )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                                text = "Require Passcode",
                                color = colors.onSurface,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                        )
                        Text(
                                text = autoLockLabel(currentTimeoutSeconds),
                                color = colors.onSurfaceVariant,
                                fontSize = 13.sp
                        )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(trackColor)
                                        .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                        options.forEach { (seconds, label) ->
                                val selected = currentTimeoutSeconds == seconds
                                val bgColor by
                                        animateColorAsState(
                                                targetValue =
                                                        if (selected) activeBg
                                                        else Color.Transparent,
                                                label = "autoLockBg"
                                        )
                                val textColor by
                                        animateColorAsState(
                                                targetValue =
                                                        if (selected) colors.onSurface
                                                        else colors.onSurfaceVariant,
                                                label = "autoLockText"
                                        )
                                Box(
                                        modifier =
                                                Modifier.weight(1f)
                                                        .height(34.dp)
                                                        .clip(RoundedCornerShape(9.dp))
                                                        .background(bgColor)
                                                        .clickable { onTimeoutSelected(seconds) },
                                        contentAlignment = Alignment.Center
                                ) {
                                        Text(
                                                text = label,
                                                fontSize = 12.sp,
                                                fontWeight =
                                                        if (selected) FontWeight.SemiBold
                                                        else FontWeight.Medium,
                                                color = textColor,
                                                maxLines = 1
                                        )
                                }
                        }
                }
        }
}

private enum class PinModalStep {
        VERIFY_CURRENT,
        ENTER_NEW,
        CONFIRM_NEW
}

@Composable
fun PinKeypadModal(
        mode: PinModalMode = PinModalMode.SETUP,
        onVerifyCurrentPin: (String) -> Boolean = { true },
        onDismiss: () -> Unit,
        onComplete: (String) -> Unit
) {
        val initialStep =
                when (mode) {
                        PinModalMode.SETUP -> PinModalStep.ENTER_NEW
                        PinModalMode.CHANGE, PinModalMode.VERIFY_DISABLE ->
                                PinModalStep.VERIFY_CURRENT
                }
        val totalSteps =
                when (mode) {
                        PinModalMode.SETUP -> 2
                        PinModalMode.CHANGE -> 3
                        PinModalMode.VERIFY_DISABLE -> 1
                }
        var step by remember(mode) { mutableStateOf(initialStep) }
        var pin by remember { mutableStateOf("") }
        var firstPin by remember { mutableStateOf("") }
        var errorMessage by remember { mutableStateOf<String?>(null) }
        var errorTrigger by remember { mutableIntStateOf(0) }
        val shakeOffset = remember { androidx.compose.animation.core.Animatable(0f) }
        val haptic = LocalHapticFeedback.current
        val motion = rememberMacOSPopupState(onClosed = onDismiss)
        val shape = remember { RoundedCornerShape(32.dp) }
        val colors = MaterialTheme.colorScheme

        val stepIndex =
                when (mode) {
                        PinModalMode.SETUP -> if (step == PinModalStep.ENTER_NEW) 1 else 2
                        PinModalMode.CHANGE ->
                                when (step) {
                                        PinModalStep.VERIFY_CURRENT -> 1
                                        PinModalStep.ENTER_NEW -> 2
                                        PinModalStep.CONFIRM_NEW -> 3
                                }
                        PinModalMode.VERIFY_DISABLE -> 1
                }
        val title =
                when (step) {
                        PinModalStep.VERIFY_CURRENT -> "Enter Current Passcode"
                        PinModalStep.ENTER_NEW ->
                                if (mode == PinModalMode.CHANGE) "New Passcode"
                                else "Create Passcode"
                        PinModalStep.CONFIRM_NEW -> "Confirm Passcode"
                }
        val subtitle =
                when (step) {
                        PinModalStep.VERIFY_CURRENT ->
                                if (mode == PinModalMode.VERIFY_DISABLE)
                                        "Verify to turn off App Lock"
                                else "Confirm your identity to continue"
                        PinModalStep.ENTER_NEW -> "Choose a 4-digit passcode"
                        PinModalStep.CONFIRM_NEW -> "Re-enter your 4-digit passcode"
                }

        LaunchedEffect(errorTrigger) {
                if (errorTrigger > 0) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        shakeOffset.animateTo(
                                -12f,
                                androidx.compose.animation.core.tween(
                                        45,
                                        easing = androidx.compose.animation.core.LinearEasing
                                )
                        )
                        shakeOffset.animateTo(
                                12f,
                                androidx.compose.animation.core.tween(
                                        45,
                                        easing = androidx.compose.animation.core.LinearEasing
                                )
                        )
                        shakeOffset.animateTo(
                                -8f,
                                androidx.compose.animation.core.tween(
                                        45,
                                        easing = androidx.compose.animation.core.LinearEasing
                                )
                        )
                        shakeOffset.animateTo(
                                8f,
                                androidx.compose.animation.core.tween(
                                        45,
                                        easing = androidx.compose.animation.core.LinearEasing
                                )
                        )
                        shakeOffset.animateTo(
                                0f,
                                androidx.compose.animation.core.tween(
                                        50,
                                        easing =
                                                androidx.compose.animation.core
                                                        .LinearOutSlowInEasing
                                )
                        )
                        kotlinx.coroutines.delay(180)
                        pin = ""
                }
        }

        val isDark = colors.background.luminance() < 0.5f
        val scrimColor = Color.Black.copy(alpha = if (isDark) 0.42f else 0.24f)

        androidx.compose.ui.window.Dialog(
                onDismissRequest = motion::requestClose,
                properties =
                        androidx.compose.ui.window.DialogProperties(
                                usePlatformDefaultWidth = false,
                                decorFitsSystemWindows = false
                        )
        ) {
                val dialogWindow =
                        (androidx.compose.ui.platform.LocalView.current.parent as?
                                        androidx.compose.ui.window.DialogWindowProvider)
                                ?.window
                SideEffect { dialogWindow?.setDimAmount(0f) }
                androidx.activity.compose.BackHandler { motion.requestClose() }

                Box(
                        modifier =
                                Modifier.fillMaxSize()
                                        .macOSPopupScrim(motion, scrimColor)
                                        .clickable(
                                                indication = null,
                                                interactionSource =
                                                        remember {
                                                                androidx.compose.foundation
                                                                        .interaction
                                                                        .MutableInteractionSource()
                                                        },
                                                onClick = motion::requestClose
                                        ),
                        contentAlignment = Alignment.Center
                ) {
                Column(
                        modifier =
                                Modifier.width(320.dp)
                                        .macOSPopupMotion(motion, 32.dp)
                                        .jellyPopIn(animateIn = false)
                                        .clip(shape)
                                        .alertGlass(shape)
                                        .clickable(
                                                indication = null,
                                                interactionSource =
                                                        remember {
                                                                androidx.compose.foundation.interaction
                                                                        .MutableInteractionSource()
                                                        },
                                                onClick = {}
                                        )
                ) {
                        Column(
                                modifier =
                                        Modifier.fillMaxWidth()
                                                .macOSPopupContent(motion)
                                                .padding(horizontal = 24.dp, vertical = 22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                                Box(
                                        modifier =
                                                Modifier.size(44.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(
                                                                (if (errorMessage != null) ErrorRed
                                                                        else colors.primary)
                                                                        .copy(alpha = 0.14f)
                                                        ),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Icon(
                                                imageVector =
                                                        if (step == PinModalStep.VERIFY_CURRENT)
                                                                Icons.Outlined.Lock
                                                        else Icons.Outlined.Password,
                                                contentDescription = null,
                                                tint =
                                                        if (errorMessage != null) ErrorRed
                                                        else colors.primary,
                                                modifier = Modifier.size(22.dp)
                                        )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                        text = title,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = iosMenuColors().label
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                        text = errorMessage ?: subtitle,
                                        fontSize = 13.sp,
                                        color =
                                                if (errorMessage != null) ErrorRed
                                                else colors.onSurfaceVariant
                                )

                                if (totalSteps > 1) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                repeat(totalSteps) { i ->
                                                        Box(
                                                                modifier =
                                                                        Modifier.width(
                                                                                        if (i + 1 ==
                                                                                                        stepIndex
                                                                                        )
                                                                                                18.dp
                                                                                        else 6.dp
                                                                                )
                                                                                .height(4.dp)
                                                                                .clip(CircleShape)
                                                                                .background(
                                                                                        if (i + 1 <=
                                                                                                        stepIndex
                                                                                        )
                                                                                                colors.primary
                                                                                        else
                                                                                                colors.onSurfaceVariant
                                                                                                        .copy(
                                                                                                                alpha =
                                                                                                                        0.25f
                                                                                                        )
                                                                                )
                                                        )
                                                }
                                        }
                                }

                                Spacer(modifier = Modifier.height(22.dp))

                                Row(
                                        modifier = Modifier.offset(x = shakeOffset.value.dp),
                                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                                ) {
                                        repeat(4) { index ->
                                                val filled = pin.length > index
                                                val dotColor =
                                                        when {
                                                                errorMessage != null -> ErrorRed
                                                                filled -> colors.primary
                                                                else -> Color.Transparent
                                                        }
                                                val borderColor =
                                                        when {
                                                                errorMessage != null -> ErrorRed
                                                                filled -> colors.primary
                                                                else ->
                                                                        colors.onSurfaceVariant
                                                                                .copy(alpha = 0.4f)
                                                        }
                                                Box(
                                                        modifier =
                                                                Modifier.size(14.dp)
                                                                        .clip(CircleShape)
                                                                        .background(dotColor)
                                                                        .border(
                                                                                width = 1.5.dp,
                                                                                color = borderColor,
                                                                                shape = CircleShape
                                                                        )
                                                )
                                        }
                                }

                                Spacer(modifier = Modifier.height(26.dp))

                                val keys =
                                        listOf(
                                                "1",
                                                "2",
                                                "3",
                                                "4",
                                                "5",
                                                "6",
                                                "7",
                                                "8",
                                                "9",
                                                "",
                                                "0",
                                                "DEL"
                                        )
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        keys.chunked(3).forEach { rowKeys ->
                                                Row(
                                                        horizontalArrangement =
                                                                Arrangement.spacedBy(14.dp)
                                                ) {
                                                        rowKeys.forEach { key ->
                                                                if (key.isEmpty()) {
                                                                        Spacer(
                                                                                modifier =
                                                                                        Modifier.size(
                                                                                                64.dp
                                                                                        )
                                                                        )
                                                                } else {
                                                                        Surface(
                                                                                onClick = {
                                                                                        if (key ==
                                                                                                        "DEL"
                                                                                        ) {
                                                                                                if (pin.isNotEmpty()
                                                                                                ) {
                                                                                                        pin =
                                                                                                                pin.dropLast(
                                                                                                                        1
                                                                                                                )
                                                                                                        haptic.performHapticFeedback(
                                                                                                                HapticFeedbackType
                                                                                                                        .TextHandleMove
                                                                                                        )
                                                                                                }
                                                                                        } else if (pin.length <
                                                                                                        4
                                                                                        ) {
                                                                                                if (errorMessage !=
                                                                                                                null
                                                                                                ) {
                                                                                                        errorMessage =
                                                                                                                null
                                                                                                }
                                                                                                pin +=
                                                                                                        key
                                                                                                haptic.performHapticFeedback(
                                                                                                        HapticFeedbackType
                                                                                                                .TextHandleMove
                                                                                                )
                                                                                                if (pin.length ==
                                                                                                                4
                                                                                                ) {
                                                                                                        when (step) {
                                                                                                                PinModalStep.VERIFY_CURRENT -> {
                                                                                                                        if (onVerifyCurrentPin(
                                                                                                                                        pin
                                                                                                                                )
                                                                                                                        ) {
                                                                                                                                if (mode ==
                                                                                                                                                PinModalMode
                                                                                                                                                        .VERIFY_DISABLE
                                                                                                                                ) {
                                                                                                                                        onComplete(
                                                                                                                                                pin
                                                                                                                                        )
                                                                                                                                } else {
                                                                                                                                        pin =
                                                                                                                                                ""
                                                                                                                                        step =
                                                                                                                                                PinModalStep
                                                                                                                                                        .ENTER_NEW
                                                                                                                                }
                                                                                                                        } else {
                                                                                                                                errorMessage =
                                                                                                                                        "Incorrect passcode"
                                                                                                                                errorTrigger++
                                                                                                                        }
                                                                                                                }
                                                                                                                PinModalStep.ENTER_NEW -> {
                                                                                                                        firstPin =
                                                                                                                                pin
                                                                                                                        pin =
                                                                                                                                ""
                                                                                                                        step =
                                                                                                                                PinModalStep
                                                                                                                                        .CONFIRM_NEW
                                                                                                                }
                                                                                                                PinModalStep.CONFIRM_NEW -> {
                                                                                                                        if (pin ==
                                                                                                                                        firstPin
                                                                                                                        ) {
                                                                                                                                onComplete(
                                                                                                                                        pin
                                                                                                                                )
                                                                                                                        } else {
                                                                                                                                errorMessage =
                                                                                                                                        "Passcodes don't match"
                                                                                                                                errorTrigger++
                                                                                                                        }
                                                                                                                }
                                                                                                        }
                                                                                                }
                                                                                        }
                                                                                },
                                                                                modifier =
                                                                                        Modifier.size(
                                                                                                        64.dp
                                                                                                )
                                                                                                .glassJelly(),
                                                                                shape = CircleShape,
                                                                                color =
                                                                                        if (key ==
                                                                                                        "DEL"
                                                                                        )
                                                                                                Color.Transparent
                                                                                        else
                                                                                                colors.surfaceVariant
                                                                                                        .copy(
                                                                                                                alpha =
                                                                                                                        0.72f
                                                                                                        )
                                                                        ) {
                                                                                Box(
                                                                                        contentAlignment =
                                                                                                Alignment
                                                                                                        .Center
                                                                                ) {
                                                                                        if (key ==
                                                                                                        "DEL"
                                                                                        ) {
                                                                                                Icon(
                                                                                                        Icons.Outlined
                                                                                                                .Backspace,
                                                                                                        contentDescription =
                                                                                                                "Delete",
                                                                                                        tint =
                                                                                                                if (pin.isNotEmpty())
                                                                                                                        colors.onSurface
                                                                                                                else
                                                                                                                        colors.onSurfaceVariant
                                                                                                                                .copy(
                                                                                                                                        alpha =
                                                                                                                                                0.35f
                                                                                                                                ),
                                                                                                        modifier =
                                                                                                                Modifier.size(
                                                                                                                        22.dp
                                                                                                                )
                                                                                                )
                                                                                        } else {
                                                                                                Text(
                                                                                                        key,
                                                                                                        fontSize =
                                                                                                                24.sp,
                                                                                                        fontWeight =
                                                                                                                FontWeight
                                                                                                                        .Normal,
                                                                                                        color =
                                                                                                                colors.onSurface
                                                                                                )
                                                                                        }
                                                                                }
                                                                        }
                                                                }
                                                        }
                                                }
                                        }
                                }

                                TextButton(
                                        onClick = motion::requestClose,
                                        modifier = Modifier.padding(top = 12.dp)
                                ) { Text("Cancel", color = colors.primary) }
                        }
                }
                }
        }
}
