package com.example.awancoalledger.ui.screens

import com.example.awancoalledger.data.FuelEntry

internal enum class ReceiptField { AMOUNT, LITERS, PRICE }

/** Keep the two inputs the driver supplied intact, even when the result is rounded. */
internal data class FuelReceipt(
    val amount: String = "",
    val liters: String = "",
    val price: String = "",
    val calculated: ReceiptField? = null,
    val lastPrice: Boolean = false
) {
    companion object {
        fun initial(entry: FuelEntry?, lastFuelPrice: Double?): FuelReceipt {
            if (entry == null) {
                val price = lastFuelPrice?.takeIf { it > 0 }?.let { formatRoundedNumber(it) }.orEmpty()
                return FuelReceipt(price = price, lastPrice = price.isNotBlank())
            }
            val hasPrice = entry.liters > 0 && entry.amount > 0
            return FuelReceipt(
                amount = formatEditableNumber(entry.amount),
                liters = formatEditableNumber(entry.liters),
                price = if (hasPrice) formatRoundedNumber(entry.amount / entry.liters) else "",
                calculated = if (hasPrice) ReceiptField.PRICE else null
            )
        }
    }

    fun edit(field: ReceiptField, text: String): FuelReceipt {
        val edited = withValue(field, text).copy(calculated = null)
        val amountValue = parseFlexibleNumber(edited.amount)?.takeIf { it > 0 }
        val volume = parseFlexibleNumber(edited.liters)?.takeIf { it > 0 }
        val rate = parseFlexibleNumber(edited.price)?.takeIf { it > 0 }
        if ((parseFlexibleNumber(text) ?: 0.0) <= 0) {
            return if (calculated != null && calculated != field) edited.withValue(calculated, "") else edited
        }
        val result = when (field) {
            ReceiptField.AMOUNT ->
                if (edited.liters.isBlank() || calculated == ReceiptField.LITERS) ReceiptField.LITERS
                else ReceiptField.PRICE
            ReceiptField.LITERS ->
                if (edited.amount.isBlank() || calculated == ReceiptField.AMOUNT) ReceiptField.AMOUNT
                else ReceiptField.PRICE
            ReceiptField.PRICE ->
                if (edited.liters.isBlank() || calculated == ReceiptField.LITERS) ReceiptField.LITERS
                else ReceiptField.AMOUNT
        }
        val value = when (result) {
            ReceiptField.AMOUNT -> (volume ?: return edited) * (rate ?: return edited)
            ReceiptField.LITERS -> (amountValue ?: return edited) / (rate ?: return edited)
            ReceiptField.PRICE -> (amountValue ?: return edited) / (volume ?: return edited)
        }
        return edited.withValue(result, formatRoundedNumber(value)).copy(calculated = result)
    }

    private fun withValue(field: ReceiptField, text: String) = when (field) {
        ReceiptField.AMOUNT -> copy(amount = text)
        ReceiptField.LITERS -> copy(liters = text)
        ReceiptField.PRICE -> copy(price = text, lastPrice = false)
    }
}
