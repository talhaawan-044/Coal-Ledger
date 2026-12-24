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

internal fun formatRelativeBackupTime(timestamp: Long, emptyLabel: String): String {
        if (timestamp <= 0L) return emptyLabel
        val now = System.currentTimeMillis()
        val diff = (now - timestamp).coerceAtLeast(0L)
        val mins = diff / 60_000L
        val hours = diff / 3_600_000L
        val days = diff / 86_400_000L
        return when {
                mins < 1 -> "just now"
                mins < 60 -> "${mins}m ago"
                hours < 24 -> "${hours}h ago"
                days == 1L -> "yesterday"
                days < 7 -> "${days}d ago"
                else -> SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timestamp))
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RestorePreviewSheet(
        parsed: ParsedBackup,
        sourceLabel: String,
        canPushToCloud: Boolean,
        currentAccountUid: String? = null,
        isRestoring: Boolean,
        onConfirmRestore: (Boolean) -> Unit,
        onDismiss: () -> Unit
) {
        val preview = parsed.preview
        var pushToCloud by remember(parsed) { mutableStateOf(false) }
        val isDifferentAccount = !currentAccountUid.isNullOrBlank() &&
                !preview.accountUid.isNullOrBlank() &&
                preview.accountUid != currentAccountUid
        val backupOwnerLabel = preview.accountEmail?.takeIf { it.isNotBlank() }
                ?: preview.ownerName?.takeIf { it.isNotBlank() }
                ?: "Local backup"

        val dateLabel =
                remember(preview.exportedAt) {
                        preview.exportedAt?.let {
                                SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
                                        .format(Date(it))
                        }
                                ?: "Date unknown"
                }

        val (statusIcon, statusTint, statusTitle, statusSubtitle) =
                when (preview.checksumStatus) {
                        BackupChecksumStatus.VERIFIED ->
                                listOf(
                                        Icons.Outlined.VerifiedUser,
                                        SuccessGreen,
                                        "Integrity Verified",
                                        "Checksum matches exported backup data"
                                )
                        BackupChecksumStatus.LEGACY_NONE ->
                                listOf(
                                        Icons.Outlined.History,
                                        MaterialTheme.colorScheme.primary,
                                        "Legacy Backup Format",
                                        "Older backup detected — safe defaults will be applied"
                                )
                        BackupChecksumStatus.MISMATCH ->
                                listOf(
                                        Icons.Outlined.WarningAmber,
                                        ErrorRed,
                                        "Checksum Mismatch",
                                        "This file may be modified or truncated. Verify before restoring."
                                )
                }

        ModalBottomSheet(
                onDismissRequest = onDismiss,
                containerColor = MaterialTheme.colorScheme.surface,
                dragHandle = {
                        BottomSheetDefaults.DragHandle(
                                color =
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                alpha = 0.3f
                                        )
                        )
                }
        ) {
                Column(
                        modifier =
                                Modifier.fillMaxWidth()
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = 20.dp)
                                        .padding(bottom = 32.dp)
                ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                        modifier =
                                                Modifier.size(46.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(
                                                                MaterialTheme.colorScheme.primary
                                                                        .copy(alpha = 0.14f)
                                                        ),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Icon(
                                                imageVector = Icons.Outlined.RestorePage,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(24.dp)
                                        )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                                "Review Backup",
                                                fontSize = 21.sp,
                                                fontWeight = FontWeight.Bold
                                        )
                                        val metaText = buildString {
                                                append(sourceLabel)
                                                preview.appVersion?.let { append(" • v$it") }
                                        }
                                        Text(
                                                text = metaText,
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                        )
                                }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                                text = dateLabel,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Integrity status banner
                        Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = (statusTint as Color).copy(alpha = 0.10f),
                                modifier = Modifier.fillMaxWidth()
                        ) {
                                Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                        Icon(
                                                imageVector = statusIcon as ImageVector,
                                                contentDescription = null,
                                                tint = statusTint,
                                                modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                                Text(
                                                        text = statusTitle as String,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = statusTint
                                                )
                                                Text(
                                                        text = statusSubtitle as String,
                                                        fontSize = 12.sp,
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .onSurfaceVariant
                                                )
                                        }
                                }
                        }

                        if (isDifferentAccount) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = iOSOrange.copy(alpha = 0.12f),
                                        modifier = Modifier.fillMaxWidth()
                                ) {
                                        Row(
                                                modifier = Modifier.padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                        ) {
                                                Icon(
                                                        imageVector = Icons.Outlined.WarningAmber,
                                                        contentDescription = null,
                                                        tint = iOSOrange,
                                                        modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Column {
                                                        Text(
                                                                text = "Different Account Backup",
                                                                fontSize = 13.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = iOSOrange
                                                        )
                                                        Text(
                                                                text = "This backup belongs to $backupOwnerLabel. Restoring replaces data on this phone.",
                                                                fontSize = 12.sp,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                }
                                        }
                                }
                        } else {
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                ) {
                                        Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                                Icon(
                                                        imageVector = Icons.Outlined.Person,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                        text = backupOwnerLabel,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                        }
                                }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                                text = "RECORDS INCLUDED (${preview.totalRecords})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 0.6.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        val stats =
                                listOf(
                                        "Parties" to preview.parties,
                                        "Entries" to preview.entries,
                                        "Payments" to preview.payments,
                                        "Expenses" to preview.expenses,
                                        "Stocks" to preview.stocks,
                                        "Notes" to preview.notes,
                                        "Reminders" to preview.reminders,
                                        "Vehicles" to preview.vehicles,
                                        "Fuel Logs" to preview.fuelEntries,
                                        "Service" to preview.maintenanceEntries
                                )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                stats.chunked(2).forEach { pair ->
                                        Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                                pair.forEach { (label, count) ->
                                                        Surface(
                                                                shape = RoundedCornerShape(12.dp),
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .surfaceVariant
                                                                                .copy(
                                                                                        alpha =
                                                                                                0.45f
                                                                                ),
                                                                modifier = Modifier.weight(1f)
                                                        ) {
                                                                Row(
                                                                        modifier =
                                                                                Modifier.padding(
                                                                                        horizontal =
                                                                                                12.dp,
                                                                                        vertical =
                                                                                                10.dp
                                                                                ),
                                                                        horizontalArrangement =
                                                                                Arrangement
                                                                                        .SpaceBetween,
                                                                        verticalAlignment =
                                                                                Alignment
                                                                                        .CenterVertically
                                                                ) {
                                                                        Text(
                                                                                text = label,
                                                                                fontSize = 13.sp,
                                                                                color =
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .onSurfaceVariant
                                                                        )
                                                                        Text(
                                                                                text =
                                                                                        count.toString(),
                                                                                fontSize = 14.sp,
                                                                                fontWeight =
                                                                                        FontWeight
                                                                                                .Bold,
                                                                                color =
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .onSurface
                                                                        )
                                                                }
                                                        }
                                                }
                                        }
                                }
                        }

                        if (preview.hasSettings || preview.hasImages) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (preview.hasSettings) {
                                                Surface(
                                                        shape = RoundedCornerShape(50),
                                                        color =
                                                                MaterialTheme.colorScheme.primary
                                                                        .copy(alpha = 0.10f)
                                                ) {
                                                        Text(
                                                                "Business Settings",
                                                                fontSize = 12.sp,
                                                                fontWeight = FontWeight.Medium,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .primary,
                                                                modifier =
                                                                        Modifier.padding(
                                                                                horizontal = 10.dp,
                                                                                vertical = 5.dp
                                                                        )
                                                        )
                                                }
                                        }
                                        if (preview.hasImages) {
                                                Surface(
                                                        shape = RoundedCornerShape(50),
                                                        color =
                                                                MaterialTheme.colorScheme.primary
                                                                        .copy(alpha = 0.10f)
                                                ) {
                                                        Text(
                                                                "Logo & Signature",
                                                                fontSize = 12.sp,
                                                                fontWeight = FontWeight.Medium,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .primary,
                                                                modifier =
                                                                        Modifier.padding(
                                                                                horizontal = 10.dp,
                                                                                vertical = 5.dp
                                                                        )
                                                        )
                                                }
                                        }
                                }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Safety snapshot reassurance
                        Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = SuccessGreen.copy(alpha = 0.09f),
                                modifier = Modifier.fillMaxWidth()
                        ) {
                                Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                        Icon(
                                                imageVector = Icons.Outlined.Shield,
                                                contentDescription = null,
                                                tint = SuccessGreen,
                                                modifier = Modifier.size(19.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                                text =
                                                        "A safety snapshot of your current data will be saved automatically before restoring.",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                        )
                                }
                        }

                        if (canPushToCloud) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color =
                                                MaterialTheme.colorScheme.surfaceVariant.copy(
                                                        alpha = 0.35f
                                                ),
                                        modifier = Modifier.fillMaxWidth()
                                ) {
                                        Row(
                                                modifier =
                                                        Modifier.padding(
                                                                horizontal = 14.dp,
                                                                vertical = 10.dp
                                                        ),
                                                verticalAlignment = Alignment.CenterVertically
                                        ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                                text = "Also push to Cloud",
                                                                fontSize = 14.sp,
                                                                fontWeight = FontWeight.SemiBold
                                                        )
                                                        Text(
                                                                text =
                                                                        if (isDifferentAccount) "Careful: this backup is from another account"
                                                                        else "Off keeps this restore on this phone only",
                                                                fontSize = 12.sp,
                                                                color =
                                                                        if (isDifferentAccount) iOSOrange
                                                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                IosSwitch(
                                                        checked = pushToCloud,
                                                        onCheckedChange = {
                                                                if (!isRestoring) pushToCloud = it
                                                        }
                                                )
                                        }
                                }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                                FilledTonalButton(
                                        onClick = onDismiss,
                                        enabled = !isRestoring,
                                        shape = RoundedCornerShape(14.dp),
                                        elevation =
                                                ButtonDefaults.buttonElevation(
                                                        0.dp,
                                                        0.dp,
                                                        0.dp,
                                                        0.dp,
                                                        0.dp
                                                ),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                ) { Text("Cancel", fontWeight = FontWeight.SemiBold) }

                                Button(
                                        onClick = { onConfirmRestore(pushToCloud) },
                                        enabled = !isRestoring,
                                        shape = RoundedCornerShape(14.dp),
                                        colors =
                                                ButtonDefaults.buttonColors(
                                                        containerColor =
                                                                if (preview.checksumStatus ==
                                                                                BackupChecksumStatus
                                                                                        .MISMATCH
                                                                )
                                                                        ErrorRed
                                                                else
                                                                        MaterialTheme.colorScheme
                                                                                .primary,
                                                        contentColor = Color.White
                                                ),
                                        elevation =
                                                ButtonDefaults.buttonElevation(
                                                        0.dp,
                                                        0.dp,
                                                        0.dp,
                                                        0.dp,
                                                        0.dp
                                                ),
                                        modifier = Modifier.weight(1.3f).height(48.dp)
                                ) {
                                        if (isRestoring) {
                                                CircularProgressIndicator(
                                                        modifier = Modifier.size(18.dp),
                                                        strokeWidth = 2.dp,
                                                        color = Color.White
                                                )
                                        } else {
                                                Text(
                                                        "Restore Data",
                                                        fontWeight = FontWeight.SemiBold
                                                )
                                        }
                                }
                        }
                }
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoBackupsModal(
        viewModel: SettingsViewModel,
        authViewModel: com.example.awancoalledger.viewmodel.features.AuthViewModel,
        onSelectSnapshotForPreview: (ParsedBackup, String) -> Unit,
        onDismiss: () -> Unit
) {
        val context = LocalContext.current
        val snapshots by viewModel.autoSnapshots.collectAsState()
        var isCreating by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) { viewModel.refreshSnapshots(context) }

        ModalBottomSheet(
                onDismissRequest = onDismiss,
                containerColor = MaterialTheme.colorScheme.surface,
                dragHandle = {
                        BottomSheetDefaults.DragHandle(
                                color =
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                alpha = 0.3f
                                        )
                        )
                }
        ) {
                Column(
                        modifier =
                                Modifier.padding(horizontal = 20.dp)
                                        .fillMaxWidth()
                                        .padding(bottom = 32.dp)
                ) {
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                                "Local Snapshots",
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                                "Max 5 per type (scheduled, manual, safety)",
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                FilledTonalButton(
                                        onClick = {
                                                isCreating = true
                                                viewModel.createManualSnapshot(context) { success ->
                                                        isCreating = false
                                                        if (success) {
                                                                Toast.makeText(
                                                                                context,
                                                                                "Snapshot Created",
                                                                                Toast.LENGTH_SHORT
                                                                        )
                                                                        .show()
                                                        } else {
                                                                Toast.makeText(
                                                                                context,
                                                                                "Please wait a moment before creating another snapshot",
                                                                                Toast.LENGTH_SHORT
                                                                        )
                                                                        .show()
                                                        }
                                                }
                                        },
                                        enabled = !isCreating,
                                        shape = RoundedCornerShape(50),
                                        elevation =
                                                ButtonDefaults.buttonElevation(
                                                        0.dp,
                                                        0.dp,
                                                        0.dp,
                                                        0.dp,
                                                        0.dp
                                                ),
                                        contentPadding =
                                                PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        colors =
                                                ButtonDefaults.filledTonalButtonColors(
                                                        containerColor =
                                                                MaterialTheme.colorScheme.primary
                                                                        .copy(alpha = 0.14f),
                                                        contentColor =
                                                                MaterialTheme.colorScheme.primary
                                                )
                                ) {
                                        if (isCreating) {
                                                CircularProgressIndicator(
                                                        modifier = Modifier.size(16.dp),
                                                        strokeWidth = 2.dp
                                                )
                                        } else {
                                                Icon(
                                                        Icons.Outlined.AddCircleOutline,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(17.dp)
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                        "Back up now",
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                )
                                        }
                                }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        if (snapshots.isEmpty()) {
                                Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color =
                                                MaterialTheme.colorScheme.surfaceVariant.copy(
                                                        alpha = 0.3f
                                                ),
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                                ) {
                                        Column(
                                                modifier =
                                                        Modifier.padding(
                                                                vertical = 32.dp,
                                                                horizontal = 20.dp
                                                        ),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                                Icon(
                                                        imageVector = Icons.Outlined.History,
                                                        contentDescription = null,
                                                        tint =
                                                                MaterialTheme.colorScheme
                                                                        .onSurfaceVariant,
                                                        modifier = Modifier.size(28.dp)
                                                )
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Text(
                                                        "No snapshots yet",
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 15.sp
                                                )
                                                Text(
                                                        "Tap \"Back up now\" to save your first snapshot.",
                                                        fontSize = 12.sp,
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .onSurfaceVariant
                                                )
                                        }
                                }
                        } else {
                                LazyColumn(
                                        modifier = Modifier.heightIn(max = 380.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                        items(snapshots, key = { it.id }) { item ->
                                                val dateStr =
                                                        SimpleDateFormat(
                                                                        "MMM dd, yyyy • hh:mm a",
                                                                        Locale.getDefault()
                                                                )
                                                                .format(Date(item.lastModified))
                                                val sizeKb = (item.sizeBytes / 1024).coerceAtLeast(1)
                                                val sizeStr = "$sizeKb KB"
                                                val isSafety = item.category == com.example.awancoalledger.utils.BackupCategory.PRE_RESTORE
                                                val isManual = item.category == com.example.awancoalledger.utils.BackupCategory.MANUAL

                                                val typeLabel = item.category.label
                                                val tint =
                                                        when {
                                                                isSafety -> SuccessGreen
                                                                isManual -> iOSOrange
                                                                else ->
                                                                        MaterialTheme.colorScheme
                                                                                .primary
                                                        }
                                                val icon =
                                                        when {
                                                                isSafety -> Icons.Outlined.Shield
                                                                isManual ->
                                                                        Icons.Outlined
                                                                                .BookmarkBorder
                                                                else -> Icons.Outlined.Schedule
                                                        }

                                                Surface(
                                                        onClick = {
                                                                authViewModel
                                                                        .prepareRestoreFromSnapshot(
                                                                                context = context,
                                                                                item = item,
                                                                                onReady = {
                                                                                        parsed,
                                                                                        label ->
                                                                                        onSelectSnapshotForPreview(
                                                                                                parsed,
                                                                                                label
                                                                                        )
                                                                                },
                                                                                onError = { error ->
                                                                                        Toast.makeText(
                                                                                                        context,
                                                                                                        "Cannot Open Snapshot: $error",
                                                                                                        Toast.LENGTH_LONG
                                                                                                )
                                                                                                .show()
                                                                                }
                                                                        )
                                                        },
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .surfaceVariant.copy(
                                                                        alpha = 0.35f
                                                                ),
                                                        shape = RoundedCornerShape(16.dp),
                                                        modifier = Modifier.fillMaxWidth()
                                                ) {
                                                        Row(
                                                                modifier = Modifier.padding(12.dp),
                                                                verticalAlignment =
                                                                        Alignment.CenterVertically
                                                        ) {
                                                                Box(
                                                                        modifier =
                                                                                Modifier.size(40.dp)
                                                                                        .clip(
                                                                                                RoundedCornerShape(
                                                                                                        12.dp
                                                                                                )
                                                                                        )
                                                                                        .background(
                                                                                                tint.copy(
                                                                                                        alpha =
                                                                                                                0.14f
                                                                                                )
                                                                                        ),
                                                                        contentAlignment =
                                                                                Alignment.Center
                                                                ) {
                                                                        Icon(
                                                                                icon,
                                                                                null,
                                                                                tint = tint,
                                                                                modifier =
                                                                                        Modifier.size(
                                                                                                20.dp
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
                                                                                Modifier.weight(1f)
                                                                ) {
                                                                        Text(
                                                                                dateStr,
                                                                                fontWeight =
                                                                                        FontWeight
                                                                                                .SemiBold,
                                                                                fontSize = 14.sp
                                                                        )
                                                                        val locationTag = if (item.isExternal) "Folder" else "In app"
                                                                        val ownerTag = item.accountEmail?.substringBefore("@")
                                                                                ?: item.ownerName?.takeIf { it.isNotBlank() }
                                                                                ?: if (item.accountFolder != com.example.awancoalledger.utils.BackupFolderManager.LOCAL_ACCOUNT_FOLDER) item.accountFolder.substringBefore("_") else "Local"
                                                                        Text(
                                                                                "$typeLabel • $sizeStr",
                                                                                fontSize = 12.sp,
                                                                                maxLines = 1,
                                                                                overflow = TextOverflow.Ellipsis,
                                                                                color =
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .onSurfaceVariant
                                                                        )
                                                                        Spacer(modifier = Modifier.height(5.dp))
                                                                        Row(
                                                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                                                verticalAlignment = Alignment.CenterVertically
                                                                        ) {
                                                                                Surface(
                                                                                        shape = RoundedCornerShape(50),
                                                                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                                                                ) {
                                                                                        Text(
                                                                                                text = ownerTag,
                                                                                                fontSize = 10.sp,
                                                                                                fontWeight = FontWeight.Medium,
                                                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                                                maxLines = 1,
                                                                                                overflow = TextOverflow.Ellipsis,
                                                                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                                                        )
                                                                                }
                                                                                Surface(
                                                                                        shape = RoundedCornerShape(50),
                                                                                        color = (if (item.isExternal) SuccessGreen else iOSOrange).copy(alpha = 0.14f)
                                                                                ) {
                                                                                        Text(
                                                                                                text = locationTag,
                                                                                                fontSize = 10.sp,
                                                                                                fontWeight = FontWeight.SemiBold,
                                                                                                color = if (item.isExternal) SuccessGreen else iOSOrange,
                                                                                                maxLines = 1,
                                                                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                                                        )
                                                                                }
                                                                        }
                                                                }
                                                                IconButton(
                                                                        onClick = {
                                                                                authViewModel
                                                                                        .shareSnapshot(
                                                                                                context,
                                                                                                item
                                                                                        ) { error ->
                                                                                                Toast.makeText(
                                                                                                                context,
                                                                                                                "Share Failed: $error",
                                                                                                                Toast.LENGTH_LONG
                                                                                                        )
                                                                                                        .show()
                                                                                        }
                                                                        },
                                                                        modifier =
                                                                                Modifier.size(36.dp)
                                                                ) {
                                                                        Icon(
                                                                                Icons.Outlined
                                                                                        .Share,
                                                                                contentDescription =
                                                                                        "Share Snapshot",
                                                                                tint =
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .onSurfaceVariant,
                                                                                modifier =
                                                                                        Modifier.size(
                                                                                                18.dp
                                                                                        )
                                                                        )
                                                                }
                                                                Icon(
                                                                        Icons.AutoMirrored.Outlined
                                                                                .KeyboardArrowRight,
                                                                        contentDescription = null,
                                                                        tint =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .onSurfaceVariant
                                                                                        .copy(
                                                                                                alpha =
                                                                                                        0.6f
                                                                                        ),
                                                                        modifier =
                                                                                Modifier.size(20.dp)
                                                                )
                                                        }
                                                }
                                        }
                                }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                                "Backups saved in your Backup Folder (Coal-Ledger-Backup) stay safe even if you uninstall the app.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(14.dp),
                                elevation =
                                        ButtonDefaults.buttonElevation(
                                                0.dp,
                                                0.dp,
                                                0.dp,
                                                0.dp,
                                                0.dp
                                        ),
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                colors =
                                        ButtonDefaults.buttonColors(
                                                containerColor =
                                                        MaterialTheme.colorScheme.onSurface,
                                                contentColor = MaterialTheme.colorScheme.surface
                                        )
                        ) { Text("Done", fontWeight = FontWeight.SemiBold) }
                }
        }
}
@Composable
fun PremiumAccountCard(
        title: String,
        subtitle: String,
        photoUrl: String? = null,
        isLoggedIn: Boolean = false,
        onClick: () -> Unit = {},
        onLogout: () -> Unit = {}
) {
        val haptic = LocalHapticFeedback.current
        val primaryColor = MaterialTheme.colorScheme.primary

        if (!isLoggedIn) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Box(
                                        modifier =
                                                Modifier.size(44.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(
                                                                primaryColor.copy(alpha = 0.14f)
                                                        ),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Icon(
                                                imageVector = Icons.Outlined.CloudUpload,
                                                contentDescription = null,
                                                tint = primaryColor,
                                                modifier = Modifier.size(22.dp)
                                        )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                        text = title,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 16.sp,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Surface(
                                                        shape = RoundedCornerShape(50),
                                                        color = iOSOrange.copy(alpha = 0.14f)
                                                ) {
                                                        Text(
                                                                text = "Local Only",
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = iOSOrange,
                                                                modifier =
                                                                        Modifier.padding(
                                                                                horizontal = 8.dp,
                                                                                vertical = 2.dp
                                                                        )
                                                        )
                                                }
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                                text = subtitle,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                lineHeight = 16.sp
                                        )
                                }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                AccountPerkItem(
                                        Icons.Outlined.VerifiedUser,
                                        "Auto Backup",
                                        Modifier.weight(1f)
                                )
                                AccountPerkItem(
                                        Icons.Outlined.Sync,
                                        "Live Sync",
                                        Modifier.weight(1f)
                                )
                                AccountPerkItem(
                                        Icons.Outlined.Devices,
                                        "Any Device",
                                        Modifier.weight(1f)
                                )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Button(
                                onClick = {
                                        haptic.performHapticFeedback(
                                                HapticFeedbackType.TextHandleMove
                                        )
                                        onClick()
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors =
                                        ButtonDefaults.buttonColors(
                                                containerColor = primaryColor,
                                                contentColor = Color.White
                                        ),
                                elevation =
                                        ButtonDefaults.buttonElevation(
                                                0.dp,
                                                0.dp,
                                                0.dp,
                                                0.dp,
                                                0.dp
                                        ),
                                modifier = Modifier.fillMaxWidth().height(44.dp)
                        ) {
                                Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Login,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                        text = "Sign In or Create Account",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                )
                        }
                }
        } else {
                val initials =
                        remember(title) {
                                title.trim()
                                        .split(Regex("\\s+"))
                                        .filter { it.isNotEmpty() }
                                        .take(2)
                                        .joinToString("") { it.first().uppercaseChar().toString() }
                                        .ifEmpty { "A" }
                        }

                Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                                modifier =
                                        Modifier.fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Box(
                                        modifier =
                                                Modifier.size(48.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                                primaryColor.copy(alpha = 0.14f)
                                                        ),
                                        contentAlignment = Alignment.Center
                                ) {
                                        if (!photoUrl.isNullOrBlank()) {
                                                AsyncImage(
                                                        model = photoUrl,
                                                        contentDescription = title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier =
                                                                Modifier.fillMaxSize()
                                                                        .clip(CircleShape)
                                                )
                                        } else {
                                                Text(
                                                        text = initials,
                                                        fontSize = 16.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = primaryColor
                                                )
                                        }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                                text = title,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 16.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                                text = subtitle,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                        )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Surface(
                                        shape = RoundedCornerShape(50),
                                        color = SuccessGreen.copy(alpha = 0.14f)
                                ) {
                                        Row(
                                                modifier =
                                                        Modifier.padding(
                                                                horizontal = 9.dp,
                                                                vertical = 4.dp
                                                        ),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                                Icon(
                                                        imageVector = Icons.Outlined.CloudDone,
                                                        contentDescription = null,
                                                        tint = SuccessGreen,
                                                        modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                        text = "Synced",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = SuccessGreen
                                                )
                                        }
                                }
                        }

                        HorizontalDivider(
                                modifier = Modifier.padding(start = 16.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )

                        Row(
                                modifier =
                                        Modifier.fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                        Icon(
                                                imageVector = Icons.Outlined.VerifiedUser,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                                text = "Cloud sync is active",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                }

                                FilledTonalButton(
                                        onClick = {
                                                haptic.performHapticFeedback(
                                                        HapticFeedbackType.TextHandleMove
                                                )
                                                onLogout()
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors =
                                                ButtonDefaults.filledTonalButtonColors(
                                                        containerColor =
                                                                ErrorRed.copy(alpha = 0.10f),
                                                        contentColor = ErrorRed
                                                ),
                                        elevation =
                                                ButtonDefaults.buttonElevation(
                                                        0.dp,
                                                        0.dp,
                                                        0.dp,
                                                        0.dp,
                                                        0.dp
                                                ),
                                        contentPadding =
                                                PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                        modifier = Modifier.height(34.dp)
                                ) {
                                        Text(
                                                text = "Sign Out",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                        )
                                }
                        }
                }
        }
}

@Composable
private fun AccountPerkItem(icon: ImageVector, label: String, modifier: Modifier = Modifier) {
        Surface(
                modifier = modifier,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ) {
                Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                ) {
                        Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                                text = label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                        )
                }
        }
}
