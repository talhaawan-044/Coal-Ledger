package com.example.awancoalledger.utils

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import com.example.awancoalledger.data.TripCosts
import org.junit.Assert.*
import org.junit.Test

class VehiclePdfTest {
    @Test fun mixedTripRowsProduceReadableMultiplePages() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val rows = List(100) { index ->
            VehicleReportRow(0L, "Truck", "TEST", "Fuel", 1000.0, null, null, 250.0,
                "Islamabad", "Lahore", 375.0, "Test", note = "Long note ".repeat(50),
                costs = if (index % 2 == 0) TripCosts(250.0, true, revenue = 500.0) else null)
        }
        val file = VehicleExportUtils.writeVehiclePdf(context, "Test-${java.util.UUID.randomUUID()}", "Year", rows)
        try {
            PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
                assertTrue(pdf.pageCount > 1)
                repeat(pdf.pageCount) { i ->
                    pdf.openPage(i).use { page -> assertTrue(page.width > 0 && page.height > 0) }
                }
            }
        } finally {
            file.delete()
        }
    }
}
