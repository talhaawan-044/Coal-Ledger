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

@Composable
fun ProfileHeader(
        owner: String,
        biz: String,
        accountLabel: String = "",
        isSignedIn: Boolean = false,
        logoUri: android.net.Uri? = null,
        isUploading: Boolean = false,
        onLogoClick: () -> Unit = {},
        onCardClick: () -> Unit = {}
) {
        val colors = MaterialTheme.colorScheme
        val displayName = owner.trim().ifBlank { biz.trim().ifBlank { "Your Business" } }
        val subtitleText =
                when {
                        owner.isNotBlank() && biz.isNotBlank() -> biz.trim()
                        owner.isBlank() && biz.isBlank() -> "Tap to add business profile"
                        else -> "Tap to complete business profile"
                }
        val initial = displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "C"

        Surface(
                onClick = onCardClick,
                modifier = Modifier.fillMaxWidth(),
                color = colors.surface,
                shape = RoundedCornerShape(22.dp),
                border =
                        BorderStroke(
                                0.5.dp,
                                colors.outlineVariant.copy(alpha = 0.2f)
                        )
        ) {
                Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        Box(
                                modifier = Modifier.size(62.dp).clickable { onLogoClick() },
                                contentAlignment = Alignment.Center
                        ) {
                                Box(
                                        modifier =
                                                Modifier.fillMaxSize()
                                                        .clip(CircleShape)
                                                        .background(
                                                                colors.primary.copy(alpha = 0.14f)
                                                        ),
                                        contentAlignment = Alignment.Center
                                ) {
                                        if (isUploading) {
                                                CircularProgressIndicator(
                                                        modifier = Modifier.size(22.dp),
                                                        color = colors.primary,
                                                        strokeWidth = 2.dp
                                                )
                                        } else if (logoUri != null) {
                                                coil.compose.AsyncImage(
                                                        model = logoUri,
                                                        contentDescription = "Company Logo",
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                )
                                        } else {
                                                Text(
                                                        text = initial,
                                                        color = colors.primary,
                                                        fontSize = 26.sp,
                                                        fontWeight = FontWeight.Bold
                                                )
                                        }
                                }
                                if (!isUploading) {
                                        Box(
                                                modifier =
                                                        Modifier.align(Alignment.BottomEnd)
                                                                .size(22.dp)
                                                                .clip(CircleShape)
                                                                .background(colors.surface)
                                                                .border(
                                                                        0.75.dp,
                                                                        colors.outlineVariant.copy(
                                                                                alpha = 0.35f
                                                                        ),
                                                                        CircleShape
                                                                ),
                                                contentAlignment = Alignment.Center
                                        ) {
                                                Icon(
                                                        imageVector = Icons.Outlined.PhotoCamera,
                                                        contentDescription = "Change Logo",
                                                        tint = colors.onSurfaceVariant,
                                                        modifier = Modifier.size(12.dp)
                                                )
                                        }
                                }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                                Text(
                                        text = displayName,
                                        color = colors.onSurface,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                        text = subtitleText,
                                        color = colors.onSurfaceVariant,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                )
                                if (accountLabel.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        val pillTint =
                                                if (isSignedIn) SuccessGreen
                                                else colors.onSurfaceVariant
                                        Row(
                                                modifier =
                                                        Modifier.clip(CircleShape)
                                                                .background(
                                                                        pillTint.copy(
                                                                                alpha =
                                                                                        if (isSignedIn)
                                                                                                0.14f
                                                                                        else 0.10f
                                                                        )
                                                                )
                                                                .padding(
                                                                        horizontal = 8.dp,
                                                                        vertical = 3.dp
                                                                ),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                                Icon(
                                                        imageVector =
                                                                if (isSignedIn)
                                                                        Icons.Outlined.CloudDone
                                                                else Icons.Outlined.CloudOff,
                                                        contentDescription = null,
                                                        tint = pillTint,
                                                        modifier = Modifier.size(12.dp)
                                                )
                                                Text(
                                                        text = accountLabel,
                                                        color = pillTint,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                )
                                        }
                                }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.size(19.dp)
                        )
                }
        }
}

@Composable
internal fun SettingsShortcutsGrid(
        modules: List<com.example.awancoalledger.NavTab>,
        onSelect: (String) -> Unit
) {
        val colors = MaterialTheme.colorScheme
        Column {
                Text(
                        text = "MORE APPS",
                        color = colors.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
                        letterSpacing = 0.5.sp
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        modules.chunked(2).forEach { pair ->
                                Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                        pair.forEach { tab ->
                                                Surface(
                                                        onClick = { onSelect(tab.route) },
                                                        modifier = Modifier.weight(1f),
                                                        color = colors.surface,
                                                        shape = RoundedCornerShape(18.dp),
                                                        border =
                                                                BorderStroke(
                                                                        0.5.dp,
                                                                        colors.outlineVariant.copy(
                                                                                alpha = 0.2f
                                                                        )
                                                                )
                                                ) {
                                                        Row(
                                                                modifier =
                                                                        Modifier.fillMaxWidth()
                                                                                .padding(
                                                                                        horizontal =
                                                                                                14.dp,
                                                                                        vertical =
                                                                                                13.dp
                                                                                ),
                                                                verticalAlignment =
                                                                        Alignment.CenterVertically
                                                        ) {
                                                                Box(
                                                                        modifier =
                                                                                Modifier.size(34.dp)
                                                                                        .clip(
                                                                                                RoundedCornerShape(
                                                                                                        10.dp
                                                                                                )
                                                                                        )
                                                                                        .background(
                                                                                                colors.primary
                                                                                                        .copy(
                                                                                                                alpha =
                                                                                                                        0.14f
                                                                                                        )
                                                                                        ),
                                                                        contentAlignment =
                                                                                Alignment.Center
                                                                ) {
                                                                        Icon(
                                                                                imageVector =
                                                                                        tab.icon,
                                                                                contentDescription =
                                                                                        null,
                                                                                tint =
                                                                                        colors.primary,
                                                                                modifier =
                                                                                        Modifier.size(
                                                                                                18.dp
                                                                                        )
                                                                        )
                                                                }
                                                                Spacer(
                                                                        modifier =
                                                                                Modifier.width(
                                                                                        10.dp
                                                                                )
                                                                )
                                                                Text(
                                                                        text = tab.title,
                                                                        color = colors.onSurface,
                                                                        fontSize = 15.sp,
                                                                        fontWeight =
                                                                                FontWeight.Medium,
                                                                        maxLines = 1,
                                                                        overflow =
                                                                                TextOverflow
                                                                                        .Ellipsis,
                                                                        modifier =
                                                                                Modifier.weight(1f)
                                                                )
                                                                Icon(
                                                                        imageVector =
                                                                                Icons.AutoMirrored
                                                                                        .Outlined
                                                                                        .KeyboardArrowRight,
                                                                        contentDescription = null,
                                                                        tint =
                                                                                colors.onSurfaceVariant
                                                                                        .copy(
                                                                                                alpha =
                                                                                                        0.4f
                                                                                        ),
                                                                        modifier =
                                                                                Modifier.size(16.dp)
                                                                )
                                                        }
                                                }
                                        }
                                        if (pair.size == 1) {
                                                Spacer(modifier = Modifier.weight(1f))
                                        }
                                }
                        }
                }
        }
}

