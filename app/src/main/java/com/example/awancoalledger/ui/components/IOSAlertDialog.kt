package com.example.awancoalledger.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.example.awancoalledger.ui.components.backdrop.backdrops.SnapshotBackdrop

private const val ALERT_FROST_ALPHA_DARK = 0.80f
private const val ALERT_FROST_ALPHA_LIGHT = 0.72f

@Composable
internal fun Modifier.alertGlass(shape: RoundedCornerShape): Modifier {
    val glassOn = LocalLiquidGlassEnabled.current
    val colors = iosMenuColors()
    val backdrop = LocalMenuBackdrop.current ?: LocalAppBackdrop.current
    val stillMissing = backdrop is SnapshotBackdrop && !backdrop.hasStill
    val useBackdrop = isGlassSupported() && glassOn && !stillMissing
    val surface = if (useBackdrop) {
        menuBackdropFrost(
            backdrop = backdrop,
            shape = shape,
            fill = colors.fill.copy(alpha = if (colors.dark) ALERT_FROST_ALPHA_DARK else ALERT_FROST_ALPHA_LIGHT),
        )
    } else {
        background(colors.fill, shape)
    }
    return surface
        .liquidGlassRim(shape)
        .border(0.5.dp, colors.rim, shape)
        .touchGlow()
}

@Composable
fun IOSAlertDialog(
    title: String,
    message: String? = null,
    onDismissRequest: () -> Unit,
    content: @Composable (() -> Unit)? = null,
    buttons: @Composable RowScope.() -> Unit
) {
    val motion = rememberMacOSPopupState(onClosed = onDismissRequest)
    val shape = remember { RoundedCornerShape(ALERT_CORNER) }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val scrimColor = Color.Black.copy(alpha = if (dark) 0.42f else 0.24f)

    Dialog(
        onDismissRequest = motion::requestClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }
        BackHandler { motion.requestClose() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .macOSPopupScrim(motion, scrimColor)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = motion::requestClose
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(292.dp)
                    .macOSPopupMotion(motion, ALERT_CORNER)
                    .jellyPopIn(animateIn = false)
                    .shadow(22.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.28f), spotColor = Color.Black.copy(alpha = 0.28f))
                    .clip(shape)
                    .alertGlass(shape)
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = {}
                    )
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .macOSPopupContent(motion)
                        .padding(top = 20.dp)
                ) {
                    Text(
                        text = title,
                        color = iosMenuColors().label,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )

                    if (message != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = message,
                            color = iosMenuColors().secondaryLabel,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                    if (content != null) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            content()
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    HorizontalDivider(color = iosMenuColors().separator, thickness = 0.5.dp)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        buttons()
                    }
                }
            }
        }
    }
}

@Composable
fun RowScope.IOSDialogButton(
    text: String,
    onClick: () -> Unit,
    color: Color = MaterialTheme.colorScheme.primary,
    fontWeight: FontWeight = FontWeight.Normal,
    isLast: Boolean = false
) {
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 17.sp,
            fontWeight = fontWeight
        )
    }

    if (!isLast) {
        VerticalDivider(
            color = iosMenuColors().separator,
            modifier = Modifier.fillMaxHeight(),
            thickness = 0.5.dp
        )
    }
}
