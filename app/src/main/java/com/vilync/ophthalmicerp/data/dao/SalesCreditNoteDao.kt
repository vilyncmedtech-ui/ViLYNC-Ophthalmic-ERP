package com.vilync.ophthalmicerp.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.vilync.ophthalmicerp.data.entity.SalesCreditNoteEntity
import com.vilync.ophthalmicerp.data.entity.SalesCreditNoteItemEntity
import com.vilync.ophthalmicerp.data.entity.SalesCreditNoteLensEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SalesCreditNoteDao {

    // =========================================================
    // CREATE
    // =========================================================

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCreditNote(
        creditNote: SalesCreditNoteEntity
    ): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCreditNoteItems(
        items: List<SalesCreditNoteItemEntity>
    ): List<Long>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCreditNoteLenses(
        lenses: List<SalesCreditNoteLensEntity>
    )

    // =========================================================
    // UPDATE
    // =========================================================

    @Update
    suspend fun updateCreditNote(
        creditNote: SalesCreditNoteEntity
    )

    // =========================================================
    // EDIT / REPLACE DOCUMENT HIERARCHY
    // =========================================================

    @Query("DELETE FROM sales_credit_note_items WHERE creditNoteId = :creditNoteId")
    suspend fun deleteCreditNoteItems(creditNoteId: Long)

    @Transaction
    suspend fun replaceCompleteCreditNoteDocument(
        creditNote: SalesCreditNoteEntity,
        itemsWithLenses: List<Pair<SalesCreditNoteItemEntity, List<SalesCreditNoteLensEntity>>>
    ) {
        updateCreditNote(creditNote)
        deleteCreditNoteItems(creditNote.id)

        itemsWithLenses.forEach { (item, lenses) ->
            val itemId = insertCreditNoteItems(
                listOf(
                    item.copy(
                        id = 0L,
                        creditNoteId = creditNote.id
                    )
                )
            ).single()

            if (lenses.isNotEmpty()) {
                insertCreditNoteLenses(
                    lenses.map { lens ->
                        lens.copy(
                            id = 0L,
                            creditNoteItemId = itemId
                        )
                    }
                )
            }
        }
    }

    // =========================================================
    // DOCUMENT / REGISTER
    // =========================================================

    @Query(
        """
        SELECT * FROM sales_credit_notes
        WHERE id = :creditNoteId
        LIMIT 1
        """
    )
    suspend fun getCreditNoteById(
        creditNoteId: Long
    ): SalesCreditNoteEntity?

    @Query(
        """
        SELECT * FROM sales_credit_notes
        ORDER BY id DESC
        """
    )
    fun getAllCreditNotes(): Flow<List<SalesCreditNoteEntity>>

    @Query(
        """
        SELECT * FROM sales_credit_notes
        WHERE financialYearStart = :financialYearStart
        ORDER BY id DESC
        """
    )
    fun getCreditNotesByFinancialYear(
        financialYearStart: Int
    ): Flow<List<SalesCreditNoteEntity>>

    @Query(
        """
        SELECT * FROM sales_credit_notes
        WHERE customerId = :customerId
        ORDER BY id DESC
        """
    )
    fun getCreditNotesForCustomer(
        customerId: Long
    ): Flow<List<SalesCreditNoteEntity>>

    @Query(
        """
        SELECT * FROM sales_credit_notes 
        WHERE (creditNoteNumber LIKE '%' || :query || '%' OR customerName LIKE '%' || :query || '%')
          AND status != 'CANCELLED'
        ORDER BY id DESC LIMIT 20
        """
    )
    suspend fun searchCreditNotes(query: String): List<SalesCreditNoteEntity>


    // =========================================================
    // FINANCIAL AGGREGATION
    // =========================================================

    @Query("SELECT SUM(totalAmount) FROM sales_credit_notes WHERE customerId = :customerId AND status = 'POSTED'")
    suspend fun getTotalCreditNoteAmountForCustomer(customerId: Long): Double?

    @Query("SELECT customerId as partyId, SUM(totalAmount) as total FROM sales_credit_notes WHERE status = 'POSTED' GROUP BY customerId")
    suspend fun getAllPartiesTotalCreditNotes(): List<PartyTotal>

    // =========================================================
    // PERIOD REPORTING QUERIES
    // =========================================================

    @Query("""
        SELECT SUM(totalAmount) FROM sales_credit_notes 
        WHERE customerId = :customerId AND status = 'POSTED'
          AND (substr(creditNoteDate, 7, 4) || '-' || substr(creditNoteDate, 4, 2) || '-' || substr(creditNoteDate, 1, 2)) < :startDate
    """)
    suspend fun getOpeningCreditNoteTotal(customerId: Long, startDate: String): Double?

    @Query("""
        SELECT * FROM sales_credit_notes 
        WHERE customerId = :customerId AND status = 'POSTED'
          AND (substr(creditNoteDate, 7, 4) || '-' || substr(creditNoteDate, 4, 2) || '-' || substr(creditNoteDate, 1, 2)) BETWEEN :startDate AND :endDate
    """)
    suspend fun getCreditNotesForPeriod(customerId: Long, startDate: String, endDate: String): List<SalesCreditNoteEntity>

    // =========================================================
    // ITEMS / PHYSICAL LENSES
    // =========================================================

    @Query(
        """
        SELECT * FROM sales_credit_note_items
        WHERE creditNoteId = :creditNoteId
        ORDER BY id ASC
        """
    )
    suspend fun getItemsByCreditNoteId(
        creditNoteId: Long
    ): List<SalesCreditNoteItemEntity>

    @Query(
        """
        SELECT l.*
        FROM sales_credit_note_lenses l
        INNER JOIN sales_credit_note_items i
            ON i.id = l.creditNoteItemId
        WHERE i.creditNoteId = :creditNoteId
        ORDER BY l.id ASC
        """
    )
    suspend fun getLensesByCreditNoteId(
        creditNoteId: Long
    ): List<SalesCreditNoteLensEntity>

    // =========================================================
    // DUPLICATE NUMBER PROTECTION
    // =========================================================

    @Query(
        """
        SELECT EXISTS(
            SELECT 1
            FROM sales_credit_notes
            WHERE normalizedCreditNoteNumber = :normalizedCreditNoteNumber
              AND financialYearStart = :financialYearStart
        )
        """
    )
    suspend fun creditNoteNumberExists(
        normalizedCreditNoteNumber: String,
        financialYearStart: Int
    ): Boolean

    // =========================================================
    // RETURN PROTECTION
    // =========================================================
    //
    // Prevents the same physical sold lens from being returned
    // to stock more than once through active Credit Notes.
    // =========================================================

    @Query(
        """
        SELECT EXISTS(
            SELECT 1
            FROM sales_credit_note_lenses l
            INNER JOIN sales_credit_note_items i
                ON i.id = l.creditNoteItemId
            INNER JOIN sales_credit_notes c
                ON c.id = i.creditNoteId
            WHERE l.inventoryUnitId = :inventoryUnitId
              AND c.originalSaleId = :saleId
              AND c.creditNoteType = 'SALES_RETURN'
              AND l.returnToStock = 1
              AND c.status = 'POSTED'
        )
        """
    )
    suspend fun physicalReturnAlreadyExistsForSale(
        inventoryUnitId: Long,
        saleId: Long
    ): Boolean

    @Query("""
        SELECT * FROM sales_credit_notes
        WHERE originalSaleId = :saleId
          AND creditNoteType = :creditNoteType
          AND status = 'POSTED'
    """)
    suspend fun getPostedCreditNotesByTypeForSale(saleId: Long, creditNoteType: String): List<SalesCreditNoteEntity>

    @Query("""
        SELECT i.* FROM sales_credit_note_items i
        INNER JOIN sales_credit_notes c ON c.id = i.creditNoteId
        WHERE c.originalSaleId = :saleId
          AND c.creditNoteType = 'SALES_RETURN'
          AND c.status = 'POSTED'
    """)
    suspend fun getPostedSalesReturnItemsForSale(saleId: Long): List<SalesCreditNoteItemEntity>

    @Query("""
        SELECT l.* FROM sales_credit_note_lenses l
        INNER JOIN sales_credit_note_items i ON i.id = l.creditNoteItemId
        INNER JOIN sales_credit_notes c ON c.id = i.creditNoteId
        WHERE c.originalSaleId = :saleId
          AND c.creditNoteType = 'SALES_RETURN'
          AND c.status = 'POSTED'
    """)
    suspend fun getPostedSalesReturnLensesForSale(saleId: Long): List<SalesCreditNoteLensEntity>

    @Query("""
        SELECT * FROM sales_credit_notes
        WHERE originalSaleId = :saleId
          AND creditNoteType = 'FINANCIAL_ADJUSTMENT'
          AND status = 'POSTED'
    """)
    suspend fun getPostedFinancialAdjustmentsForSale(saleId: Long): List<SalesCreditNoteEntity>

    @Query("""
        UPDATE sales_credit_notes
        SET status = 'CANCELLED',
            cancelledAt = :cancelledAt,
            cancellationReason = :reason,
            updatedAt = :cancelledAt
        WHERE id = :creditNoteId AND status = 'POSTED'
    """)
    suspend fun markCreditNoteCancelled(creditNoteId: Long, cancelledAt: Long, reason: String): Int
}