@Composable
internal fun SettingsHubRow(
        icon: ImageVector,
        iconTint: Color,
        title: String,
        subtitle: String,
        trailingLabel: String? = null,
        badgeColor: Color? = null,
        isLast: Boolean = false,
        onClick: () -> Unit
) {
        val colors = MaterialTheme.colorScheme
        val haptic = LocalHapticFeedback.current
        Column {
                Row(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .clickable {
                                                haptic.performHapticFeedback(
                                                        HapticFeedbackType.TextHandleMove
                                                )
                                                onClick()
                                        }
                                        .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        Box(
                                modifier =
                                        Modifier.size(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(iconTint.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = iconTint,
                                        modifier = Modifier.size(19.dp)
                                )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                        text = title,
                                        color = colors.onSurface,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(1.dp))
                                Text(
                                        text = subtitle,
                                        color = colors.onSurfaceVariant,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                )
                        }
                        if (!trailingLabel.isNullOrBlank()) {
                                if (badgeColor != null) {
                                        Box(
                                                modifier =
                                                        Modifier.padding(end = 6.dp)
                                                                .clip(CircleShape)
                                                                .background(
                                                                        badgeColor.copy(
                                                                                alpha = 0.12f
                                                                        )
                                                                )
                                                                .padding(
                                                                        horizontal = 8.dp,
                                                                        vertical = 3.dp
                                                                )
                                        ) {
                                                Text(
                                                        text = trailingLabel,
                                                        color = badgeColor,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1
                                                )
                                        }
                                } else {
                                        Text(
                                                text = trailingLabel,
                                                color = colors.onSurfaceVariant,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier =
                                                        Modifier.widthIn(max = 104.dp)
                                                                .padding(end = 6.dp)
                                        )
                                }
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
                                modifier = Modifier.padding(start = 64.dp),
                                color = colors.outline.copy(alpha = 0.1f)
                        )
                }
        }
}

@Composable
fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
                if (title.isNotEmpty()) {
                        Text(
                                title,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
                                letterSpacing = 0.5.sp
                        )
                }
                Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(20.dp),
                        border =
                                BorderStroke(
                                        0.5.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)
                                )
                ) { Column { content() } }
        }
}

@Composable
fun SettingsRow(
        icon: ImageVector,
        title: String,
        value: String? = null,
        color: Color,
        isLast: Boolean = false,
        textColor: Color = MaterialTheme.colorScheme.onSurface,
        control: @Composable (() -> Unit)? = null,
        onClick: () -> Unit
) {
        val haptic = LocalHapticFeedback.current
        Column {
                Row(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .clickable {
                                                haptic.performHapticFeedback(
                                                        HapticFeedbackType.LongPress
                                                )
                                                onClick()
                                        }
                                        .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        Box(
                                modifier =
                                        Modifier.size(32.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(color),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(
                                        icon,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                                title,
                                color = textColor,
                                fontSize = 17.sp,
                                modifier = Modifier.weight(1f)
                        )

                        if (control != null) {
                                control()
                        } else {
                                if (value != null) {
                                        Text(
                                                value,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 17.sp,
                                                modifier = Modifier.padding(end = 8.dp)
                                        )
                                }
                                Icon(
                                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = Color.LightGray,
                                        modifier = Modifier.size(20.dp)
                                )
                        }
                }
                if (!isLast) {
                        HorizontalDivider(
                                modifier = Modifier.padding(start = 64.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)
                        )
                }
        }
}

@Composable
fun SettingsToggleRow(
        icon: ImageVector,
        title: String,
        checked: Boolean,
        color: Color,
        isLast: Boolean = false,
        onCheckedChange: (Boolean) -> Unit
) {
        Column {
                Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        Box(
                                modifier =
                                        Modifier.size(32.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(color),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(
                                        icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp)
                                )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                                title,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 17.sp,
                                modifier = Modifier.weight(1f)
                        )
                        IosSwitch(
                                checked = checked,
                                onCheckedChange = onCheckedChange,
                        )
                }
                if (!isLast) {
                        HorizontalDivider(
                                modifier = Modifier.padding(start = 64.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)
                        )
                }
        }
}
