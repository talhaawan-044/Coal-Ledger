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
internal fun DockGlassIntensityRow(intensity: Int, onIntensityChange: (Int) -> Unit) {
        val defaultIntensity = SettingsRepository.DEFAULT_LIQUID_GLASS_INTENSITY
        val colors = MaterialTheme.colorScheme

        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Glass Intensity", modifier = Modifier.weight(1f), fontSize = 16.sp)
                        Text("$intensity%", color = colors.onSurfaceVariant, fontSize = 15.sp)
                        TextButton(
                                onClick = { onIntensityChange(defaultIntensity) },
                                enabled = intensity != defaultIntensity
                        ) { Text("Reset") }
                }
                IosSlider(
                        value = intensity.toFloat(),
                        onValueChange = { onIntensityChange(it.roundToInt()) },
                        modifier =
                                Modifier.fillMaxWidth().semantics {
                                        contentDescription = "Glass Intensity"
                                        stateDescription = "$intensity%"
                                },
                        valueRange = 0f..100f,
                        steps = 19
                )
        }
        HorizontalDivider(
                modifier = Modifier.padding(start = 64.dp),
                color = colors.outline.copy(alpha = 0.1f)
        )
}
@Composable
fun EditFieldDialog(field: Pair<String, String>, onDismiss: () -> Unit, onSave: (String) -> Unit) {
        val label = field.first
        val initialText = field.second
        var textFieldValue by
                remember(field) {
                        mutableStateOf(
                                androidx.compose.ui.text.input.TextFieldValue(
                                        text = initialText,
                                        selection =
                                                androidx.compose.ui.text.TextRange(
                                                        initialText.length
                                                )
                                )
                        )
                }
        val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }

        LaunchedEffect(Unit) { focusRequester.requestFocus() }

        val helperMessage =
                when (label) {
                        "Business Name" -> "Shown on your invoices and profile"
                        "Owner Name" -> "Used for reports and backup filenames"
                        "Phone" -> "Displayed on invoices and receipts"
                        "Oil Interval" -> "Default service interval in kilometers"
                        else -> "Enter a new value below"
                }
        val placeholder =
                when (label) {
                        "Business Name" -> "e.g. Awan Coal Traders"
                        "Owner Name" -> "e.g. Muhammad Ali"
                        "Phone" -> "e.g. +92 300 1234567"
                        "Oil Interval" -> "e.g. 3000"
                        else -> label
                }
        val keyboardType =
                when (label) {
                        "Phone" -> androidx.compose.ui.text.input.KeyboardType.Phone
                        "Oil Interval" -> androidx.compose.ui.text.input.KeyboardType.Number
                        else -> androidx.compose.ui.text.input.KeyboardType.Text
                }
        val capitalization =
                when (label) {
                        "Business Name", "Owner Name" ->
                                androidx.compose.ui.text.input.KeyboardCapitalization.Words
                        else -> androidx.compose.ui.text.input.KeyboardCapitalization.None
                }
        val suffixText = if (label == "Oil Interval") "km" else null

        IOSAlertDialog(
                onDismissRequest = onDismiss,
                title = label,
                message = helperMessage,
                content = {
                        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                        val fieldBg =
                                if (isDark) Color(0xFF1C1C1E) else Color.White.copy(alpha = 0.85f)
                        val borderColor =
                                if (isDark) Color.White.copy(alpha = 0.14f)
                                else Color.Black.copy(alpha = 0.10f)

                        androidx.compose.foundation.text.BasicTextField(
                                value = textFieldValue,
                                onValueChange = { textFieldValue = it },
                                singleLine = true,
                                textStyle =
                                        androidx.compose.ui.text.TextStyle(
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Normal
                                        ),
                                cursorBrush =
                                        androidx.compose.ui.graphics.SolidColor(
                                                MaterialTheme.colorScheme.primary
                                        ),
                                keyboardOptions =
                                        androidx.compose.foundation.text.KeyboardOptions(
                                                keyboardType = keyboardType,
                                                capitalization = capitalization,
                                                imeAction =
                                                        androidx.compose.ui.text.input.ImeAction
                                                                .Done
                                        ),
                                keyboardActions =
                                        androidx.compose.foundation.text.KeyboardActions(
                                                onDone = { onSave(textFieldValue.text.trim()) }
                                        ),
                                modifier =
                                        Modifier.fillMaxWidth()
                                                .padding(top = 4.dp)
                                                .focusRequester(focusRequester),
                                decorationBox = { innerTextField ->
                                        Row(
                                                modifier =
                                                        Modifier.fillMaxWidth()
                                                                .height(42.dp)
                                                                .clip(RoundedCornerShape(10.dp))
                                                                .background(fieldBg)
                                                                .border(
                                                                        0.75.dp,
                                                                        borderColor,
                                                                        RoundedCornerShape(10.dp)
                                                                )
                                                                .padding(start = 12.dp, end = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                        ) {
                                                Box(
                                                        modifier = Modifier.weight(1f),
                                                        contentAlignment = Alignment.CenterStart
                                                ) {
                                                        if (textFieldValue.text.isEmpty()) {
                                                                Text(
                                                                        text = placeholder,
                                                                        fontSize = 14.sp,
                                                                        color =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .onSurfaceVariant
                                                                                        .copy(
                                                                                                alpha =
                                                                                                        0.55f
                                                                                        ),
                                                                        maxLines = 1,
                                                                        overflow =
                                                                                TextOverflow
                                                                                        .Ellipsis
                                                                )
                                                        }
                                                        innerTextField()
                                                }

                                                if (suffixText != null &&
                                                                textFieldValue.text.isNotEmpty()
                                                ) {
                                                        Text(
                                                                text = suffixText,
                                                                fontSize = 13.sp,
                                                                fontWeight = FontWeight.Medium,
                                                                color =
                                                                        MaterialTheme.colorScheme
                                                                                .onSurfaceVariant,
                                                                modifier =
                                                                        Modifier.padding(
                                                                                horizontal = 4.dp
                                                                        )
                                                        )
                                                }

                                                if (textFieldValue.text.isNotEmpty()) {
                                                        Box(
                                                                modifier =
                                                                        Modifier.size(28.dp)
                                                                                .clip(CircleShape)
                                                                                .clickable {
                                                                                        textFieldValue =
                                                                                                androidx.compose
                                                                                                        .ui
                                                                                                        .text
                                                                                                        .input
                                                                                                        .TextFieldValue(
                                                                                                                ""
                                                                                                        )
                                                                                },
                                                                contentAlignment = Alignment.Center
                                                        ) {
                                                                Icon(
                                                                        imageVector =
                                                                                Icons.Outlined
                                                                                        .Cancel,
                                                                        contentDescription =
                                                                                "Clear",
                                                                        tint =
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .onSurfaceVariant
                                                                                        .copy(
                                                                                                alpha =
                                                                                                        0.55f
                                                                                        ),
                                                                        modifier =
                                                                                Modifier.size(16.dp)
                                                                )
                                                        }
                                                }
                                        }
                                }
                        )
                },
                buttons = {
                        IOSDialogButton(text = "Cancel", onClick = onDismiss)
                        IOSDialogButton(
                                text = "Save",
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                isLast = true,
                                onClick = { onSave(textFieldValue.text.trim()) }
                        )
                }
        )
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountrySelectionModal(
        onDismiss: () -> Unit,
        onCustomRequest: () -> Unit,
        onCountrySelected: (com.example.awancoalledger.data.CountryConfig) -> Unit
) {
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
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp).padding(bottom = 32.dp)) {
                        Text(
                                "Select Country",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(bottom = 16.dp)
                        )

                        androidx.compose.foundation.lazy.LazyColumn {
                                items(com.example.awancoalledger.data.SUPPORTED_COUNTRIES.size) {
                                        index ->
                                        val country =
                                                com.example.awancoalledger.data.SUPPORTED_COUNTRIES[
                                                        index]
                                        Row(
                                                modifier =
                                                        Modifier.fillMaxWidth()
                                                                .clickable {
                                                                        onCountrySelected(country)
                                                                }
                                                                .padding(
                                                                        vertical = 16.dp,
                                                                        horizontal = 8.dp
                                                                ),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                                Text(
                                                        text = country.name,
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                        text = country.code,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                )
                                        }
                                        if (index <
                                                        com.example
                                                                .awancoalledger
                                                                .data
                                                                .SUPPORTED_COUNTRIES
                                                                .size - 1
                                        ) {
                                                androidx.compose.material3.Divider(
                                                        color =
                                                                MaterialTheme.colorScheme
                                                                        .onSurfaceVariant.copy(
                                                                        alpha = 0.1f
                                                                )
                                                )
                                        }
                                }
                                item {
                                        androidx.compose.material3.Divider(
                                                color =
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                                .copy(alpha = 0.1f)
                                        )
                                        Row(
                                                modifier =
                                                        Modifier.fillMaxWidth()
                                                                .clickable { onCustomRequest() }
                                                                .padding(
                                                                        vertical = 16.dp,
                                                                        horizontal = 8.dp
                                                                ),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                                Text(
                                                        text = "Other / Custom",
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Icon(
                                                        androidx.compose.material.icons.Icons
                                                                .AutoMirrored.Outlined
                                                                .KeyboardArrowRight,
                                                        contentDescription = "Enter Custom Code",
                                                        tint =
                                                                MaterialTheme.colorScheme
                                                                        .onSurfaceVariant
                                                )
                                        }
                                }
                        }
                }
        }
}

