package com.vilync.ophthalmicerp.feature.gst.data

import com.vilync.ophthalmicerp.data.repository.PurchaseRepository
import com.vilync.ophthalmicerp.data.repository.SalesRepository
import com.vilync.ophthalmicerp.feature.gst.model.GstSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlin.math.round

class GstSummaryRepository(
    private val salesRepository: SalesRepository,
    private val purchaseRepository: PurchaseRepository
) {
    fun observeSummary(financialYearStart: Int): Flow<GstSummary> {
        require(financialYearStart > 0) { "Valid Financial Year start is required." }

        return combine(
            salesRepository.getSalesByFinancialYear(financialYearStart),
            purchaseRepository.getPurchasesByFinancialYear(financialYearStart)
        ) { sales, purchases ->

            val postedSales = sales.filter {
                it.status.trim().equals("POSTED", ignoreCase = true)
            }

            val eligibleInput = purchases.sumOf { (it.eligibleCgst + it.eligibleSgst + it.eligibleIgst) + (it.reclaimableCgst + it.reclaimableSgst + it.reclaimableIgst) }
            val ineligibleInput = purchases.sumOf { it.ineligibleCgst + it.ineligibleSgst + it.ineligibleIgst }
            val reversalInput = purchases.sumOf { it.reversalCgst + it.reversalSgst + it.reversalIgst }
            val pendingReviewInput = purchases.filter { it.itcStatus.equals("PENDING_REVIEW", true) }.sumOf { it.cgstAmount + it.sgstAmount + it.igstAmount }

            GstSummary(
                financialYearStart = financialYearStart,
                outputTaxableValue = money(postedSales.sumOf { it.taxableAmount }),
                outputCgst = money(postedSales.sumOf { it.cgstAmount }),
                outputSgst = money(postedSales.sumOf { it.sgstAmount }),
                outputIgst = money(postedSales.sumOf { it.igstAmount }),
                inputTaxableValue = money(purchases.sumOf { it.taxableAmount }),
                inputCgstPersisted = money(purchases.sumOf { it.cgstAmount }),
                inputSgstPersisted = money(purchases.sumOf { it.sgstAmount }),
                inputIgstPersisted = money(purchases.sumOf { it.igstAmount }),
                eligibleInputGst = money(eligibleInput),
                pendingReviewInputGst = money(pendingReviewInput),
                ineligibleInputGst = money(ineligibleInput),
                reversalInputGst = money(reversalInput),
                postedSalesCount = postedSales.size,
                purchaseCount = purchases.size
            )
        }
    }

    private fun money(value: Double): Double =
        round(value * 100.0) / 100.0
}
