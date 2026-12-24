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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DockCustomizationDialog(
        currentItems: List<String>,
        onDismiss: () -> Unit,
        onSave: (List<String>) -> Unit
) {
        val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        val defaultItems = remember { listOf("parties", "expenses", "inventory") }
        val allTabs = remember {
                listOf(
                        com.example.awancoalledger.NavTab(
                                "Contacts",
                                "parties",
                                androidx.compose.material.icons.Icons.Rounded.People
                        ),
                        com.example.awancoalledger.NavTab(
                                "Expenses",
                                "expenses",
                                androidx.compose.material.icons.Icons.Rounded.Payments
                        ),
                        com.example.awancoalledger.NavTab(
                                "Inventory",
                                "inventory",
                                androidx.compose.material.icons.Icons.Rounded.Layers
                        ),
                        com.example.awancoalledger.NavTab(
                                "Notes",
                                "notes",
                                androidx.compose.material.icons.Icons.Rounded.Description
                        ),
                        com.example.awancoalledger.NavTab(
                                "Vehicles",
                                "vehicle_tracker",
                                androidx.compose.material.icons.Icons.Rounded.LocalShipping
                        )
                )
        }

        var selectedItems by remember(currentItems) { mutableStateOf(currentItems) }
        var fullHintVisible by remember { mutableStateOf(false) }

        val isReady = selectedItems.size == 3
        val isDefault = selectedItems == defaultItems
        val selectedTabs = selectedItems.mapNotNull { route -> allTabs.find { it.route == route } }
        val unselectedTabs = allTabs.filter { it.route !in selectedItems }
        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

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
                        // Header
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                                text = "Customize Dock",
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                                text = "Choose and arrange your 3 middle tabs",
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                }

                                FilledTonalButton(
                                        onClick = {
                                                haptic.performHapticFeedback(
                                                        HapticFeedbackType.TextHandleMove
                                                )
                                                selectedItems = defaultItems
                                                fullHintVisible = false
                                        },
                                        enabled = !isDefault,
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
                                                PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        colors =
                                                ButtonDefaults.filledTonalButtonColors(
                                                        containerColor =
                                                                MaterialTheme.colorScheme
                                                                        .surfaceVariant.copy(
                                                                        alpha = 0.65f
                                                                ),
                                                        contentColor =
                                                                MaterialTheme.colorScheme.onSurface
                                                ),
                                        modifier = Modifier.height(34.dp)
                                ) {
                                        Icon(
                                                imageVector = Icons.Outlined.RestartAlt,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                                "Reset",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                        )
                                }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Live miniature dock preview
                        Text(
                                text = "PREVIEW",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.6.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
                        )
                        Surface(
                                shape = RoundedCornerShape(28.dp),
                                color =
                                        if (isDark) Color(0xFF1C1C1E)
                                        else
                                                MaterialTheme.colorScheme.surfaceVariant.copy(
                                                        alpha = 0.55f
                                                ),
                                modifier = Modifier.fillMaxWidth()
                        ) {
                                Row(
                                        modifier =
                                                Modifier.fillMaxWidth()
                                                        .padding(
                                                                horizontal = 10.dp,
                                                                vertical = 10.dp
                                                        ),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                        DockPreviewSlot(
                                                icon =
                                                        androidx.compose.material.icons.Icons
                                                                .Rounded.Home,
                                                label = "Home",
                                                isPinned = true,
                                                isEmpty = false,
                                                modifier = Modifier.weight(1f)
                                        )
                                        for (slot in 0 until 3) {
                                                val tab = selectedTabs.getOrNull(slot)
                                                DockPreviewSlot(
                                                        icon = tab?.icon ?: Icons.Outlined.Add,
                                                        label = tab?.title ?: "Empty",
                                                        isPinned = false,
                                                        isEmpty = tab == null,
                                                        modifier = Modifier.weight(1f)
                                                )
                                        }
                                        DockPreviewSlot(
                                                icon =
                                                        androidx.compose.material.icons.Icons
                                                                .Rounded.Settings,
                                                label = "Settings",
                                                isPinned = true,
                                                isEmpty = false,
                                                modifier = Modifier.weight(1f)
                                        )
                                }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // IN DOCK header + counter pill
                        Row(
                                modifier =
                                        Modifier.fillMaxWidth()
                                                .padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Text(
                                        text = "IN DOCK",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.6.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                        shape = RoundedCornerShape(50),
                                        color =
                                                (if (isReady) SuccessGreen else iOSOrange).copy(
                                                        alpha = 0.14f
                                                )
                                ) {
                                        Text(
                                                text =
                                                        if (isReady) "3 of 3 selected"
                                                        else "Pick ${3 - selectedItems.size} more",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isReady) SuccessGreen else iOSOrange,
                                                modifier =
                                                        Modifier.padding(
                                                                horizontal = 9.dp,
                                                                vertical = 3.dp
                                                        )
                                        )
                                }
                        }

                        Surface(
                                shape = RoundedCornerShape(16.dp),
                                color =
                                        MaterialTheme.colorScheme.surfaceVariant.copy(
                                                alpha = 0.38f
                                        ),
                                modifier = Modifier.fillMaxWidth()
                        ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                        selectedTabs.forEachIndexed { index, tab ->
                                                Row(
                                                        modifier =
                                                                Modifier.fillMaxWidth()
                                                                        .padding(
                                                                                horizontal = 12.dp,
                                                                                vertical = 10.dp
                                                                        ),
                                                        verticalAlignment =
                                                                Alignment.CenterVertically
                                                ) {
                                                        Box(
                                                                modifier =
                                                                        Modifier.size(34.dp)
                                                                                .clip(CircleShape)
                                                                                .clickable(
                                                                                        enabled =
                                                                                                selectedItems
                                                                                                        .size >
                                                                                                        1
                                                                                ) {
                                                                                        haptic.performHapticFeedback(
                                                                                                HapticFeedbackType
                                                                                                        .TextHandleMove
                                                                                        )
                                                                                        selectedItems =
                                                                                                selectedItems -
                                                                                                        tab.route
                                                                                        fullHintVisible =
                                                                                                false
                                                                                },
                                                                contentAlignment = Alignment.Center
                                                        ) {
                                                                Icon(
                                                                        imageVector =
                                                                                Icons.Outlined
                                                                                        .RemoveCircle,
                                                                        contentDescription =
                                                                                "Remove ${tab.title}",
                                                                        tint =
                                                                                if (selectedItems
                                                                                                .size >
                                                                                                1
                                                                                )
                                                                                        ErrorRed
                                                                                else
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .onSurfaceVariant
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.3f
                                                                                                ),
                                                                        modifier =
                                                                                Modifier.size(21.dp)
                                                                )
                                                        }

                                                        Spacer(modifier = Modifier.width(6.dp))

                                                        Box(
                                                                modifier =
                                                                        Modifier.size(36.dp)
                                                                                .clip(
                                                                                        RoundedCornerShape(
                                                                                                10.dp
                                                                                        )
                                                                                )
                                                                                .background(
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .primary
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.13f
                                                                                                )
                                                                                ),
                                                                contentAlignment = Alignment.Center
                                                        ) {
                                                                Icon(
                                                                        imageVector = tab.icon,
                                                                        contentDescription = null,
                                                                        tint =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .primary,
                                                                        modifier =
                                                                                Modifier.size(19.dp)
                                                                )
                                                        }

                                                        Spacer(modifier = Modifier.width(12.dp))

                                                        Column(modifier = Modifier.weight(1f)) {
                                                                Text(
                                                                        text = tab.title,
                                                                        color =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .onSurface,
                                                                        fontWeight =
                                                                                FontWeight.SemiBold,
                                                                        fontSize = 15.sp,
                                                                        maxLines = 1
                                                                )
                                                                Text(
                                                                        text =
                                                                                "Position ${index + 1}",
                                                                        color =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .onSurfaceVariant,
                                                                        fontSize = 11.sp
                                                                )
                                                        }

                                                        Row(
                                                                horizontalArrangement =
                                                                        Arrangement.spacedBy(6.dp)
                                                        ) {
                                                                Surface(
                                                                        onClick = {
                                                                                if (index > 0) {
                                                                                        haptic.performHapticFeedback(
                                                                                                HapticFeedbackType
                                                                                                        .TextHandleMove
                                                                                        )
                                                                                        val newList =
                                                                                                selectedItems
                                                                                                        .toMutableList()
                                                                                        val tmp =
                                                                                                newList[
                                                                                                        index]
                                                                                        newList[
                                                                                                index] =
                                                                                                newList[
                                                                                                        index -
                                                                                                                1]
                                                                                        newList[
                                                                                                index -
                                                                                                        1] =
                                                                                                tmp
                                                                                        selectedItems =
                                                                                                newList
                                                                                }
                                                                        },
                                                                        enabled = index > 0,
                                                                        shape =
                                                                                RoundedCornerShape(
                                                                                        10.dp
                                                                                ),
                                                                        color =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .surface
                                                                                        .copy(
                                                                                                alpha =
                                                                                                        if (index >
                                                                                                                        0
                                                                                                        )
                                                                                                                0.9f
                                                                                                        else
                                                                                                                0.35f
                                                                                        ),
                                                                        modifier =
                                                                                Modifier.size(34.dp)
                                                                ) {
                                                                        Box(
                                                                                contentAlignment =
                                                                                        Alignment
                                                                                                .Center
                                                                        ) {
                                                                                Icon(
                                                                                        imageVector =
                                                                                                Icons.Outlined
                                                                                                        .KeyboardArrowUp,
                                                                                        contentDescription =
                                                                                                "Move Up",
                                                                                        tint =
                                                                                                if (index >
                                                                                                                0
                                                                                                )
                                                                                                        MaterialTheme
                                                                                                                .colorScheme
                                                                                                                .onSurface
                                                                                                else
                                                                                                        MaterialTheme
                                                                                                                .colorScheme
                                                                                                                .onSurfaceVariant
                                                                                                                .copy(
                                                                                                                        alpha =
                                                                                                                                0.35f
                                                                                                                ),
                                                                                        modifier =
                                                                                                Modifier.size(
                                                                                                        19.dp
                                                                                                )
                                                                                )
                                                                        }
                                                                }

                                                                Surface(
                                                                        onClick = {
                                                                                if (index <
                                                                                                selectedTabs
                                                                                                        .size -
                                                                                                        1
                                                                                ) {
                                                                                        haptic.performHapticFeedback(
                                                                                                HapticFeedbackType
                                                                                                        .TextHandleMove
                                                                                        )
                                                                                        val newList =
                                                                                                selectedItems
                                                                                                        .toMutableList()
                                                                                        val tmp =
                                                                                                newList[
                                                                                                        index]
                                                                                        newList[
                                                                                                index] =
                                                                                                newList[
                                                                                                        index +
                                                                                                                1]
                                                                                        newList[
                                                                                                index +
                                                                                                        1] =
                                                                                                tmp
                                                                                        selectedItems =
                                                                                                newList
                                                                                }
                                                                        },
                                                                        enabled =
                                                                                index <
                                                                                        selectedTabs
                                                                                                .size -
                                                                                                1,
                                                                        shape =
                                                                                RoundedCornerShape(
                                                                                        10.dp
                                                                                ),
                                                                        color =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .surface
                                                                                        .copy(
                                                                                                alpha =
                                                                                                        if (index <
                                                                                                                        selectedTabs
                                                                                                                                .size -
                                                                                                                                1
                                                                                                        )
                                                                                                                0.9f
                                                                                                        else
                                                                                                                0.35f
                                                                                        ),
                                                                        modifier =
                                                                                Modifier.size(34.dp)
                                                                ) {
                                                                        Box(
                                                                                contentAlignment =
                                                                                        Alignment
                                                                                                .Center
                                                                        ) {
                                                                                Icon(
                                                                                        imageVector =
                                                                                                Icons.Outlined
                                                                                                        .KeyboardArrowDown,
                                                                                        contentDescription =
                                                                                                "Move Down",
                                                                                        tint =
                                                                                                if (index <
                                                                                                                selectedTabs
                                                                                                                        .size -
                                                                                                                        1
                                                                                                )
                                                                                                        MaterialTheme
                                                                                                                .colorScheme
                                                                                                                .onSurface
                                                                                                else
                                                                                                        MaterialTheme
                                                                                                                .colorScheme
                                                                                                                .onSurfaceVariant
                                                                                                                .copy(
                                                                                                                        alpha =
                                                                                                                                0.35f
                                                                                                                ),
                                                                                        modifier =
                                                                                                Modifier.size(
                                                                                                        19.dp
                                                                                                )
                                                                                )
                                                                        }
                                                                }
                                                        }
                                                }
                                                if (index < selectedTabs.size - 1) {
                                                        HorizontalDivider(
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .outlineVariant
                                                                                .copy(
                                                                                        alpha =
                                                                                                0.45f
                                                                                ),
                                                                thickness = 0.5.dp,
                                                                modifier =
                                                                        Modifier.padding(
                                                                                start = 52.dp
                                                                        )
                                                        )
                                                }
                                        }
                                }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // AVAILABLE header
                        Row(
                                modifier =
                                        Modifier.fillMaxWidth()
                                                .padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                                Text(
                                        text = "AVAILABLE",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.6.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (fullHintVisible && isReady) {
                                        Text(
                                                text = "Remove one above first",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = iOSOrange
                                        )
                                }
                        }

                        Surface(
                                shape = RoundedCornerShape(16.dp),
                                color =
                                        MaterialTheme.colorScheme.surfaceVariant.copy(
                                                alpha = 0.38f
                                        ),
                                modifier = Modifier.fillMaxWidth()
                        ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                        if (unselectedTabs.isEmpty()) {
                                                Text(
                                                        text = "All tabs are currently in the dock",
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .onSurfaceVariant,
                                                        modifier = Modifier.padding(16.dp),
                                                        fontSize = 14.sp
                                                )
                                        } else {
                                                unselectedTabs.forEachIndexed { index, tab ->
                                                        val canAdd = selectedItems.size < 3
                                                        Row(
                                                                modifier =
                                                                        Modifier.fillMaxWidth()
                                                                                .clickable {
                                                                                        haptic.performHapticFeedback(
                                                                                                HapticFeedbackType
                                                                                                        .TextHandleMove
                                                                                        )
                                                                                        if (canAdd
                                                                                        ) {
                                                                                                selectedItems =
                                                                                                        selectedItems +
                                                                                                                tab.route
                                                                                                fullHintVisible =
                                                                                                        false
                                                                                        } else {
                                                                                                fullHintVisible =
                                                                                                        true
                                                                                        }
                                                                                }
                                                                                .padding(
                                                                                        horizontal =
                                                                                                12.dp,
                                                                                        vertical =
                                                                                                11.dp
                                                                                ),
                                                                verticalAlignment =
                                                                        Alignment.CenterVertically
                                                        ) {
                                                                Box(
                                                                        modifier =
                                                                                Modifier.size(
                                                                                        34.dp
                                                                                ),
                                                                        contentAlignment =
                                                                                Alignment.Center
                                                                ) {
                                                                        Icon(
                                                                                imageVector =
                                                                                        Icons.Outlined
                                                                                                .AddCircle,
                                                                                contentDescription =
                                                                                        "Add ${tab.title}",
                                                                                tint =
                                                                                        if (canAdd)
                                                                                                SuccessGreen
                                                                                        else
                                                                                                MaterialTheme
                                                                                                        .colorScheme
                                                                                                        .onSurfaceVariant
                                                                                                        .copy(
                                                                                                                alpha =
                                                                                                                        0.35f
                                                                                                        ),
                                                                                modifier =
                                                                                        Modifier.size(
                                                                                                21.dp
                                                                                        )
                                                                        )
                                                                }

                                                                Spacer(
                                                                        modifier =
                                                                                Modifier.width(6.dp)
                                                                )

                                                                Box(
                                                                        modifier =
                                                                                Modifier.size(36.dp)
                                                                                        .clip(
                                                                                                RoundedCornerShape(
                                                                                                        10.dp
                                                                                                )
                                                                                        )
                                                                                        .background(
                                                                                                MaterialTheme
                                                                                                        .colorScheme
                                                                                                        .surface
                                                                                                        .copy(
                                                                                                                alpha =
                                                                                                                        0.7f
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
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .onSurface
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                if (canAdd
                                                                                                                )
                                                                                                                        0.85f
                                                                                                                else
                                                                                                                        0.45f
                                                                                                ),
                                                                                modifier =
                                                                                        Modifier.size(
                                                                                                19.dp
                                                                                        )
                                                                        )
                                                                }

                                                                Spacer(
                                                                        modifier =
                                                                                Modifier.width(
                                                                                        12.dp
                                                                                )
                                                                )

                                                                Text(
                                                                        text = tab.title,
                                                                        modifier =
                                                                                Modifier.weight(1f),
                                                                        color =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .onSurface
                                                                                        .copy(
                                                                                                alpha =
                                                                                                        if (canAdd
                                                                                                        )
                                                                                                                1f
                                                                                                        else
                                                                                                                0.55f
                                                                                        ),
                                                                        fontWeight =
                                                                                FontWeight.Medium,
                                                                        fontSize = 15.sp
                                                                )

                                                                Text(
                                                                        text =
                                                                                if (canAdd) "Add"
                                                                                else "Full",
                                                                        fontSize = 12.sp,
                                                                        fontWeight =
                                                                                FontWeight.SemiBold,
                                                                        color =
                                                                                if (canAdd)
                                                                                        SuccessGreen
                                                                                else
                                                                                        MaterialTheme
                                                                                                .colorScheme
                                                                                                .onSurfaceVariant
                                                                                                .copy(
                                                                                                        alpha =
                                                                                                                0.45f
                                                                                                ),
                                                                        modifier =
                                                                                Modifier.padding(
                                                                                        end = 6.dp
                                                                                )
                                                                )
                                                        }
                                                        if (index < unselectedTabs.size - 1) {
                                                                HorizontalDivider(
                                                                        color =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .outlineVariant
                                                                                        .copy(
                                                                                                alpha =
                                                                                                        0.45f
                                                                                        ),
                                                                        thickness = 0.5.dp,
                                                                        modifier =
                                                                                Modifier.padding(
                                                                                        start =
                                                                                                52.dp
                                                                                )
                                                                )
                                                        }
                                                }
                                        }
                                }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        // Footer buttons
                        Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                                FilledTonalButton(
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
                                        modifier = Modifier.weight(1f).height(48.dp)
                                ) { Text("Cancel", fontWeight = FontWeight.SemiBold) }

                                Button(
                                        onClick = {
                                                if (isReady) {
                                                        onSave(selectedItems)
                                                        onDismiss()
                                                }
                                        },
                                        enabled = isReady,
                                        shape = RoundedCornerShape(14.dp),
                                        colors =
                                                ButtonDefaults.buttonColors(
                                                        containerColor =
                                                                MaterialTheme.colorScheme.primary,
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
                                ) { Text("Save Dock", fontWeight = FontWeight.SemiBold) }
                        }
                }
        }
}

@Composable
private fun DockPreviewSlot(
        icon: ImageVector,
        label: String,
        isPinned: Boolean,
        isEmpty: Boolean,
        modifier: Modifier = Modifier
) {
        val tint =
                when {
                        isEmpty -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        isPinned -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.primary
                }
        Column(
                modifier =
                        modifier.clip(RoundedCornerShape(18.dp))
                                .background(
                                        if (!isPinned && !isEmpty)
                                                MaterialTheme.colorScheme.primary.copy(
                                                        alpha = 0.12f
                                                )
                                        else Color.Transparent
                                )
                                .padding(vertical = 7.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
                Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(19.dp)
                )
                Text(
                        text = label,
                        fontSize = 10.sp,
                        fontWeight =
                                if (!isPinned && !isEmpty) FontWeight.SemiBold
                                else FontWeight.Normal,
                        color = tint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                )
        }
}
