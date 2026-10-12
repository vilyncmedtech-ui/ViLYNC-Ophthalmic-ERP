package com.vilync.ophthalmicerp.feature.inventory.opening.domain

enum class UnitCancellationStatus {
    AVAILABLE,
    LOCKED
}

data class OpeningStockCancellationReviewItem(
    val inventoryUnitId: Long,
    val productId: Long,
    val productName: String,
    val serialNumber: String?,
    val status: UnitCancellationStatus,
    val lockReason: String? = null
)
