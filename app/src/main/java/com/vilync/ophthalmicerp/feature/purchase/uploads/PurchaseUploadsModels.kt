package com.vilync.ophthalmicerp.feature.purchase.uploads

import com.vilync.ophthalmicerp.data.entity.PurchaseEntity
import com.vilync.ophthalmicerp.data.entity.PurchaseItemEntity
import com.vilync.ophthalmicerp.data.entity.PurchaseLensEntity

data class ParsedPurchaseRow(
    val rowNumber: Int,
    val invoiceNo: String,
    val invoiceDate: String,
    val supplier: String,
    val productName: String,
    val modelNo: String,
    val hsn: String,
    val qty: String,
    val purchase: String,
    val discountPercent: String,
    val gstPercent: String,
    val serialNo: String,
    val power: String,
    val expDate: String
)

data class ValidatedPurchaseGroup(
    val invoiceNo: String,
    val supplierId: Long,
    val supplierName: String,
    val purchaseEntity: PurchaseEntity,
    val items: List<Pair<PurchaseItemEntity, List<PurchaseLensEntity>>>,
    val rowNumbers: List<Int>
)

data class UploadPreviewState(
    val invoicesFound: Int = 0,
    val purchaseLines: Int = 0,
    val serializedUnits: Int = 0,
    val nonSerializedUnits: Int = 0,
    val validInvoices: Int = 0,
    val errorInvoices: Int = 0,
    val errors: List<String> = emptyList(),
    val validatedGroups: List<ValidatedPurchaseGroup> = emptyList()
)