@Composable
internal fun ThemeModeRow(currentMode: String, onModeSelected: (String) -> Unit) {
        val options =
                listOf(
                        Triple(
                                SettingsRepository.THEME_SYSTEM,
                                "System",
                                Icons.Outlined.BrightnessAuto
                        ),
                        Triple(SettingsRepository.THEME_LIGHT, "Light", Icons.Outlined.LightMode),
                        Triple(SettingsRepository.THEME_DARK, "Dark", Icons.Outlined.DarkMode)
                )
        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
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
                                                .background(iOSPurple.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                        ) {
                                Icon(
                                        imageVector = Icons.Outlined.DarkMode,
                                        contentDescription = null,
                                        tint = iOSPurple,
                                        modifier = Modifier.size(17.dp)
                                )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                                text = "Appearance",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                        )
                        Text(
                                text =
                                        when (currentMode) {
                                                SettingsRepository.THEME_LIGHT -> "Light"
                                                SettingsRepository.THEME_DARK -> "Dark"
                                                else -> "System"
                                        },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        options.forEach { (mode, label, icon) ->
                                val selected = currentMode == mode
                                val bgColor by
                                        animateColorAsState(
                                                targetValue =
                                                        if (selected) activeBg
                                                        else Color.Transparent,
                                                label = "themeModeBg"
                                        )
                                val contentColor by
                                        animateColorAsState(
                                                targetValue =
                                                        if (selected)
                                                                MaterialTheme.colorScheme.onSurface
                                                        else
                                                                MaterialTheme.colorScheme
                                                                        .onSurfaceVariant,
                                                label = "themeModeText"
                                        )
                                Box(
                                        modifier =
                                                Modifier.weight(1f)
                                                        .height(36.dp)
                                                        .clip(RoundedCornerShape(9.dp))
                                                        .background(bgColor)
                                                        .clickable { onModeSelected(mode) },
                                        contentAlignment = Alignment.Center
                                ) {
                                        Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                                Icon(
                                                        imageVector = icon,
                                                        contentDescription = null,
                                                        tint = contentColor,
                                                        modifier = Modifier.size(15.dp)
                                                )
                                                Text(
                                                        text = label,
                                                        fontSize = 13.sp,
                                                        fontWeight =
                                                                if (selected) FontWeight.SemiBold
                                                                else FontWeight.Medium,
                                                        color = contentColor,
                                                        maxLines = 1
                                                )
                                        }
                                }
                        }
                }
        }
}
@Composable
fun AccentColorRow(
        viewModel: SettingsViewModel,
        haptic: androidx.compose.ui.hapticfeedback.HapticFeedback
) {
        val currentHex by viewModel.accentColorHex.collectAsState()

        val accentColors =
                listOf(
                        "#007AFF" to "Blue",
                        "#56D25B" to "Green",
                        "#FF9500" to "Orange",
                        "#FF3B30" to "Red",
                        "#5A595E" to "Slate",
                        "#e3d714" to "Yellow"
                )
        val selectedName =
                accentColors.firstOrNull { it.first.equals(currentHex, ignoreCase = true) }?.second
                        ?: "Custom"

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                        modifier =
                                                Modifier.size(30.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(
                                                                MaterialTheme.colorScheme.primary
                                                                        .copy(alpha = 0.14f)
                                                        ),
                                        contentAlignment = Alignment.Center
                                ) {
                                        Icon(
                                                imageVector = Icons.Outlined.Palette,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(17.dp)
                                        )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                        "Accent Color",
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium
                                )
                        }
                        Text(
                                selectedName,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp
                        )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                ) {
                        accentColors.forEach { (hex, label) ->
                                val color =
                                        runCatching {
                                                Color(android.graphics.Color.parseColor(hex))
                                        }
                                                .getOrDefault(Color.Gray)
                                val isSelected = currentHex.equals(hex, ignoreCase = true)
                                val checkTint =
                                        if (color.luminance() > 0.55f) Color.Black else Color.White
                                Box(
                                        modifier =
                                                Modifier.size(42.dp)
                                                        .clip(CircleShape)
                                                        .background(color)
                                                        .border(
                                                                width =
                                                                        if (isSelected) 2.5.dp
                                                                        else 0.dp,
                                                                color =
                                                                        if (isSelected)
                                                                                MaterialTheme
                                                                                        .colorScheme
                                                                                        .onSurface
                                                                                        .copy(
                                                                                                alpha =
                                                                                                        0.3f
                                                                                        )
                                                                        else Color.Transparent,
                                                                shape = CircleShape
                                                        )
                                                        .clickable {
                                                                haptic.performHapticFeedback(
                                                                        HapticFeedbackType
                                                                                .TextHandleMove
                                                                )
                                                                viewModel.updateAccentColorHex(hex)
                                                        },
                                        contentAlignment = Alignment.Center
                                ) {
                                        if (isSelected) {
                                                Icon(
                                                        imageVector = Icons.Outlined.Check,
                                                        contentDescription = "$label selected",
                                                        tint = checkTint,
                                                        modifier = Modifier.size(19.dp)
                                                )
                                        }
                                }
                        }
                }
        }
}
