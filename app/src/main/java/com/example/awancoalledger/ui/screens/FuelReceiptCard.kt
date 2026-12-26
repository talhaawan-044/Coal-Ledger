package com.example.awancoalledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.awancoalledger.R

@Composable
internal fun FuelReceiptCard(
    receipt: FuelReceipt,
    onChange: (FuelReceipt) -> Unit,
    invalidAmount: Boolean,
    invalidLiters: Boolean,
    totalFocus: FocusRequester,
    litersFocus: FocusRequester,
    compact: Boolean,
    odometerFocus: FocusRequester
) {
    val colors = MaterialTheme.colorScheme
    val priceFocus = remember { FocusRequester() }
    Surface(shape = RoundedCornerShape(24.dp), color = colors.surface) {
        Column {
            ReceiptInput(
                label = "Total paid", value = receipt.amount,
                modifier = Modifier.focusRequester(totalFocus), compact = compact,
                calculated = receipt.calculated == ReceiptField.AMOUNT,
                invalid = invalidAmount, large = true,
                onNext = {
                    if (receipt.liters.isBlank()) litersFocus.requestFocus() else odometerFocus.requestFocus()
                },
                onChange = { onChange(receipt.edit(ReceiptField.AMOUNT, it)) }
            )
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val stacked = maxWidth < 270.dp * LocalDensity.current.fontScale
                @Composable fun Liters(modifier: Modifier) {
                    ReceiptInput(
                        label = "Liters", value = receipt.liters, compact = compact,
                        modifier = modifier.focusRequester(litersFocus),
                        calculated = receipt.calculated == ReceiptField.LITERS,
                        invalid = invalidLiters,
                        onNext = {
                            if (receipt.amount.isBlank()) priceFocus.requestFocus() else odometerFocus.requestFocus()
                        },
                        onChange = { onChange(receipt.edit(ReceiptField.LITERS, it)) }
                    )
                }
                @Composable fun Price(modifier: Modifier) {
                    ReceiptInput(
                        label = "Price / L", value = receipt.price, compact = compact,
                        modifier = modifier.focusRequester(priceFocus),
                        calculated = receipt.calculated == ReceiptField.PRICE,
                        lastPrice = receipt.lastPrice,
                        onNext = {
                            if (receipt.liters.isBlank()) litersFocus.requestFocus() else odometerFocus.requestFocus()
                        },
                        onChange = { onChange(receipt.edit(ReceiptField.PRICE, it)) }
                    )
                }
                if (stacked) {
                    Column {
                        Liters(Modifier.fillMaxWidth())
                        IosFormDivider(18.dp)
                        Price(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        Liters(Modifier.weight(1f))
                        VerticalDivider(
                            Modifier.fillMaxHeight().padding(vertical = 14.dp),
                            thickness = 1.dp, color = colors.outline.copy(alpha = 0.55f)
                        )
                        Price(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptInput(
    label: String,
    value: String,
    calculated: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    lastPrice: Boolean = false,
    invalid: Boolean = false,
    onNext: () -> Unit,
    onChange: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val accent = when {
        invalid -> colors.error
        focused -> colors.primary
        else -> colors.onSurface.copy(alpha = 0.68f)
    }
    val textStyle = TextStyle(
        fontSize = when {
            large && value.length <= 8 -> 36.sp
            large -> 26.sp
            value.length > 7 -> 18.sp
            else -> 23.sp
        },
        fontWeight = if (large) FontWeight.Bold else FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
        color = if (invalid) colors.error else colors.onSurface
    )
    val showPump = large && value.length <= (if (compact) 5 else 6) && LocalDensity.current.fontScale <= 1.15f
    val verticalPadding = (if (large) 16.dp else 12.dp) - if (compact) 4.dp else 0.dp
    BasicTextField(
        value = value,
        onValueChange = {
            val clean = sanitizeDecimalInput(it).take(14)
            if (clean != value) onChange(clean)
        },
        singleLine = true,
        textStyle = textStyle,
        visualTransformation = remember { DecimalThousandsVisualTransformation() },
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { onNext() }),
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .semantics {
                contentDescription = label
                if (invalid) error("Check $label")
                if (calculated) stateDescription = "Calculated"
                if (lastPrice) stateDescription = "Last fuel price"
            }
            .background(colors.primary.copy(alpha = when {
                focused -> 0.14f
                large -> 0.085f
                else -> 0f
            })),
        decorationBox = { input ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = verticalPadding),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = accent)
                        if (calculated || lastPrice) {
                            Text(
                                if (calculated) "Auto" else "Last",
                                modifier = Modifier.padding(start = 6.dp)
                                    .background(colors.primary.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primary, fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (large) {
                            Text("Rs.", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = accent)
                            Spacer(Modifier.width(7.dp))
                        }
                        Box(Modifier.weight(1f).heightIn(min = if (large) 43.dp else 28.dp),
                            contentAlignment = Alignment.CenterStart) {
                            if (value.isEmpty()) Text(
                                if (large) "0" else "0.00",
                                style = textStyle, color = colors.onSurface.copy(alpha = 0.36f)
                            )
                            input()
                        }
                    }
                }
                if (showPump) {
                    Icon(painterResource(R.drawable.ic_receipt_pump), null, Modifier.width(84.dp), tint = colors.primary)
                }
            }
        }
    )
}

@Composable
internal fun OdometerInput(
    focusRequester: FocusRequester,
    value: String,
    onChange: (String) -> Unit,
    invalid: Boolean,
    optional: Boolean,
    subtitle: String?
) {
    val colors = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val foreground = if (invalid) colors.error else colors.onSurface
    BasicTextField(
        modifier = Modifier.fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused }
            .background(colors.primary.copy(alpha = if (focused) 0.08f else 0f))
            .semantics {
                contentDescription = "Odometer"
                if (invalid) error("Enter a valid reading")
            },
        value = value,
        onValueChange = { raw ->
            val clean = sanitizeDecimalInput(raw).take(14)
            if (clean != value) onChange(clean)
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        textStyle = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End, fontFeatureSettings = "tnum", color = foreground),
        visualTransformation = remember { DecimalThousandsVisualTransformation() },
        cursorBrush = SolidColor(colors.primary),
        decorationBox = { input ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IosIconBadge(Icons.Outlined.Speed, colors.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Odometer", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = foreground)
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                            if (value.isEmpty()) Text(if (optional) "Optional" else "0",
                                color = colors.onSurfaceVariant, fontSize = 17.sp)
                            input()
                        }
                        Text(" km", color = colors.onSurfaceVariant, fontSize = 14.sp)
                    }
                    val detail = if (invalid) "Enter a valid reading" else subtitle
                    if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall,
                        color = if (invalid) colors.error else colors.onSurfaceVariant)
                }
            }
        }
    )
}
