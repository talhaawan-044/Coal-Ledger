package com.example.awancoalledger.ui.screens

import com.example.awancoalledger.data.FuelEntry
import org.junit.Assert.*
import org.junit.Test

class FuelReceiptTest {
    @Test fun totalFirstUsesLastPriceUntilTheDriverEntersLiters() {
        val receipt = FuelReceipt.initial(null, 260.0).edit(ReceiptField.AMOUNT, "15600")
        assertTrue(receipt.lastPrice)
        assertEquals(ReceiptField.LITERS, receipt.calculated)
        assertEquals("60", receipt.liters)
        val measured = receipt.edit(ReceiptField.LITERS, "65")
        assertFalse(measured.lastPrice)
        assertEquals(ReceiptField.PRICE, measured.calculated)
        assertEquals("240", measured.price)
        assertEquals("15600", measured.amount)
    }

    @Test fun litersFirstKeepsVolumeWhenCorrectingLastPrice() {
        val receipt = FuelReceipt.initial(null, 260.0).edit(ReceiptField.LITERS, "60.5")
        assertEquals(ReceiptField.AMOUNT, receipt.calculated)
        assertEquals("15730", receipt.amount)
        val corrected = receipt.edit(ReceiptField.PRICE, "260.5")
        assertEquals("15760.25", corrected.amount)
        assertEquals("60.5", corrected.liters)
        assertFalse(corrected.lastPrice)
    }

    @Test fun clearingAnInputRemovesOnlyTheCalculatedValue() {
        val receipt = FuelReceipt().edit(ReceiptField.AMOUNT, "5000").edit(ReceiptField.LITERS, "20")
        assertEquals("250", receipt.price)
        val cleared = receipt.edit(ReceiptField.LITERS, "")
        assertEquals("5000", cleared.amount)
        assertEquals("", cleared.price)
        assertNull(cleared.calculated)
    }

    @Test fun invalidPriceCannotLeaveStaleCalculatedLiters() {
        val receipt = FuelReceipt.initial(null, 250.0).edit(ReceiptField.AMOUNT, "5000")
        assertEquals("", receipt.edit(ReceiptField.PRICE, "0").liters)
        assertEquals("25", receipt.edit(ReceiptField.PRICE, "200").liters)
    }

    @Test fun editingUsesStoredReceiptWithoutRoundingItsInputs() {
        val entry = FuelEntry(mileage = 1000.0, liters = 21.567, amount = 5465.0)
        val receipt = FuelReceipt.initial(entry, 260.0)
        assertEquals("21.567", receipt.liters)
        assertEquals("5465", receipt.amount)
        assertEquals(ReceiptField.PRICE, receipt.calculated)
        assertFalse(receipt.lastPrice)
    }
}
