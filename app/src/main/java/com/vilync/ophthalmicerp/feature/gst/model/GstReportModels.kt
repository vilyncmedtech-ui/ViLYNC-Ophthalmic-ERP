package com.vilync.ophthalmicerp.feature.gst.model

data class GstReportSnapshot(
    val financialYearStart: Int,
    val sales: List<GstDocumentRow>,
    val purchases: List<GstDocumentRow>,
    val creditNotes: List<GstDocumentRow>,
    val hsnRows: List<GstHsnRow>
) {
    val b2bSales: List<GstDocumentRow>
        get() = sales.filter { it.gstin.isNotBlank() }

    val b2cSales: List<GstDocumentRow>
        get() = sales.filter { it.gstin.isBlank() }

    val b2cLargeSales: List<GstDocumentRow>
        get() = b2cSales.filter { row ->
            if (!row.isInterState) return@filter false
            val threshold = if (isBeforeAugust2024(row.documentDate)) 250000.0 else 100000.0
            row.totalAmount > threshold
        }

    val b2cSmallSales: List<GstDocumentRow>
        get() = b2cSales.filter { row ->
            val isLarge = if (!row.isInterState) false else {
                val threshold = if (isBeforeAugust2024(row.documentDate)) 250000.0 else 100000.0
                row.totalAmount > threshold
            }
            !isLarge
        }

    val outputTaxable: Double
        get() = sales.sumOf { it.taxableAmount }

    val outputCgst: Double
        get() = sales.sumOf { it.cgstAmount }

    val outputSgst: Double
        get() = sales.sumOf { it.sgstAmount }

    val outputIgst: Double
        get() = sales.sumOf { it.igstAmount }

    val outputGst: Double
        get() = outputCgst + outputSgst + outputIgst

    val inputTaxable: Double
        get() = purchases.sumOf { it.taxableAmount }

    val inputGst: Double
        get() = purchases.sumOf { it.totalGst }

    val confirmedEligibleInputGst: Double
        get() = purchases.sumOf { it.eligibleGst + it.reclaimableGst }

    val ineligibleInputGst: Double
        get() = purchases.sumOf { it.ineligibleGst }

    val reversalInputGst: Double
        get() = purchases.sumOf { it.reversalGst }

    val pendingReviewInputGst: Double
        get() = purchases.filter { it.itcStatus.equals("PENDING_REVIEW", true) }.sumOf { it.totalGst }

    val creditNoteTaxable: Double
        get() = creditNotes.sumOf { it.taxableAmount }

    val creditNoteGst: Double
        get() = creditNotes.sumOf { it.totalGst }

    val adjustedOutputGst: Double
        get() = outputGst - creditNoteGst

    val netGstPosition: Double
        get() = adjustedOutputGst - confirmedEligibleInputGst
}

data class GstDocumentRow(
    val id: Long,
    val documentNumber: String,
    val documentDate: String,
    val partyName: String,
    val gstin: String,
    val taxableAmount: Double,
    val cgstAmount: Double,
    val sgstAmount: Double,
    val igstAmount: Double,
    val totalAmount: Double,
    val status: String = "",
    val gstSupplyType: String = "",
    // ITC specific fields (used for purchases)
    val itcStatus: String = "PENDING_REVIEW",
    val eligibleCgst: Double = 0.0,
    val eligibleSgst: Double = 0.0,
    val eligibleIgst: Double = 0.0,
    val ineligibleCgst: Double = 0.0,
    val ineligibleSgst: Double = 0.0,
    val ineligibleIgst: Double = 0.0,
    val reversalCgst: Double = 0.0,
    val reversalSgst: Double = 0.0,
    val reversalIgst: Double = 0.0,
    val reclaimableCgst: Double = 0.0,
    val reclaimableSgst: Double = 0.0,
    val reclaimableIgst: Double = 0.0
) {
    val totalGst: Double
        get() = cgstAmount + sgstAmount + igstAmount

    val isInterState: Boolean
        get() = gstSupplyType.equals("INTER_STATE", ignoreCase = true) || igstAmount > 0.0

    val eligibleGst: Double
        get() = eligibleCgst + eligibleSgst + eligibleIgst

    val ineligibleGst: Double
        get() = ineligibleCgst + ineligibleSgst + ineligibleIgst

    val reversalGst: Double
        get() = reversalCgst + reversalSgst + reversalIgst

    val reclaimableGst: Double
        get() = reclaimableCgst + reclaimableSgst + reclaimableIgst
}

private fun isBeforeAugust2024(dateStr: String): Boolean {
    try {
        val parts = dateStr.split("-")
        if (parts.size != 3) return true
        val normalized = "${parts[2]}-${parts[1]}-${parts[0]}"
        return normalized < "2024-08-01"
    } catch (_: Exception) {
        return true
    }
}

data class GstHsnRow(
    val hsnCode: String,
    val description: String,
    val quantity: Int,
    val taxableAmount: Double,
    val gstPercent: Double,
    val gstAmount: Double,
    val totalAmount: Double
)

enum class GstReportType(
    val routeKey: String,
    val title: String
) {
    GSTR1("gstr1", "GSTR-1"),
    GSTR3B("gstr3b", "GSTR-3B Working"),
    SALES_REGISTER("sales_register", "Sales GST Register"),
    PURCHASE_REGISTER("purchase_register", "Purchase GST Register"),
    HSN("hsn", "HSN Summary"),
    B2B("b2b", "B2B Sales"),
    B2C("b2c", "B2C Sales"),
    RETURNS("returns", "Returns / Adjustments"),
    ITC("itc", "ITC Summary"),
    OUTPUT_TAX("output_tax", "Output Tax Liability"),
    TAX_HEADS("tax_heads", "CGST / SGST / IGST Summary");

    companion object {
        fun fromRouteKey(value: String): GstReportType =
            entries.firstOrNull { it.routeKey == value } ?: GSTR1
    }
}
