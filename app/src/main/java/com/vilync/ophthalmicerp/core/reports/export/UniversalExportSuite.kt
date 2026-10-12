package com.vilync.ophthalmicerp.core.reports.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.vilync.ophthalmicerp.core.reports.domain.ReportColumn
import com.vilync.ophthalmicerp.core.reports.domain.ReportRowData
import com.vilync.ophthalmicerp.core.reports.domain.ReportSchema
import com.vilync.ophthalmicerp.core.util.ShareUtils
import com.vilync.ophthalmicerp.data.database.DatabaseProvider
import com.vilync.ophthalmicerp.feature.companyprofile.data.CompanyProfileRepository
import com.vilync.ophthalmicerp.feature.master.party.data.PartyRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object UniversalExportSuite {

    private fun getExportFile(context: Context, fileName: String, extension: String): File {
        val exportDir = File(context.cacheDir, "exports")
        if (!exportDir.exists()) exportDir.mkdirs()
        return File(exportDir, "$fileName.$extension")
    }

    fun exportPdfAndShare(
        context: Context,
        schema: ReportSchema,
        rows: List<ReportRowData>,
        visibleColumnIds: Set<String>? = null,
        summaries: Map<String, String>? = null,
        filters: Map<String, Any?>? = null
    ): Result<Unit> = runCatching {
        val file = getExportFile(context, safeName(schema.title), "pdf")
        
        // Filter based on UI visibility if provided, else use schema default
        val visibleColumns = schema.columns.filter { col ->
            val isUiVisible = visibleColumnIds?.contains(col.id) ?: col.isVisible
            isUiVisible && when (col.id) {
                "cgst" -> rows.any { (it.values["cgst"] as? Double ?: 0.0) > 0.0 }
                "sgst" -> rows.any { (it.values["sgst"] as? Double ?: 0.0) > 0.0 }
                "igst" -> rows.any { (it.values["igst"] as? Double ?: 0.0) > 0.0 }
                else -> true
            }
        }

        writePdf(file, schema, rows, visibleColumns, summaries, filters, context)
        ShareUtils.shareFile(context, file, "application/pdf", "Share Report")
    }

    fun exportExcelAndShare(
        context: Context,
        schema: ReportSchema,
        rows: List<ReportRowData>,
        visibleColumnIds: Set<String>? = null,
        summaries: Map<String, String>? = null,
        filters: Map<String, Any?>? = null
    ): Result<Unit> = runCatching {
        val file = getExportFile(context, safeName(schema.title), "xls")
        
        val visibleColumns = schema.columns.filter { col ->
            val isUiVisible = visibleColumnIds?.contains(col.id) ?: col.isVisible
            isUiVisible && when (col.id) {
                "cgst" -> rows.any { (it.values["cgst"] as? Double ?: 0.0) > 0.0 }
                "sgst" -> rows.any { (it.values["sgst"] as? Double ?: 0.0) > 0.0 }
                "igst" -> rows.any { (it.values["igst"] as? Double ?: 0.0) > 0.0 }
                else -> true
            }
        }

        OutputStreamWriter(FileOutputStream(file), Charsets.UTF_8).use { w ->
            w.write("""<?xml version="1.0" encoding="UTF-8"?>""")
            w.write("""<?mso-application progid="Excel.Sheet"?>""")
            w.write("""<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet"><Worksheet ss:Name="Report"><Table>""")
            
            fun cell(v: String) {
                w.write("<Cell><Data ss:Type=\"String\">${xml(v)}</Data></Cell>")
            }

            // Headers
            w.write("<Row>")
            visibleColumns.forEach { cell(it.displayName) }
            w.write("</Row>")

            // Rows
            rows.forEach { r ->
                w.write("<Row>")
                visibleColumns.forEach { col ->
                    cell(r.values[col.id]?.toString() ?: "")
                }
                w.write("</Row>")
            }
            
            w.write("</Table></Worksheet></Workbook>")
        }
        ShareUtils.shareFile(context, file, "application/vnd.ms-excel", "Share Report Excel")
    }

    fun print(
        context: Context,
        schema: ReportSchema,
        rows: List<ReportRowData>,
        visibleColumnIds: Set<String>? = null,
        summaries: Map<String, String>? = null,
        filters: Map<String, Any?>? = null
    ): Result<Unit> = runCatching {
        val visibleColumns = schema.columns.filter { col ->
            val isUiVisible = visibleColumnIds?.contains(col.id) ?: col.isVisible
            isUiVisible && when (col.id) {
                "cgst" -> rows.any { (it.values["cgst"] as? Double ?: 0.0) > 0.0 }
                "sgst" -> rows.any { (it.values["sgst"] as? Double ?: 0.0) > 0.0 }
                "igst" -> rows.any { (it.values["igst"] as? Double ?: 0.0) > 0.0 }
                else -> true
            }
        }

        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        printManager.print(
            schema.title,
            ReportPrintAdapter(context, schema, rows, visibleColumns, summaries, filters),
            PrintAttributes.Builder().build()
        )
    }

    private fun writePdf(file: File, schema: ReportSchema, rows: List<ReportRowData>, visibleColumns: List<ReportColumn>, summaries: Map<String, String>? = null, filters: Map<String, Any?>? = null, context: Context? = null) {
        if (schema.id == "customer_ledger") {
            writeCustomerLedgerPdf(file, schema, rows, visibleColumns, summaries, filters, context)
            return
        }
        if (schema.id == "sales_transactions") {
            writeSalesTransactionReportPdf(file, schema, rows, visibleColumns, summaries, filters, context)
            return
        }

        val document = PdfDocument()

        
        // Decide orientation: Landscape if many columns
        val isLandscape = visibleColumns.size > 7
        val pageWidth = if (isLandscape) 842 else 595
        val pageHeight = if (isLandscape) 595 else 842
        val margin = 32f
        val contentWidth = pageWidth - (margin * 2)
        
        // Font scaling
        val baseFontSize = if (visibleColumns.size > 10) 7f else 8f
        
        val paint = Paint().apply { textSize = baseFontSize }
        val headerPaint = Paint().apply { textSize = baseFontSize; isFakeBoldText = true }
        val titlePaint = Paint().apply { textSize = 16f; isFakeBoldText = true }
        val linePaint = Paint().apply { strokeWidth = 0.5f }
        
        val totalWeight = visibleColumns.sumOf { it.weight.toDouble() }.toFloat()
        val colWidths = visibleColumns.map { (it.weight / totalWeight) * contentWidth }

        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var y = 45f

        fun drawHeaders() {
            page.canvas.drawText(schema.title, margin, y, titlePaint); y += 22f
            page.canvas.drawText(schema.subtitle, margin, y, paint); y += 18f
            
            var x = margin
            visibleColumns.forEachIndexed { index, col ->
                page.canvas.drawText(col.displayName, x, y, headerPaint)
                x += colWidths[index]
            }
            y += 8f
            page.canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 15f
        }

        drawHeaders()

        rows.forEach { r ->
            // Pre-calculate row height based on maximum number of lines in any cell
            val rowData = visibleColumns.map { col ->
                (r.values[col.id]?.toString() ?: "-").split("\n")
            }
            val maxLinesInRow = rowData.maxOf { it.size }.coerceAtLeast(1)
            val rowHeight = maxLinesInRow * 14f

            if (y + rowHeight > pageHeight - 40f) {
                document.finishPage(page)
                pageNumber++
                page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                y = 45f
                drawHeaders()
            }
            
            var x = margin
            visibleColumns.forEachIndexed { index, col ->
                val lines = rowData[index]
                val availableWidth = colWidths[index] - 5f // padding
                
                lines.forEachIndexed { lineIndex, line ->
                    val lineY = y + (lineIndex * 14f)
                    
                    // Smart truncation for each individual line
                    val truncatedText = if (paint.measureText(line) > availableWidth) {
                        val count = paint.breakText(line, true, availableWidth - paint.measureText("..."), null)
                        line.take(count) + "..."
                    } else {
                        line
                    }
                    
                    page.canvas.drawText(truncatedText, x, lineY, paint)
                }
                x += colWidths[index]
            }
            y += rowHeight
        }
        
        document.finishPage(page)
        FileOutputStream(file).use { output ->
            document.writeTo(output)
        }
        document.close()
    }

    private fun writeSalesTransactionReportPdf(
        file: File,
        schema: ReportSchema,
        rows: List<ReportRowData>,
        visibleColumns: List<ReportColumn>,
        summaries: Map<String, String>?,
        filters: Map<String, Any?>?,
        context: Context?
    ) {
        val company = context?.let {
            val database = DatabaseProvider.getDatabase(it)
            val companyRepo = CompanyProfileRepository(database.companyProfileDao())
            runBlocking { companyRepo.getCompanyProfile() }
        }
        val logoBitmap = if (context != null && company != null && company.logoUri.isNotBlank()) resolveBitmap(context, company.logoUri) else null

        val document = PdfDocument()
        val pageWidth = 842 // Landscape A4
        val pageHeight = 595
        val margin = 32f
        val contentWidth = pageWidth - (margin * 2)

        val titlePaint = Paint().apply { textSize = 16f; isFakeBoldText = true; color = 0xFF14233C.toInt() }
        val subtitlePaint = Paint().apply { textSize = 9.5f; color = 0xFF6D7480.toInt() }
        val headerPaint = Paint().apply { textSize = 8.5f; color = 0xFF20242C.toInt() }
        val headerBoldPaint = Paint().apply { textSize = 8.5f; isFakeBoldText = true; color = 0xFF14233C.toInt() }
        val cellPaint = Paint().apply { textSize = 8f; color = 0xFF252A33.toInt() }
        val cellBoldPaint = Paint().apply { textSize = 8f; isFakeBoldText = true; color = 0xFF14233C.toInt() }
        val linePaint = Paint().apply { strokeWidth = 0.5f; color = 0xFFD0D5DD.toInt() }
        val tableHeaderPaint = Paint().apply { textSize = 8f; isFakeBoldText = true; color = 0xFF14233C.toInt() }

        val totalWeight = visibleColumns.sumOf { it.weight.toDouble() }.toFloat()
        val colWidths = visibleColumns.map { (it.weight / totalWeight) * contentWidth }

        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var y = margin

        fun drawHeader(isFirstPage: Boolean) {
            var startY = margin
            
            // 1. Logo & Company Info (Left)
            val logoSize = 50f
            val textStartX = if (logoBitmap != null) margin + logoSize + 10f else margin
            if (logoBitmap != null) {
                val ratio = logoBitmap.width.toFloat() / logoBitmap.height.toFloat()
                val dw: Float; val dh: Float
                if (ratio > 1f) { dw = logoSize; dh = logoSize / ratio } else { dh = logoSize; dw = logoSize * ratio }
                page.canvas.drawBitmap(logoBitmap, null, RectF(margin, startY, margin + dw, startY + dh), null)
            }

            val compName = company?.legalName?.ifBlank { "ViLync Ophthalmic ERP" }.orEmpty()
            page.canvas.drawText(compName, textStartX, startY + 11f, headerBoldPaint.apply { textSize = 13f })
            headerBoldPaint.textSize = 8.5f

            val addr = listOfNotNull(company?.addressLine1, company?.city, company?.state, company?.pinCode).filter { it.isNotBlank() }.joinToString(", ")
            if (addr.isNotBlank()) {
                page.canvas.drawText(fitText(addr, 340f, headerPaint), textStartX, startY + 23f, headerPaint)
            }
            val contactInfo = listOfNotNull(company?.phone?.let { "Ph: $it" }, company?.email?.let { "Email: $it" }, company?.gstin?.let { "GSTIN: $it" }).joinToString(" | ")
            if (contactInfo.isNotBlank()) {
                page.canvas.drawText(fitText(contactInfo, 340f, headerPaint), textStartX, startY + 35f, headerPaint)
            }

            // Report Title (Right)
            page.canvas.drawText(schema.title, pageWidth - margin, startY + 12f, titlePaint.apply { textAlign = Paint.Align.RIGHT })
            page.canvas.drawText(schema.subtitle, pageWidth - margin, startY + 25f, subtitlePaint.apply { textAlign = Paint.Align.RIGHT })
            page.canvas.drawText("Page $pageNumber", pageWidth - margin, startY + 38f, subtitlePaint.apply { textAlign = Paint.Align.RIGHT })

            titlePaint.textAlign = Paint.Align.LEFT
            subtitlePaint.textAlign = Paint.Align.LEFT

            startY += 48f
            page.canvas.drawLine(margin, startY, pageWidth - margin, startY, linePaint)
            startY += 10f

            if (isFirstPage) {
                // Party & Period Info Box
                val customerFilter = filters?.get("customer")?.toString() ?: "0"
                val partyName = if (customerFilter == "0" || customerFilter.isBlank()) "All Customers" else {
                    val parts = customerFilter.split("|")
                    if (parts.size > 1) parts[1] else rows.firstOrNull()?.values?.get("customer")?.toString() ?: "Selected Customer"
                }
                val partyGstin = rows.firstOrNull()?.values?.get("customerGstin")?.toString()?.takeIf { it.isNotBlank() } ?: "-"

                val dateFrom = filters?.get("date_from")?.toString() ?: ""
                val dateTo = filters?.get("date_to")?.toString() ?: ""
                val periodText = if (dateFrom.isNotBlank() && dateTo.isNotBlank()) "$dateFrom to $dateTo" else "All Periods"
                val generatedOn = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.getDefault()).format(Date())

                page.canvas.drawText("Party Name:", margin, startY, headerBoldPaint)
                page.canvas.drawText(partyName, margin + 70f, startY, headerPaint)
                page.canvas.drawText("Report Period:", pageWidth - margin - 170f, startY, headerBoldPaint)
                page.canvas.drawText(periodText, pageWidth - margin - 90f, startY, headerPaint)
                startY += 13f

                page.canvas.drawText("Party GST No:", margin, startY, headerBoldPaint)
                page.canvas.drawText(partyGstin, margin + 70f, startY, headerPaint)
                page.canvas.drawText("Generated On:", pageWidth - margin - 170f, startY, headerBoldPaint)
                page.canvas.drawText(generatedOn, pageWidth - margin - 90f, startY, headerPaint)
                startY += 13f

                page.canvas.drawLine(margin, startY, pageWidth - margin, startY, linePaint)
                startY += 10f
            }

            // Table Headers
            var x = margin
            visibleColumns.forEachIndexed { index, col ->
                page.canvas.drawText(col.displayName, x, startY + 10f, tableHeaderPaint)
                x += colWidths[index]
            }
            startY += 13f
            page.canvas.drawLine(margin, startY, pageWidth - margin, startY, linePaint)
            y = startY + 8f
        }

        drawHeader(true)

        rows.forEach { r ->
            val rowData = visibleColumns.map { col ->
                (r.values[col.id]?.toString() ?: "-").split("\n")
            }
            val maxLines = rowData.maxOf { it.size }.coerceAtLeast(1)
            val rowHeight = maxLines * 11f + 4f

            if (y + rowHeight > pageHeight - 30f) {
                document.finishPage(page)
                pageNumber++
                page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                y = margin
                drawHeader(false)
            }

            var x = margin
            visibleColumns.forEachIndexed { index, col ->
                val lines = rowData[index]
                val availW = colWidths[index] - 4f
                val isBold = col.id == "invoiceNo"
                val pToUse = if (isBold) cellBoldPaint else cellPaint

                lines.forEachIndexed { lineIdx, line ->
                    val lineY = y + (lineIdx * 11f)
                    val truncated = if (pToUse.measureText(line) > availW) {
                        val cnt = pToUse.breakText(line, true, availW - pToUse.measureText("..."), null)
                        line.take(cnt) + "..."
                    } else {
                        line
                    }
                    page.canvas.drawText(truncated, x, lineY, pToUse)
                }
                x += colWidths[index]
            }
            y += rowHeight
        }

        if (summaries != null && summaries.isNotEmpty()) {
            // Product-wise Summary
            if (rows.isNotEmpty()) {
                val productMap = linkedMapOf<String, ProductSummary>()
                rows.forEach { r ->
                    val prod = r.values["product"]?.toString()?.trim()?.ifBlank { "Unknown Product" } ?: "Unknown Product"
                    val q = r.values["qty"]?.toString()?.toIntOrNull() ?: 1
                    val amt = r.values["amount"]?.toString()?.toDoubleOrNull() ?: 0.0
                    val summary = productMap.getOrPut(prod) { ProductSummary(prod, 0, 0.0) }
                    summary.qty += q
                    summary.totalAmount += amt
                }
                val productSummaries = productMap.values.toList()
                val grandTotalQty = productSummaries.sumOf { it.qty }
                val grandTotalAmount = productSummaries.sumOf { it.totalAmount }

                val totalSummaryHeight = 25f + (productSummaries.size + 2) * 16f + 25f

                if (y + totalSummaryHeight > pageHeight - 30f) {
                    document.finishPage(page)
                    pageNumber++
                    page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    y = margin
                    drawHeader(false)
                }

                y += 10f
                page.canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
                y += 15f

                page.canvas.drawText("Product-wise Summary", margin, y, headerBoldPaint.apply { textSize = 11f })
                headerBoldPaint.textSize = 8.5f
                y += 16f

                val sumColProdX = margin
                val sumColQtyX = margin + 350f
                val sumColAmtX = pageWidth - margin

                page.canvas.drawText("Product Name", sumColProdX, y, tableHeaderPaint)
                page.canvas.drawText("Total Qty", sumColQtyX, y, tableHeaderPaint.apply { textAlign = Paint.Align.RIGHT })
                page.canvas.drawText("Total Amount (Incl. GST)", sumColAmtX, y, tableHeaderPaint.apply { textAlign = Paint.Align.RIGHT })
                tableHeaderPaint.textAlign = Paint.Align.LEFT
                y += 6f
                page.canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
                y += 12f

                productSummaries.forEach { ps ->
                    page.canvas.drawText(fitText(ps.productName, 330f, cellPaint), sumColProdX, y, cellPaint)
                    page.canvas.drawText(ps.qty.toString(), sumColQtyX, y, cellPaint.apply { textAlign = Paint.Align.RIGHT })
                    page.canvas.drawText(String.format(Locale.US, "₹ %.2f", ps.totalAmount), sumColAmtX, y, cellPaint.apply { textAlign = Paint.Align.RIGHT })
                    cellPaint.textAlign = Paint.Align.LEFT
                    y += 14f
                }

                page.canvas.drawLine(margin, y - 4f, pageWidth - margin, y - 4f, linePaint)
                y += 10f
                page.canvas.drawText("Grand Total", sumColProdX, y, cellBoldPaint)
                page.canvas.drawText(grandTotalQty.toString(), sumColQtyX, y, cellBoldPaint.apply { textAlign = Paint.Align.RIGHT })
                page.canvas.drawText(String.format(Locale.US, "₹ %.2f", grandTotalAmount), sumColAmtX, y, cellBoldPaint.apply { textAlign = Paint.Align.RIGHT })
                cellBoldPaint.textAlign = Paint.Align.LEFT
            }
        }

        document.finishPage(page)
        FileOutputStream(file).use { output ->
            document.writeTo(output)
        }
        document.close()
    }

    private fun writeCustomerLedgerPdf(
        file: File,
        schema: ReportSchema,
        rows: List<ReportRowData>,
        visibleColumns: List<ReportColumn>,
        summaries: Map<String, String>?,
        filters: Map<String, Any?>?,
        context: Context?
    ) {
        val company = context?.let {
            val database = DatabaseProvider.getDatabase(it)
            val companyRepo = CompanyProfileRepository(database.companyProfileDao())
            runBlocking { companyRepo.getCompanyProfile() }
        }
        val logoBitmap = if (context != null && company != null && company.logoUri.isNotBlank()) resolveBitmap(context, company.logoUri) else null

        val document = PdfDocument()
        val pageWidth = 842 // Use landscape for wider table
        val pageHeight = 595
        val margin = 32f
        val contentWidth = pageWidth - (margin * 2)

        val titlePaint = Paint().apply { textSize = 18f; isFakeBoldText = true; color = 0xFF101828.toInt() }
        val subtitlePaint = Paint().apply { textSize = 12f; color = 0xFF667085.toInt() }
        val headerPaint = Paint().apply { textSize = 10f; color = 0xFF20242C.toInt(); isFakeBoldText = true }
        val headerNormalPaint = Paint().apply { textSize = 10f; color = 0xFF344054.toInt() }
        val linePaint = Paint().apply { strokeWidth = 0.5f; color = 0xFFD0D5DD.toInt() }
        
        val cellPaint = Paint().apply { textSize = 9.5f; color = 0xFF344054.toInt() }
        val cellBoldPaint = Paint().apply { textSize = 9.5f; isFakeBoldText = true; color = 0xFF101828.toInt() }
        val numberPaint = Paint().apply { textSize = 9.5f; color = 0xFF344054.toInt(); textAlign = Paint.Align.RIGHT }
        val numberBoldPaint = Paint().apply { textSize = 9.5f; isFakeBoldText = true; color = 0xFF101828.toInt(); textAlign = Paint.Align.RIGHT }
        val tableHeaderPaint = Paint().apply { textSize = 9f; isFakeBoldText = true; color = 0xFF14233C.toInt() }

        val wDate = contentWidth * 0.10f
        val wRef = contentWidth * 0.20f
        val wPart = contentWidth * 0.34f
        val wNum = contentWidth * 0.12f

        val colWidths = listOf(wDate, wRef, wPart, wNum, wNum, wNum)
        val alignRightIndices = listOf(3, 4, 5)

        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var y = 45f

        // Correctly resolve customer filter matching Case A & Case B
        val customerFilter = filters?.get("customer")?.toString() ?: filters?.get("party_id")?.toString() ?: "0"
        val isAllCustomers = customerFilter == "0" || customerFilter.isBlank() || customerFilter.startsWith("0|") || customerFilter.equals("All Customers", true)

        val customerName: String
        val customerGstin: String
        val customerAddress: String

        if (isAllCustomers) {
            customerName = "All Customers"
            customerGstin = ""
            customerAddress = ""
        } else {
            val partyId = customerFilter.split("|").firstOrNull()?.toLongOrNull() ?: 0L
            val partyRepo = context?.let { 
                val database = DatabaseProvider.getDatabase(it)
                PartyRepository(database.partyDao())
            }
            val activeParties = partyRepo?.let { runBlocking { it.getAllActiveParties().first() } } ?: emptyList()
            
            val party = when {
                partyId > 0L -> activeParties.find { it.id == partyId }
                else -> activeParties.find { it.partyName.equals(customerFilter, true) }
            }

            customerName = party?.partyName ?: if (customerFilter.contains("|")) customerFilter.split("|")[1] else customerFilter
            customerGstin = party?.gstin ?: ""
            customerAddress = listOfNotNull(party?.addressLine1, party?.city, party?.state, party?.pinCode).filter { it.isNotBlank() }.joinToString(", ")
        }

        // Date formatting helpers for DD-MM-YYYY
        fun formatDateDisplay(dateStr: String): String {
            if (dateStr.isBlank()) return ""
            return try {
                if (dateStr.contains("-") && dateStr.length == 10 && dateStr[4] == '-') {
                    val parts = dateStr.split("-")
                    if (parts.size == 3) "${parts[2]}-${parts[1]}-${parts[0]}" else dateStr
                } else {
                    dateStr
                }
            } catch (_: Exception) {
                dateStr
            }
        }

        val dateFrom = filters?.get("date_from")?.toString() ?: ""
        val dateTo = filters?.get("date_to")?.toString() ?: ""
        val formattedFrom = formatDateDisplay(dateFrom)
        val formattedTo = formatDateDisplay(dateTo)
        val periodText = if (formattedFrom.isNotBlank() && formattedTo.isNotBlank()) "$formattedFrom to $formattedTo" else "All Periods"
        val generatedOn = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date())

        fun drawCustomerLedgerHeader(isFirstPage: Boolean) {
            var startY = margin

            // 1. Logo Placeholder & Company Info (Left)
            val logoSize = 50f
            val textStartX = margin + logoSize + 10f
            if (logoBitmap != null) {
                val ratio = logoBitmap.width.toFloat() / logoBitmap.height.toFloat()
                val dw: Float; val dh: Float
                if (ratio > 1f) { dw = logoSize; dh = logoSize / ratio } else { dh = logoSize; dw = logoSize * ratio }
                page.canvas.drawBitmap(logoBitmap, null, RectF(margin, startY, margin + dw, startY + dh), null)
            } else {
                val pBox = Paint().apply { style = Paint.Style.FILL; color = 0xFFE8F0FE.toInt() }
                page.canvas.drawRoundRect(RectF(margin, startY, margin + logoSize, startY + logoSize), 6f, 6f, pBox)
                val pStroke = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 0.5f; color = 0xFF345FA8.toInt() }
                page.canvas.drawRoundRect(RectF(margin, startY, margin + logoSize, startY + logoSize), 6f, 6f, pStroke)
                val pText = Paint().apply { textSize = 7.5f; isFakeBoldText = true; color = 0xFF345FA8.toInt(); textAlign = Paint.Align.CENTER }
                page.canvas.drawText("Company", margin + logoSize / 2f, startY + logoSize / 2f - 2f, pText)
                page.canvas.drawText("Logo", margin + logoSize / 2f, startY + logoSize / 2f + 8f, pText)
            }

            val compName = company?.legalName?.ifBlank { "ViLync Ophthalmic ERP" }.orEmpty()
            page.canvas.drawText(compName, textStartX, startY + 12f, headerPaint.apply { textSize = 13f; isFakeBoldText = true })
            headerPaint.textSize = 10f; headerPaint.isFakeBoldText = true

            var infoY = startY + 23f
            val addr = listOfNotNull(company?.addressLine1, company?.city, company?.state, company?.pinCode).filter { it.isNotBlank() }.joinToString(", ")
            if (addr.isNotBlank()) {
                page.canvas.drawText(fitText(addr, 330f, headerNormalPaint), textStartX, infoY, headerNormalPaint)
                infoY += 12f
            }
            val contactLine1 = listOfNotNull(company?.phone?.let { "Ph: $it" }, company?.email?.let { "Email: $it" }).joinToString(" | ")
            if (contactLine1.isNotBlank()) {
                page.canvas.drawText(fitText(contactLine1, 330f, headerNormalPaint), textStartX, infoY, headerNormalPaint)
                infoY += 12f
            }
            val contactLine2 = listOfNotNull(company?.gstin?.let { "GSTIN: $it" }, company?.drugLicenceNo1?.let { "DL No: $it" }).joinToString(" | ")
            if (contactLine2.isNotBlank()) {
                page.canvas.drawText(fitText(contactLine2, 330f, headerNormalPaint), textStartX, infoY, headerNormalPaint)
            }

            // Report Title (Right)
            page.canvas.drawText("Customer Ledger", pageWidth - margin, startY + 12f, titlePaint.apply { textAlign = Paint.Align.RIGHT })
            page.canvas.drawText("Chronological history of customer transactions", pageWidth - margin, startY + 27f, subtitlePaint.apply { textAlign = Paint.Align.RIGHT })
            page.canvas.drawText("Page $pageNumber", pageWidth - margin, startY + 41f, subtitlePaint.apply { textAlign = Paint.Align.RIGHT })

            titlePaint.textAlign = Paint.Align.LEFT
            subtitlePaint.textAlign = Paint.Align.LEFT

            startY += 62f
            page.canvas.drawLine(margin, startY, pageWidth - margin, startY, linePaint)
            startY += 10f

            if (isFirstPage) {
                // Customer & Period Info Box
                val rightLabelX = pageWidth - margin - 220f
                val rightValueX = pageWidth - margin - 130f

                page.canvas.drawText("Customer Name:", margin, startY, headerPaint)
                page.canvas.drawText(customerName, margin + 95f, startY, headerNormalPaint)
                page.canvas.drawText("Ledger Period:", rightLabelX, startY, headerPaint)
                page.canvas.drawText(periodText, rightValueX, startY, headerNormalPaint)
                startY += 15f

                page.canvas.drawText("Customer GST No:", margin, startY, headerPaint)
                page.canvas.drawText(customerGstin.ifBlank { "-" }, margin + 95f, startY, headerNormalPaint)
                page.canvas.drawText("Generated On:", rightLabelX, startY, headerPaint)
                page.canvas.drawText(generatedOn, rightValueX, startY, headerNormalPaint)
                startY += 15f

                if (customerAddress.isNotBlank()) {
                    page.canvas.drawText("Address:", margin, startY, headerPaint)
                    page.canvas.drawText(fitText(customerAddress, 350f, headerNormalPaint), margin + 95f, startY, headerNormalPaint)
                    startY += 15f
                }

                page.canvas.drawLine(margin, startY, pageWidth - margin, startY, linePaint)
                startY += 10f
            }

            // Column Headers (Light-blue background bar)
            val tableHeaderBg = Paint().apply { style = Paint.Style.FILL; color = 0xFFE8F0FE.toInt() }
            page.canvas.drawRect(RectF(margin, startY, pageWidth - margin, startY + 22f), tableHeaderBg)
            
            var x = margin
            visibleColumns.forEachIndexed { index, col ->
                val colW = colWidths[index]
                if (index in alignRightIndices) {
                    page.canvas.drawText(col.displayName, x + colW - 6f, startY + 15f, Paint(tableHeaderPaint).apply { textAlign = Paint.Align.RIGHT })
                } else {
                    page.canvas.drawText(col.displayName, x + 6f, startY + 15f, tableHeaderPaint)
                }
                x += colW
            }
            startY += 22f
            page.canvas.drawLine(margin, startY, pageWidth - margin, startY, linePaint)
            y = startY + 10f
        }

        drawCustomerLedgerHeader(true)

        fun moneyFmt(v: Any?): String {
            val d = v as? Double ?: v?.toString()?.toDoubleOrNull() ?: 0.0
            if (d == 0.0) return "-"
            return "₹ " + String.format(Locale.US, "%.2f", d)
        }

        summaries?.get("opening")?.toDoubleOrNull()?.let { opening ->
            if (opening != 0.0) {
                var x = margin + wDate + wRef
                page.canvas.drawText("Opening Balance", x + 6f, y, cellBoldPaint)
                x += wPart + wNum + wNum
                page.canvas.drawText(moneyFmt(opening), x + wNum - 6f, y, numberBoldPaint)
                y += 18f
                page.canvas.drawLine(margin, y - 6f, pageWidth - margin, y - 6f, linePaint)
                y += 4f
            }
        }

        rows.forEach { r ->
            val dateStr = r.values["date"]?.toString() ?: ""
            val refStr = r.values["refNo"]?.toString() ?: ""
            val partStrRaw = r.values["particulars"]?.toString() ?: ""
            
            val partStr = if (partStrRaw.contains("return", ignoreCase = true) || partStrRaw.contains("credit note", ignoreCase = true)) {
                "Sales Return – Credit Note"
            } else partStrRaw

            val debitStr = moneyFmt(r.values["debit"])
            val creditStr = moneyFmt(r.values["credit"])
            val balStr = moneyFmt(r.values["balance"])

            val refLines = wrapText(refStr, cellPaint, wRef - 12f)
            val partLines = wrapText(partStr, cellPaint, wPart - 12f)
            
            val maxLines = maxOf(1, refLines.size, partLines.size)
            val rowHeight = maxLines * 14f + 6f

            if (y + rowHeight > pageHeight - 35f) {
                document.finishPage(page)
                pageNumber++
                page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                y = margin
                drawCustomerLedgerHeader(false)
            }
            
            page.canvas.drawText(dateStr, margin + 6f, y, cellPaint)
            
            refLines.forEachIndexed { i, l ->
                page.canvas.drawText(l, margin + wDate + 6f, y + (i * 14f), cellPaint)
            }

            partLines.forEachIndexed { i, l ->
                page.canvas.drawText(l, margin + wDate + wRef + 6f, y + (i * 14f), cellPaint)
            }

            var x = margin + wDate + wRef + wPart
            if (debitStr != "-") page.canvas.drawText(debitStr, x + wNum - 6f, y, numberPaint)
            x += wNum
            if (creditStr != "-") page.canvas.drawText(creditStr, x + wNum - 6f, y, numberPaint)
            x += wNum
            page.canvas.drawText(balStr, x + wNum - 6f, y, numberBoldPaint)

            y += rowHeight
            page.canvas.drawLine(margin, y - 3f, pageWidth - margin, y - 3f, Paint(linePaint).apply { alpha = 80 })
            y += 4f
        }

        if (summaries != null) {
            val totalRowHeight = 22f
            if (y + totalRowHeight > pageHeight - 35f) {
                document.finishPage(page)
                pageNumber++
                page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                y = margin
                drawCustomerLedgerHeader(false)
            }
            val totalBg = Paint().apply { style = Paint.Style.FILL; color = 0xFFE8F0FE.toInt() }
            page.canvas.drawRect(RectF(margin, y, pageWidth - margin, y + totalRowHeight), totalBg)
            page.canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)

            var x = margin + wDate + wRef
            page.canvas.drawText("Closing Balance / Totals", x + 6f, y + 15f, headerPaint.apply { textSize = 10.5f; isFakeBoldText = true })
            headerPaint.textSize = 10f; headerPaint.isFakeBoldText = true
            x += wPart
            page.canvas.drawText(moneyFmt(summaries["debit"]), x + wNum - 6f, y + 15f, numberBoldPaint)
            x += wNum
            page.canvas.drawText(moneyFmt(summaries["credit"]), x + wNum - 6f, y + 15f, numberBoldPaint)
            x += wNum
            page.canvas.drawText(moneyFmt(summaries["closing"]), x + wNum - 6f, y + 15f, numberBoldPaint)

            y += totalRowHeight
            page.canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        }

        document.finishPage(page)
        FileOutputStream(file).use { output ->
            document.writeTo(output)
        }
        document.close()
    }

    private data class ProductSummary(
        val productName: String,
        var qty: Int,
        var totalAmount: Double
    )

    private fun fitText(text: String, maxWidth: Float, paint: Paint): String {
        if (paint.measureText(text) <= maxWidth) return text
        var res = text
        while (res.length > 1 && paint.measureText("$res…") > maxWidth) {
            res = res.dropLast(1)
        }
        return "$res…"
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val lines = mutableListOf<String>()
        val words = text.split(" ")
        if (words.isEmpty()) return listOf("")
        
        var currentLine = words[0]
        for (i in 1 until words.size) {
            val testLine = "$currentLine ${words[i]}"
            if (paint.measureText(testLine) <= maxWidth) {
                currentLine = testLine
            } else {
                lines.add(currentLine)
                currentLine = words[i]
            }
        }
        lines.add(currentLine)
        return lines
    }

    private fun safeName(value: String) =
        value.replace(Regex("[^A-Za-z0-9._-]+"), "_")

    private fun xml(value: String) = value
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&apos;")

    private class ReportPrintAdapter(
        private val context: Context,
        private val schema: ReportSchema,
        private val rows: List<ReportRowData>,
        private val visibleColumns: List<ReportColumn>,
        private val summaries: Map<String, String>?,
        private val filters: Map<String, Any?>?
    ) : PrintDocumentAdapter() {
        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal,
            callback: LayoutResultCallback,
            extras: Bundle?
        ) {
            callback.onLayoutFinished(
                PrintDocumentInfo.Builder("${schema.title}.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build(),
                true
            )
        }

        override fun onWrite(
            pages: Array<out PageRange>,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal,
            callback: WriteResultCallback
        ) {
            try {
                val temp = File.createTempFile("universal_report_", ".pdf")
                writePdf(temp, schema, rows, visibleColumns, summaries, filters, context)
                temp.inputStream().use { input ->
                    FileOutputStream(destination.fileDescriptor).use { output ->
                        input.copyTo(output)
                    }
                }
                temp.delete()
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message)
            }
        }
    }

    private fun resolveBitmap(context: Context, uriString: String): Bitmap? {
        return try {
            val uri = Uri.parse(uriString)
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        } catch (_: Exception) { null }
    }
}
