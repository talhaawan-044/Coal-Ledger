package com.example.awancoalledger.utils

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.awancoalledger.data.FuelEntry
import com.example.awancoalledger.data.TripCosts
import com.example.awancoalledger.data.MaintenanceEntry
import com.example.awancoalledger.data.Vehicle
import com.example.awancoalledger.data.countsAsFullTank
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class VehicleReportRow(
    val date: Long,
    val vehicleName: String,
    val plateNumber: String,
    val entryType: String,
    val odometerKm: Double,
    val liters: Double?,
    val isFullTank: Boolean?,
    val amount: Double,
    val tripFrom: String?,
    val tripTo: String?,
    val tripKm: Double?,
    val details: String,
    val note: String? = null,
    val tripVia: String? = null,
    val vehicleId: Int = 0,
    val isRoundTrip: Boolean = false,
    val costs: TripCosts? = null
)

object VehicleExportUtils {

    internal fun csvEscape(raw: String): String {
        val cleaned = raw.replace("\r", " ").replace("\n", " ")
        val neutralized = if (cleaned.isNotEmpty() && cleaned[0] in charArrayOf('=', '+', '-', '@', '\t')) {
            "'$cleaned"
        } else {
            cleaned
        }
        return if (neutralized.contains(',') || neutralized.contains('"') || neutralized.contains('\t')) {
            "\"${neutralized.replace("\"", "\"\"")}\""
        } else {
            neutralized
        }
    }

    internal fun trimToWidth(text: String, paint: Paint, maxWidth: Float): String {
        if (text.isEmpty() || paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        var end = text.length
        while (end > 0) {
            if (Character.isLowSurrogate(text[end - 1]) && end >= 2) {
                end -= 2
            } else {
                end -= 1
            }
            val candidate = text.substring(0, end) + ellipsis
            if (paint.measureText(candidate) <= maxWidth) return candidate
        }
        return ellipsis
    }

    fun buildRows(
        vehiclesById: Map<Int, Vehicle>,
        fuelEntries: List<FuelEntry>,
        maintenanceEntries: List<MaintenanceEntry>,
        categoryLabel: (String) -> String
    ): List<VehicleReportRow> {
        val fuelRows = fuelEntries.map { f ->
            val v = vehiclesById[f.vehicleId]
            VehicleReportRow(
                date = f.date,
                vehicleName = v?.name.orEmpty(),
                plateNumber = v?.plateNumber.orEmpty(),
                entryType = "Fuel",
                odometerKm = f.mileage,
                liters = f.liters,
                isFullTank = f.countsAsFullTank(),
                amount = f.amount,
                tripFrom = f.trip?.tripFrom,
                tripTo = f.trip?.tripTo,
                tripKm = f.trip?.tripKm,
                details = if (f.countsAsFullTank()) "Full tank" else "Partial fill",
                note = f.note?.trim()?.takeIf { it.isNotEmpty() },
                tripVia = f.trip?.tripVia?.trim()?.takeIf { it.isNotEmpty() },
                vehicleId = f.vehicleId,
                isRoundTrip = f.trip?.isRoundTrip == true,
                costs = f.trip?.tripCosts
            )
        }
        val maintRows = maintenanceEntries.map { m ->
            val v = vehiclesById[m.vehicleId]
            VehicleReportRow(
                date = m.date,
                vehicleName = v?.name.orEmpty(),
                plateNumber = v?.plateNumber.orEmpty(),
                entryType = categoryLabel(m.type),
                odometerKm = m.mileage,
                liters = null,
                isFullTank = null,
                amount = m.cost,
                tripFrom = null,
                tripTo = null,
                tripKm = null,
                details = m.description,
                note = m.note?.trim()?.takeIf { it.isNotEmpty() },
                vehicleId = m.vehicleId
            )
        }
        return (fuelRows + maintRows).sortedByDescending { it.date }
    }

    fun shareVehicleCsv(
        context: Context,
        reportLabel: String,
        periodLabel: String,
        rows: List<VehicleReportRow>
    ) {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val safeName = reportLabel.trim()
            .replace(Regex("[^A-Za-z0-9]+"), "_")
            .trim('_')
            .ifEmpty { "Vehicle" }
        val fileName = "${safeName}_report_${dateFormat.format(Date())}.csv"
        val file = File(context.cacheDir, fileName)

        file.writeText(buildVehicleCsv(reportLabel, periodLabel, rows))
        shareReportFile(context, file, "text/csv", "$reportLabel ($periodLabel)")
    }

    internal fun buildVehicleCsv(reportLabel: String, periodLabel: String, rows: List<VehicleReportRow>): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("Report,${csvEscape(reportLabel)},Period,${csvEscape(periodLabel)}")
        sb.appendLine("Date,Vehicle,Plate,Type,Odometer (km),Liters,Full Tank,Amount (Rs.),Trip From,Trip To,Trip Via,Trip Type,Trip Distance (km),Details,Note,Trip fuel,Estimated fuel,Tolls,Driver,Loading and unloading,Other fees,Transport total,Tonnes,Cost per tonne,Freight revenue,Profit,Margin (%)")
        rows.forEach { row ->
            val dateStr = dateFormat.format(Date(row.date))
            val litersStr = row.liters?.let { String.format(Locale.US, "%.2f", it) }.orEmpty()
            val fullStr = row.isFullTank?.let { if (it) "Yes" else "No" }.orEmpty()
            val hasTrip = !row.tripFrom.isNullOrBlank() && !row.tripTo.isNullOrBlank()
            val tripTypeStr = if (hasTrip) { if (row.isRoundTrip) "Round trip" else "One-way" } else ""
            val tripKmStr = row.tripKm?.let { String.format(Locale.US, "%.2f", it) }.orEmpty()
            val c = row.costs
            fun number(value: Double?) = value?.let { String.format(Locale.US, "%.2f", it) }.orEmpty()
            val line = listOf(
                dateStr,
                csvEscape(row.vehicleName),
                csvEscape(row.plateNumber),
                csvEscape(row.entryType),
                String.format(Locale.US, "%.0f", row.odometerKm),
                litersStr,
                fullStr,
                String.format(Locale.US, "%.2f", row.amount),
                csvEscape(row.tripFrom.orEmpty()),
                csvEscape(row.tripTo.orEmpty()),
                csvEscape(row.tripVia.orEmpty()),
                tripTypeStr,
                tripKmStr,
                csvEscape(row.details),
                csvEscape(row.note.orEmpty()),
                number(c?.fuel),
                c?.let { if (it.estimatedFuel) "Yes" else "No" }.orEmpty(),
                number(c?.tolls), number(c?.driver), number(c?.handling), number(c?.other),
                number(c?.total), number(c?.tonnes), number(c?.costPerTonne),
                number(c?.revenue), number(c?.profit), number(c?.margin)
            ).joinToString(",")
            sb.appendLine(line)
        }

        val totalAmount = rows.sumOf { BigDecimal.valueOf(it.amount) }
        val totalLiters = rows.sumOf { BigDecimal.valueOf(it.liters ?: 0.0) }
        sb.appendLine()
        sb.appendLine(",,,,Total,${String.format(Locale.US, "%.2f", totalLiters)},,${String.format(Locale.US, "%.2f", totalAmount)},,,,,,," + ",".repeat(12))

        return sb.toString()
    }

    fun shareVehiclePdf(
        context: Context,
        reportLabel: String,
        periodLabel: String,
        rows: List<VehicleReportRow>
    ) {
        val file = writeVehiclePdf(context, reportLabel, periodLabel, rows)
        shareReportFile(context, file, "application/pdf", "$reportLabel ($periodLabel)")
    }

    internal fun writeVehiclePdf(
        context: Context, reportLabel: String, periodLabel: String, rows: List<VehicleReportRow>
    ): File {
        val pdfDocument = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 28f
        val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        val fileDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        val colorNavy = 0xFF152A43.toInt()
        val colorSlate900 = 0xFF0F172A.toInt()
        val colorSlate600 = 0xFF475569.toInt()
        val colorSlate400 = 0xFF94A3B8.toInt()
        val colorSlate100 = 0xFFF1F5F9.toInt()
        val colorBlue = 0xFF007AFF.toInt()
        val colorOrange = 0xFFFF9500.toInt()
        val colorBorder = 0xFFE2E8F0.toInt()

        val totalFuel = rows.filter { it.entryType == "Fuel" }.sumOf { BigDecimal.valueOf(it.amount) }
        val totalMaint = rows.filter { it.entryType != "Fuel" }.sumOf { BigDecimal.valueOf(it.amount) }
        val totalAmount = totalFuel + totalMaint
        val totalLiters = rows.sumOf { BigDecimal.valueOf(it.liters ?: 0.0) }

        val paint = Paint().apply { isAntiAlias = true }
        var pageNum = 1
        var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        fun drawHeader(isFirstPage: Boolean): Float {
            val headerHeight = if (isFirstPage) 104f else 62f
            paint.color = colorNavy
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), headerHeight, paint)

            val generatedText = "Generated ${dateFormat.format(Date())}"
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            paint.textSize = 9.5f
            val dateWidth = paint.measureText(generatedText)
            val maxTitleWidth = pageWidth - margin * 2 - dateWidth - 16f

            paint.textAlign = Paint.Align.LEFT
            paint.color = Color.WHITE
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = if (isFirstPage) 20f else 14f
            canvas.drawText(trimToWidth(reportLabel, paint, maxTitleWidth), margin, if (isFirstPage) 42f else 36f, paint)

            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            paint.color = 0xFFCBD9EB.toInt()
            paint.textSize = 10f
            canvas.drawText(
                if (isFirstPage) "Vehicle Report · $periodLabel" else "$periodLabel · Page $pageNum",
                margin,
                if (isFirstPage) 62f else 50f,
                paint
            )

            paint.textAlign = Paint.Align.RIGHT
            paint.color = 0xFFCBD9EB.toInt()
            paint.textSize = 9.5f
            canvas.drawText(generatedText, pageWidth - margin, if (isFirstPage) 42f else 36f, paint)
            if (isFirstPage) {
                paint.color = Color.WHITE
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 15f
                canvas.drawText("Rs. %,.2f".format(totalAmount), pageWidth - margin, 66f, paint)
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                paint.color = 0xFFCBD9EB.toInt()
                paint.textSize = 9f
                canvas.drawText("${rows.size} entries", pageWidth - margin, 82f, paint)
            }

            var y = headerHeight + 18f
            if (isFirstPage) {
                val cardGap = 10f
                val cardWidth = (pageWidth - margin * 2 - cardGap * 2) / 3f
                val summaryItems = listOf(
                    Triple("FUEL", "Rs. %,.0f".format(totalFuel), colorBlue),
                    Triple("MAINTENANCE", "Rs. %,.0f".format(totalMaint), colorOrange),
                    Triple("TOTAL LITERS", "%,.1f L".format(totalLiters), colorNavy)
                )
                summaryItems.forEachIndexed { idx, (label, value, accent) ->
                    val left = margin + idx * (cardWidth + cardGap)
                    paint.color = colorSlate100
                    canvas.drawRoundRect(left, y, left + cardWidth, y + 48f, 10f, 10f, paint)
                    paint.color = accent
                    canvas.drawRoundRect(left, y + 10f, left + 3.5f, y + 38f, 2f, 2f, paint)
                    paint.textAlign = Paint.Align.LEFT
                    paint.textSize = 8.5f
                    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    paint.color = colorSlate400
                    canvas.drawText(label, left + 12f, y + 18f, paint)
                    paint.textSize = 13f
                    paint.color = colorSlate900
                    canvas.drawText(value, left + 12f, y + 36f, paint)
                }
                y += 66f
            }

            // Table header
            paint.color = colorSlate100
            canvas.drawRoundRect(margin, y, pageWidth - margin, y + 24f, 6f, 6f, paint)
            paint.textSize = 8.5f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.color = colorSlate600
            paint.textAlign = Paint.Align.LEFT
            canvas.drawText("DATE", margin + 8f, y + 15f, paint)
            canvas.drawText("TYPE / DETAILS", margin + 84f, y + 15f, paint)
            canvas.drawText("ODOMETER", margin + 350f, y + 15f, paint)
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText("AMOUNT (RS.)", pageWidth - margin - 8f, y + 15f, paint)
            return y + 32f
        }

        val safeName = reportLabel.trim()
            .replace(Regex("[^A-Za-z0-9]+"), "_")
            .trim('_')
            .ifEmpty { "Vehicle" }
        val file = File(context.cacheDir, "${safeName}_report_$fileDate.pdf")
        try {
            var y = drawHeader(isFirstPage = true)
            val multiVehicle = rows.map { it.vehicleId }.distinct().size > 1
            val detailsColWidth = (margin + 350f) - (margin + 84f) - 10f

            rows.forEach { row ->
                val subParts = mutableListOf<String>()
                if (multiVehicle && row.vehicleName.isNotBlank()) {
                    val vLabel = if (row.plateNumber.isNotBlank()) "${row.vehicleName} (${row.plateNumber})" else row.vehicleName
                    subParts.add(vLabel)
                }
                if (row.liters != null) subParts.add("%,.1f L".format(row.liters))
                if (!row.tripFrom.isNullOrBlank() && !row.tripTo.isNullOrBlank()) {
                    val viaSuffix = row.tripVia?.takeIf { it.isNotBlank() }?.let { " (via $it)" }.orEmpty()
                    val rtSuffix = if (row.isRoundTrip) " · round trip" else ""
                    val distSuffix = row.tripKm?.takeIf { it > 0 }?.let { " · %,.1f km".format(it) }.orEmpty()
                    subParts.add("${row.tripFrom} → ${row.tripTo}$viaSuffix$distSuffix$rtSuffix")
                }
                if (row.details.isNotBlank() && row.entryType != "Fuel") subParts.add(row.details)
                else if (row.entryType == "Fuel" && row.isFullTank == false) subParts.add("Partial fill")
                row.note?.let { subParts.add(it) }
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                paint.textSize = 8f
                val subLine = trimToWidth(subParts.joinToString(" · "), paint, detailsColWidth)
                val transportLine = row.costs?.let { c ->
                    val label = if (c.estimatedFuel) "Transport (est.)" else "Transport"
                    "$label Rs. %,.0f".format(c.total) +
                        (c.revenue?.let { " · Freight %,.0f".format(it) } ?: "") +
                        (c.profit?.let { " · Profit %,.0f".format(it) } ?: "")
                }
                val rowHeight = if (transportLine != null) 49f else if (subLine.isNotEmpty()) 36f else 24f

                if (y + rowHeight > pageHeight - 44f) {
                    paint.textAlign = Paint.Align.CENTER
                    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                    paint.textSize = 8.5f
                    paint.color = colorSlate400
                    canvas.drawText("Page $pageNum", pageWidth / 2f, pageHeight - 20f, paint)
                    pdfDocument.finishPage(page)

                    pageNum++
                    page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = drawHeader(isFirstPage = false)
                }

                paint.textAlign = Paint.Align.LEFT
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                paint.textSize = 9f
                paint.color = colorSlate600
                canvas.drawText(dateFormat.format(Date(row.date)), margin + 8f, y + 12f, paint)

                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 9.5f
                paint.color = colorSlate900
                canvas.drawText(trimToWidth(row.entryType, paint, detailsColWidth), margin + 84f, y + 12f, paint)

                if (subLine.isNotEmpty()) {
                    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                    paint.textSize = 8f
                    paint.color = colorSlate400
                    canvas.drawText(subLine, margin + 84f, y + 25f, paint)
                }

                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                if (transportLine != null) {
                    paint.textSize = 8f
                    paint.color = colorNavy
                    canvas.drawText(trimToWidth(transportLine, paint, detailsColWidth), margin + 84f, y + 38f, paint)
                }
                paint.textSize = 9f
                paint.color = colorSlate600
                canvas.drawText("%,.0f km".format(row.odometerKm), margin + 350f, y + 12f, paint)

                paint.textAlign = Paint.Align.RIGHT
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textSize = 9.5f
                paint.color = if (row.entryType == "Fuel") colorBlue else colorSlate900
                canvas.drawText("%,.2f".format(row.amount), pageWidth - margin - 8f, y + 12f, paint)

                paint.color = colorBorder
                canvas.drawLine(margin, y + rowHeight - 2f, pageWidth - margin, y + rowHeight - 2f, paint)
                y += rowHeight
            }

            paint.textAlign = Paint.Align.CENTER
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            paint.textSize = 8.5f
            paint.color = colorSlate400
            canvas.drawText("Page $pageNum", pageWidth / 2f, pageHeight - 20f, paint)
            pdfDocument.finishPage(page)

            FileOutputStream(file).use { pdfDocument.writeTo(it) }
        } finally {
            pdfDocument.close()
        }

        return file
    }

    private fun shareReportFile(context: Context, file: File, mimeType: String, subject: String) {
        if (!file.exists()) return
        val authority = "${context.packageName}.provider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Vehicle Report"))
    }
}
