package com.example.awancoalledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.awancoalledger.ui.theme.iOSGreen
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal enum class RouteLinkState { Empty, Ready, Warning, Error }

internal data class RouteLinkValidation(val state: RouteLinkState, val message: String)

private val INSECURE_MAPS_LINK_REGEX = Regex(
    """http://(?:(?:www\.|maps\.)?google\.[a-z.]+/maps|maps\.app\.goo\.gl|goo\.gl/maps)""",
    RegexOption.IGNORE_CASE
)

internal fun validateRouteLinkInput(raw: String): RouteLinkValidation {
    if (raw.isBlank()) {
        return RouteLinkValidation(RouteLinkState.Empty, "")
    }
    if (raw.length > 16384) {
        return RouteLinkValidation(RouteLinkState.Warning, "Link too long. Share a shorter Google Maps link.")
    }
    val trimmed = raw.trim()
    if (INSECURE_MAPS_LINK_REGEX.containsMatchIn(trimmed) &&
        shortMapsLink(trimmed) == null &&
        findAnyMapsUrl(trimmed)?.startsWith("https://", ignoreCase = true) != true
    ) {
        return RouteLinkValidation(RouteLinkState.Warning, "Use an https:// Google Maps directions link.")
    }
    val directUrl = findAnyMapsUrl(trimmed)?.toHttpUrlOrNull()
    val directions = directUrl?.let(::parseDirections)
    if (directions != null) {
        return if (directions.error != null) {
            RouteLinkValidation(RouteLinkState.Error, directions.error)
        } else {
            val count = directions.stops.size
            RouteLinkValidation(RouteLinkState.Ready, "$count stops detected — tap Review stops to continue.")
        }
    }
    if (shortMapsLink(trimmed) != null) {
        return RouteLinkValidation(
            RouteLinkState.Ready,
            "Short link ready — will expand online when you tap Review stops."
        )
    }
    if (directUrl != null || trimmed.startsWith("geo:", ignoreCase = true)) {
        return RouteLinkValidation(
            RouteLinkState.Warning,
            "This looks like a single place. Share directions with at least two stops."
        )
    }
    return RouteLinkValidation(
        RouteLinkState.Warning,
        "Paste a Google Maps directions link (e.g. /maps/dir/..., maps.app.goo.gl/..., or ?api=1&origin=...)."
    )
}

internal fun routeDraftSubtitle(draft: ImportDraft): String {
    val vehicleLabel = draft.vehicle.lowercase().replaceFirstChar { it.uppercase() }
    if (draft.stops.isEmpty()) {
        return "$vehicleLabel · Tap Review to expand link"
    }
    val tripType = if (draft.turn != null) "Round trip" else "One-way"
    val stopCount = "${draft.stops.size} ${if (draft.stops.size == 1) "stop" else "stops"}"
    val status = if (draft.estimate != null) "Ready to review" else "Waiting for calculation"
    return listOf(vehicleLabel, tripType, stopCount, status).joinToString(" · ")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RoutePasteSection(
    link: String,
    enabled: Boolean,
    onLinkChange: (String) -> Unit,
    onClipboardMessage: (RouteStatusNotice) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val validation = remember(link) { validateRouteLinkInput(link) }

    Surface(shape = RouteCardShape, color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IosIconBadge(Icons.Outlined.Link, colors.primary)
                Column(Modifier.weight(1f)) {
                    Text(
                        "Google Maps Link",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Directions with 2 or more stops",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val clip = clipboard.getText()?.text?.trim().orEmpty()
                        if (clip.isBlank()) {
                            onClipboardMessage(
                                RouteStatusNotice(
                                    "Clipboard is empty. Copy a Google Maps directions link first.",
                                    RouteStatusTone.Info
                                )
                            )
                        } else {
                            onLinkChange(clip.take(16385))
                        }
                    },
                    enabled = enabled,
                    shape = RoutePillShape,
                    color = colors.primary.copy(alpha = 0.12f),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Outlined.ContentPaste,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            "Paste",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary
                        )
                    }
                }
            }

            OutlinedTextField(
                value = link,
                onValueChange = { onLinkChange(it.take(16385)) },
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
                isError = validation.state == RouteLinkState.Error,
                label = { Text("Paste Google Maps directions") },
                placeholder = { Text("https://maps.app.goo.gl/...") },
                maxLines = 4,
                shape = RoundedCornerShape(14.dp)
            )

            when (validation.state) {
                RouteLinkState.Ready -> {
                    val greenAccent = if (dark) iOSGreen else androidx.compose.ui.graphics.Color(0xFF1F7A24)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(greenAccent.copy(alpha = if (dark) 0.16f else 0.10f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.CheckCircle, null, tint = greenAccent, modifier = Modifier.size(16.dp))
                        Text(
                            validation.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = greenAccent,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                RouteLinkState.Warning -> RouteStatusBanner(validation.message, RouteStatusTone.Warning)
                RouteLinkState.Error -> RouteStatusBanner(validation.message, RouteStatusTone.Error)
                RouteLinkState.Empty -> Unit
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Supported formats",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("/maps/dir/...", "maps.app.goo.gl/...", "?api=1&origin=...").forEach { pattern ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.surfaceVariant.copy(alpha = if (dark) 0.65f else 0.7f),
                            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = pattern,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RoutePendingImportsSection(
    drafts: List<ImportDraft>,
    enabled: Boolean,
    onReview: (ImportDraft) -> Unit,
    onDelete: (ImportDraft) -> Unit
) {
    if (drafts.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    RouteSectionHeader(if (drafts.size == 1) "Pending Imports" else "Pending Imports · ${drafts.size}")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        drafts.forEach { saved ->
            val title = saved.stops
                .joinToString(" → ") { it.name.ifBlank { it.coordinates } }
                .ifBlank { "Unresolved Google Maps link" }
            val subtitle = remember(saved.stops, saved.turn, saved.vehicle, saved.estimate) {
                routeDraftSubtitle(saved)
            }
            Surface(shape = RouteCardShape, color = colors.surface) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IosIconBadge(Icons.Outlined.Route, colors.primary)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                    IosFormDivider(0.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDelete(saved)
                            },
                            enabled = enabled,
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Delete", fontWeight = FontWeight.Medium)
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onReview(saved)
                            },
                            enabled = enabled,
                            shape = RoutePillShape,
                            color = colors.primary.copy(alpha = 0.12f),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "Review",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
