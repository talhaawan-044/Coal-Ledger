package com.example.awancoalledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.awancoalledger.ui.theme.iOSGreen
import com.example.awancoalledger.ui.theme.iOSOrange

/**
 * Ranked stop-name selector with radio indicators and confidence/distance badges.
 * Selecting any option updates only the label/hint; coordinates stay untouched.
 */
@Composable
internal fun RouteStopNamePicker(
    currentName: String,
    suggestions: List<StopNameSuggestion>,
    enabled: Boolean,
    onPick: (StopNameSuggestion) -> Unit,
    onCustomNameChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val matchesSuggestion = remember(currentName, suggestions) {
        suggestions.any { it.place.title.equals(currentName.trim(), ignoreCase = true) }
    }
    var customSelected by remember(suggestions) {
        mutableStateOf(suggestions.isEmpty() || (currentName.isNotBlank() && !matchesSuggestion))
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceVariant.copy(alpha = if (dark) 0.42f else 0.48f),
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(Modifier.fillMaxWidth()) {
            suggestions.forEachIndexed { index, suggestion ->
                if (index > 0) IosFormDivider(12.dp)
                val selected = !customSelected && currentName.trim().equals(suggestion.place.title, ignoreCase = true)
                val badgeAccent = when (suggestion.source) {
                    StopSuggestionSource.Favorite, StopSuggestionSource.ExactDb ->
                        if (dark) iOSGreen else Color(0xFF1F7A24)
                    StopSuggestionSource.UrlLabel -> colors.primary
                    StopSuggestionSource.Nearby ->
                        if (dark) Color(0xFFFFB340) else Color(0xFFB25E00)
                }
                val badgeBg = when (suggestion.source) {
                    StopSuggestionSource.Favorite, StopSuggestionSource.ExactDb ->
                        iOSGreen.copy(alpha = if (dark) 0.16f else 0.12f)
                    StopSuggestionSource.UrlLabel ->
                        colors.primary.copy(alpha = 0.12f)
                    StopSuggestionSource.Nearby ->
                        iOSOrange.copy(alpha = if (dark) 0.18f else 0.12f)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(enabled = enabled) {
                            customSelected = false
                            onPick(suggestion)
                        }
                        .padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = {
                            customSelected = false
                            onPick(suggestion)
                        },
                        enabled = enabled
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = suggestion.place.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = if (suggestion.isExact) {
                            suggestion.place.subtitle.takeIf { it.isNotBlank() }
                        } else {
                            "Approximate match · verify before using"
                        }
                        if (meta != null) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 11.sp,
                                color = if (suggestion.isExact) colors.onSurfaceVariant else badgeAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        shape = RoutePillShape,
                        color = badgeBg
                    ) {
                        Text(
                            text = suggestion.badge,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeAccent,
                            maxLines = 1
                        )
                    }
                }
            }

            if (suggestions.isNotEmpty()) IosFormDivider(12.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(enabled = enabled) { customSelected = true }
                    .padding(start = 6.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                RadioButton(
                    selected = customSelected || !matchesSuggestion && currentName.isNotBlank(),
                    onClick = { customSelected = true },
                    enabled = enabled
                )
                Text(
                    text = "Custom name",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
            }
            if (customSelected || (!matchesSuggestion && currentName.isNotBlank())) {
                OutlinedTextField(
                    value = currentName,
                    onValueChange = { onCustomNameChange(it.take(120)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    enabled = enabled,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    label = { Text("Name") }
                )
            }
        }
    }
}
