package com.vilync.ophthalmicerp.data.repository

import androidx.room.withTransaction
import com.vilync.ophthalmicerp.data.dao.ChallanDao
import com.vilync.ophthalmicerp.data.database.AppDatabase
import com.vilync.ophthalmicerp.data.entity.ChallanEntity
import com.vilync.ophthalmicerp.data.entity.ChallanItemEntity
import com.vilync.ophthalmicerp.data.entity.StockMovementEntity
import kotlinx.coroutines.flow.Flow

class ChallanRepository(
    private val challanDao: ChallanDao,
    private val database: AppDatabase? = null,
    private val numberingRepository: DocumentNumberingRepository? = null
) {

    suspend fun insertChallan(
        challan: ChallanEntity
    ): Long {
        return challanDao.insertChallan(challan)
    }

    suspend fun insertChallanItems(
        items: List<ChallanItemEntity>
    ) {
        if (items.isEmpty()) return
        challanDao.insertChallanItems(items)
    }

    suspend fun updateChallan(
        challan: ChallanEntity
    ) {
        challanDao.updateChallan(challan)
    }

    suspend fun updateChallanItem(
        item: ChallanItemEntity
    ) {
        challanDao.updateChallanItem(item)
    }

    suspend fun getChallanById(
        challanId: Long
    ): ChallanEntity? {
        return challanDao.getChallanById(challanId)
    }

    suspend fun getItemsByChallanId(
        challanId: Long
    ): List<ChallanItemEntity> {
        return challanDao.getItemsByChallanId(challanId)
    }

    suspend fun getPendingItemsByChallanId(
        challanId: Long
    ): List<ChallanItemEntity> {
        return challanDao.getPendingItemsByChallanId(challanId)
    }

    fun getPendingChallansForCustomer(
        customerId: Long
    ): Flow<List<ChallanEntity>> {
        return challanDao.getPendingChallansForCustomer(customerId)
    }

    fun getPendingItemsForCustomer(
        customerId: Long
    ): Flow<List<ChallanItemEntity>> {
        return challanDao.getPendingItemsForCustomer(customerId)
    }

    suspend fun smartSearchPendingSerialForCustomer(
        customerId: Long,
        serialQuery: String
    ): List<ChallanItemEntity> {

        val query = serialQuery.trim()
        if (query.isBlank()) return emptyList()

        val exactMatch =
            challanDao.findPendingExactSerialForCustomer(
                customerId = customerId,
                serialNumber = query
            )

        if (exactMatch != null) {
            return listOf(exactMatch)
        }

        return challanDao.findPendingSerialSuffixForCustomer(
            customerId = customerId,
            serialSuffix = query
        )
    }

    suspend fun getItemByInventoryUnitId(
        inventoryUnitId: Long
    ): ChallanItemEntity? {
        return challanDao.getItemByInventoryUnitId(inventoryUnitId)
    }

    suspend fun markItemInvoiced(
        challanItemId: Long,
        saleId: Long,
        settledAt: Long
    ): Int {
        return challanDao.markItemInvoiced(
            challanItemId = challanItemId,
            saleId = saleId,
            settledAt = settledAt
        )
    }

    suspend fun getPendingItemCount(
        challanId: Long
    ): Int {
        return challanDao.getPendingItemCount(challanId)
    }

    suspend fun getTotalItemCount(
        challanId: Long
    ): Int {
        return challanDao.getTotalItemCount(challanId)
    }

    suspend fun refreshChallanSettlementStatus(
        challanId: Long,
        updatedAt: Long
    ) {
        val totalCount =
            challanDao.getTotalItemCount(challanId)

        val pendingCount =
            challanDao.getPendingItemCount(challanId)

        val newStatus =
            when {
                totalCount <= 0 -> "OPEN"
                pendingCount <= 0 -> "SETTLED"
                pendingCount < totalCount -> "PARTIALLY_SETTLED"
                else -> "OPEN"
            }

        challanDao.updateChallanStatus(
            challanId = challanId,
            status = newStatus,
            updatedAt = updatedAt
        )
    }

    suspend fun challanNumberExists(
        normalizedChallanNumber: String,
        financialYearStart: Int
    ): Boolean {
        return challanDao.challanNumberExists(
            normalizedChallanNumber =
                normalizedChallanNumber.trim(),
            financialYearStart =
                financialYearStart
        )
    }

    // =========================================================
    // ATOMIC NEW CHALLAN SAVE
    // =========================================================
    //
    // Header + physical items + inventory lifecycle +
    // stock movement are committed as one Room transaction.
    //
    // Any failure rolls the complete operation back.
    // =========================================================

    suspend fun saveCompleteNewChallan(
        challan: ChallanEntity,
        items: List<ChallanItemEntity>
    ): Long {

        val db =
            requireNotNull(database) {
                "AppDatabase is required for atomic Challan save."
            }

        require(items.isNotEmpty()) {
            "Please add at least one physical item to the Challan."
        }

        val inventoryIds =
            items.mapNotNull { it.inventoryUnitId }

        require(
            inventoryIds.distinct().size == inventoryIds.size
        ) {
            "The same physical inventory unit cannot be added twice."
        }

        return db.withTransaction {

            val inventoryDao = db.inventoryDao()
            val movementDao = db.stockMovementDao()

            items.forEach { item ->

                val unitId = item.inventoryUnitId
                if (unitId != null && unitId > 0) {
                    val unit =
                        inventoryDao.getById(unitId)
                            ?: error(
                                "Inventory unit not found for serial ${item.serialNumber}."
                            )

                    require(
                        unit.status.trim().uppercase() == "IN_STOCK"
                    ) {
                        "Serial ${unit.serialNumber} is no longer IN_STOCK."
                    }

                    require(
                        unit.productId == item.productId
                    ) {
                        "Product mismatch for serial ${unit.serialNumber}."
                    }
                }
            }

            val finalChallanNumber =
                numberingRepository?.getNextDocumentNumber(
                    DocumentType.CHALLAN,
                    challan.financialYearStart
                ) ?: challan.challanNumber.trim()

            val challanId =
                challanDao.insertChallan(
                    challan.copy(
                        challanNumber = finalChallanNumber,
                        normalizedChallanNumber = finalChallanNumber.uppercase()
                    )
                )

            require(challanId > 0L) {
                "Challan could not be saved."
            }

            val finalItems =
                items.map { item ->
                    item.copy(
                        id = 0L,
                        challanId = challanId,
                        settlementStatus = "PENDING",
                        saleId = null,
                        settledAt = null
                    )
                }

            challanDao.insertChallanItems(finalItems)

            finalItems.forEach { item ->

                val unitId = item.inventoryUnitId
                if (unitId != null && unitId > 0) {
                    inventoryDao.updateStatus(
                        unitId = unitId,
                        newStatus = "ON_CHALLAN"
                    )

                    movementDao.insertMovement(
                        StockMovementEntity(
                            inventoryUnitId = unitId,
                            serialNumber = item.serialNumber?.trim().orEmpty(),
                            movementType = "CHALLAN_ISSUED",
                            fromStatus = "IN_STOCK",
                            toStatus = "ON_CHALLAN",
                            partyName = challan.customerName.trim(),
                            referenceNumber = challan.challanNumber.trim(),
                            movementDate = challan.challanDate.trim(),
                            remarks =
                            "Issued through Challan ${challan.challanNumber.trim()}"
                        )
                    )
                }
            }

            challanId
        }
    }


    // =========================================================
    // ATOMIC CHALLAN UPDATE (EDIT)
    // =========================================================

    suspend fun updateCompleteChallan(
        challanId: Long,
        challan: ChallanEntity,
        items: List<ChallanItemEntity>
    ): Long {

        val db =
            requireNotNull(database) {
                "AppDatabase is required for atomic Challan update."
            }

        require(challanId > 0L) {
            "Valid Challan ID is required for editing."
        }

        require(items.isNotEmpty()) {
            "Please add at least one physical item to the Challan."
        }

        return db.withTransaction {

            val inventoryDao = db.inventoryDao()
            val movementDao = db.stockMovementDao()

            val existingItems =
                challanDao.getItemsByChallanId(challanId)

            val existingInventoryIds =
                existingItems.mapNotNull { it.inventoryUnitId }.toSet()

            val newInventoryIds =
                items.mapNotNull { it.inventoryUnitId }.toSet()


            // 1. Items to Remove (were in old list, not in new list)
            val toRemove =
                existingItems.filter {
                    it.inventoryUnitId != null && it.inventoryUnitId !in newInventoryIds
                }

            toRemove.forEach { item ->

                require(item.settlementStatus.uppercase() == "PENDING") {
                    "Cannot remove serial ${item.serialNumber} as it has already been invoiced."
                }

                // Return to Stock
                val unitId = item.inventoryUnitId
                if (unitId != null && unitId > 0) {
                    inventoryDao.updateStatus(
                        unitId = unitId,
                        newStatus = "IN_STOCK"
                    )

                    movementDao.insertMovement(
                        StockMovementEntity(
                            inventoryUnitId = unitId,
                            serialNumber = item.serialNumber?.trim().orEmpty(),
                            movementType = "CHALLAN_REMOVED",
                            fromStatus = "ON_CHALLAN",
                            toStatus = "IN_STOCK",
                            partyName = challan.customerName.trim(),
                            referenceNumber = challan.challanNumber.trim(),
                            movementDate = challan.challanDate.trim(),
                            remarks =
                            "Removed from Challan ${challan.challanNumber.trim()} during edit."
                        )
                    )
                }
            }


            // 2. Items to Add (are in new list, were not in old list)
            val toAdd =
                items.filter {
                    it.inventoryUnitId != null && it.inventoryUnitId !in existingInventoryIds
                }

            toAdd.forEach { item ->

                val unitId = item.inventoryUnitId
                if (unitId != null && unitId > 0) {
                    val unit =
                        inventoryDao.getById(unitId)
                            ?: error(
                                "Inventory unit not found for serial ${item.serialNumber}."
                            )

                    require(
                        unit.status.trim().uppercase() == "IN_STOCK"
                    ) {
                        "Serial ${unit.serialNumber} is no longer IN_STOCK."
                    }

                    inventoryDao.updateStatus(
                        unitId = unitId,
                        newStatus = "ON_CHALLAN"
                    )

                    movementDao.insertMovement(
                        StockMovementEntity(
                            inventoryUnitId = unitId,
                            serialNumber = item.serialNumber?.trim().orEmpty(),
                            movementType = "CHALLAN_ISSUED",
                            fromStatus = "IN_STOCK",
                            toStatus = "ON_CHALLAN",
                            partyName = challan.customerName.trim(),
                            referenceNumber = challan.challanNumber.trim(),
                            movementDate = challan.challanDate.trim(),
                            remarks =
                            "Issued through Challan ${challan.challanNumber.trim()} (Edited)."
                        )
                    )
                }
            }


            // 3. Update Challan Header
            challanDao.updateChallan(
                challan.copy(
                    id = challanId,
                    normalizedChallanNumber = challan.challanNumber.trim().uppercase()
                )
            )


            // 4. Update Items (Delete all and re-insert is easier for atomic update,
            // but we MUST preserve settlementStatus for existing items that stayed)

            // Actually, a safer way to preserve settlementStatus/saleId is:
            // - Delete only toRemove
            // - Insert only toAdd (new ones)
            // - Update existing ones (rate, etc.) if needed

            // For now, let's keep it simple:
            // Remove old PENDING ones, re-insert them with new values.
            // Items that are already INVOICED should NOT be touched in terms of deletion.

            val invoicedItemsCountInNewList = items.count { it.settlementStatus == "INVOICED" }
            val existingInvoicedItems = existingItems.filter { it.settlementStatus == "INVOICED" }

            // Verify that all existing invoiced items are still in the new list
            val missingInvoiced = existingInvoicedItems.filter { it.inventoryUnitId != null && it.inventoryUnitId !in newInventoryIds }
            require(missingInvoiced.isEmpty()) {
                "Cannot remove already invoiced serial numbers: ${missingInvoiced.joinToString { it.serialNumber ?: "N/A" }}."
            }

            // Delete only the PENDING ones that were replaced or removed
            // Wait, re-inserting EVERYTHING that is PENDING is easier to sync rate changes etc.

            // Delete ALL pending items for this challan
            challanDao.deletePendingItemsByChallanId(challanId)

            // Re-insert all items from the new list that are PENDING
            val pendingItemsToInsert = items.filter { it.settlementStatus == "PENDING" }.map {
                it.copy(id = 0L, challanId = challanId)
            }

            if (pendingItemsToInsert.isNotEmpty()) {
                challanDao.insertChallanItems(pendingItemsToInsert)
            }

            // Existing INVOICED items remain untouched in the database because they were not deleted.
            // If there are rate changes for INVOICED items, they are typically not allowed.

            challanId
        }
    }

    suspend fun cancelChallan(
        challanId: Long,
        cancellationReason: String
    ) {
        require(challanId > 0L) { "Valid Delivery Challan is required." }
        val normalizedReason = cancellationReason.trim()
        require(normalizedReason.isNotBlank()) { "Cancellation reason is required." }

        val db = requireNotNull(database) { "AppDatabase is required for challan cancellation." }

        db.withTransaction {
            val challan = challanDao.getChallanById(challanId)
                ?: error("Delivery Challan could not be found.")

            require(!challan.status.trim().equals("CANCELLED", ignoreCase = true)) {
                "Delivery Challan is already cancelled."
            }

            require(!challan.status.trim().equals("SETTLED", ignoreCase = true)) {
                "A fully settled Delivery Challan cannot be cancelled. Cancel the corresponding Sales Invoice first."
            }

            val items = challanDao.getItemsByChallanId(challanId)
            val inventoryDao = db.inventoryDao()
            val movementDao = db.stockMovementDao()

            items.forEach { item ->
                require(item.settlementStatus.trim().equals("PENDING", ignoreCase = true)) {
                    "Cannot cancel Challan because serial ${item.serialNumber} has already been invoiced."
                }

                val unitId = item.inventoryUnitId
                if (unitId != null && unitId > 0L) {
                    val inventoryUnit = inventoryDao.getById(unitId)
                    if (inventoryUnit != null) {
                        require(
                            inventoryUnit.status.trim().equals("ON_CHALLAN", ignoreCase = true)
                        ) {
                            "Inventory unit ${inventoryUnit.serialNumber} is not ON_CHALLAN (current status: ${inventoryUnit.status})."
                        }

                        inventoryDao.updateStatus(
                            unitId = unitId,
                            newStatus = "IN_STOCK"
                        )

                        movementDao.insertMovement(
                            StockMovementEntity(
                                inventoryUnitId = unitId,
                                serialNumber = item.serialNumber?.trim().orEmpty(),
                                movementType = "CHALLAN_CANCELLED",
                                fromStatus = "ON_CHALLAN",
                                toStatus = "IN_STOCK",
                                partyName = challan.customerName.trim(),
                                referenceNumber = challan.challanNumber.trim(),
                                movementDate = challan.challanDate.trim(),
                                remarks = "Stock returned to inventory because Delivery Challan ${challan.challanNumber.trim()} was cancelled. Reason: $normalizedReason"
                            )
                        )
                    }
                }
            }

            challanDao.markChallanCancelled(
                challanId = challan.id,
                reason = normalizedReason,
                cancelledAt = System.currentTimeMillis()
            )
        }
    }
}
