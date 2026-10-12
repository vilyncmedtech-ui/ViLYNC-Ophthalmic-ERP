package com.vilync.ophthalmicerp.feature.payment.logic

import com.vilync.ophthalmicerp.data.dao.FinancialTransactionDao
import com.vilync.ophthalmicerp.data.dao.PurchaseDao
import com.vilync.ophthalmicerp.data.dao.PurchaseReturnDao
import com.vilync.ophthalmicerp.data.dao.SalesCreditNoteDao
import com.vilync.ophthalmicerp.data.dao.SalesDao
import com.vilync.ophthalmicerp.feature.master.party.data.PartyRepository
import com.vilync.ophthalmicerp.feature.payment.domain.FinancialStatement
import com.vilync.ophthalmicerp.feature.payment.domain.LedgerRow
import com.vilync.ophthalmicerp.feature.payment.domain.PartyReceivableSummary
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.*

class FinancialReportingUseCase(
    private val salesDao: SalesDao,
    private val purchaseDao: PurchaseDao,
    private val salesCreditNoteDao: SalesCreditNoteDao,
    private val purchaseReturnDao: PurchaseReturnDao,
    private val financialTransactionDao: FinancialTransactionDao,
    private val partyRepository: PartyRepository
) {
    private val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
    private val dbSdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    suspend fun getReceivablesSummary(): List<PartyReceivableSummary> {
        val allSales = salesDao.getAllPartiesTotalSales().associate { it.partyId to it.total }
        val allReceipts = financialTransactionDao.getAllPartiesTotalByType("CUSTOMER_RECEIPT").associate { it.partyId to it.total }
        val allCreditNotes = salesCreditNoteDao.getAllPartiesTotalCreditNotes().associate { it.partyId to it.total }
        
        val allParties = partyRepository.getAllActiveParties().first()
            .filter { it.partyType == com.vilync.ophthalmicerp.feature.master.party.model.PartyType.CUSTOMER || 
                      it.partyType == com.vilync.ophthalmicerp.feature.master.party.model.PartyType.BOTH }
            
        return allParties.map { party ->
            val due = allSales[party.id] ?: 0.0
            val received = allReceipts[party.id] ?: 0.0
            val adjustments = allCreditNotes[party.id] ?: 0.0
            val outstanding = due - received - adjustments
            
            PartyReceivableSummary(
                partyId = party.id,
                partyName = party.partyName,
                totalDue = due,
                totalReceived = received,
                totalAdjustments = adjustments,
                balanceOutstanding = outstanding
            )
        }.filter { 
            it.totalDue != 0.0 || it.totalReceived != 0.0 || it.totalAdjustments != 0.0 || it.balanceOutstanding != 0.0 
        }.sortedByDescending { it.balanceOutstanding }
    }

    suspend fun getCustomerLedger(customerId: Long, startDate: String, endDate: String): FinancialStatement {
        // 1. Opening Balance
        val openingSales = salesDao.getOpeningSalesTotal(customerId, startDate) ?: 0.0
        val openingReceipts = financialTransactionDao.getOpeningBalanceByPartyAndType(customerId, "CUSTOMER_RECEIPT", startDate) ?: 0.0
        val openingCreditNotes = salesCreditNoteDao.getOpeningCreditNoteTotal(customerId, startDate) ?: 0.0
        
        val openingBalance = openingSales - openingReceipts - openingCreditNotes

        // 2. Period Transactions
        val sales = salesDao.getSalesForPeriod(customerId, startDate, endDate).map {
            LedgerRow(it.invoiceDate, "SALES", "Sales Invoice", it.invoiceNumber, debit = it.totalAmount)
        }
        val receipts = financialTransactionDao.getTransactionsForPartyPeriod(customerId, startDate, endDate).map {
            LedgerRow(it.transactionDate, "RECEIPT", it.remarks.ifBlank { "Receipt" }, it.referenceNumber, credit = it.amount)
        }
        val creditNotes = salesCreditNoteDao.getCreditNotesForPeriod(customerId, startDate, endDate).map {
            LedgerRow(it.creditNoteDate, "CREDIT_NOTE", it.reason.ifBlank { "Credit Note" }, it.creditNoteNumber, credit = it.totalAmount)
        }

        // 3. Unify and Sort
        val rows = (sales + receipts + creditNotes).sortedBy { 
            try { dbSdf.format(sdf.parse(it.date)!!) } catch (e: Exception) { it.date } 
        }

        // 4. Running Balance
        var currentBalance = openingBalance
        val rowsWithBalance = rows.map { row ->
            currentBalance += (row.debit - row.credit)
            row.copy(balance = currentBalance)
        }

        return FinancialStatement(
            openingBalance = openingBalance,
            rows = rowsWithBalance,
            closingBalance = currentBalance,
            totalDebit = rows.sumOf { it.debit },
            totalCredit = rows.sumOf { it.credit }
        )
    }

    suspend fun getSupplierLedger(supplierId: Long, startDate: String, endDate: String): FinancialStatement {
        // 1. Opening Balance
        val openingPurchases = purchaseDao.getOpeningPurchasesTotal(supplierId, startDate) ?: 0.0
        val openingPayments = financialTransactionDao.getOpeningBalanceByPartyAndType(supplierId, "SUPPLIER_PAYMENT", startDate) ?: 0.0
        val openingDebitNotes = purchaseReturnDao.getOpeningDebitNoteTotal(supplierId, startDate) ?: 0.0
        
        // Supplier balance: Purchases (Cr) - Payments (Dr) - Returns (Dr)
        val openingBalance = openingPurchases - openingPayments - openingDebitNotes

        // 2. Period Transactions
        val purchases = purchaseDao.getPurchasesForPeriod(supplierId, startDate, endDate).map {
            LedgerRow(it.invoiceDate, "PURCHASE", "Purchase Invoice", it.invoiceNumber, credit = it.grandTotal)
        }
        val payments = financialTransactionDao.getTransactionsForPartyPeriod(supplierId, startDate, endDate).map {
            LedgerRow(it.transactionDate, "PAYMENT", it.remarks.ifBlank { "Payment" }, it.referenceNumber, debit = it.amount)
        }
        val debitNotes = purchaseReturnDao.getDebitNotesForPeriod(supplierId, startDate, endDate).map {
            LedgerRow(it.creditNoteDate, "DEBIT_NOTE", it.remarks.ifBlank { "Debit Note" }, it.creditNoteNumber, debit = it.totalAmount)
        }

        // 3. Unify and Sort
        val rows = (purchases + payments + debitNotes).sortedBy { 
            try { dbSdf.format(sdf.parse(it.date)!!) } catch (e: Exception) { it.date } 
        }

        // 4. Running Balance
        var currentBalance = openingBalance
        val rowsWithBalance = rows.map { row ->
            currentBalance += (row.credit - row.debit)
            row.copy(balance = currentBalance)
        }

        return FinancialStatement(
            openingBalance = openingBalance,
            rows = rowsWithBalance,
            closingBalance = currentBalance,
            totalDebit = rows.sumOf { it.debit },
            totalCredit = rows.sumOf { it.credit }
        )
    }

    suspend fun getAccountBook(accountId: Long, startDate: String, endDate: String): FinancialStatement {
        // 1. Opening Balance
        val openingBalance = financialTransactionDao.getAccountOpeningBalance(accountId, startDate) ?: 0.0

        val drTypes = setOf("CUSTOMER_RECEIPT", "OPENING_BALANCE", "CONTRA_IN", "CAPITAL_IN", "LOAN_IN", "EXPENSE_IN")

        // 2. Period Transactions
        val transactionRows = financialTransactionDao.getAccountTransactionRowsForPeriod(accountId, startDate, endDate).map { row ->
            val it = row.transaction
            val isInflow = it.type in drTypes
            
            // Build Particulars: Use Party Name if exists, else Target Account Name, else Type
            val particulars = if (!row.partyName.isNullOrBlank()) {
                row.partyName
            } else if (!row.targetAccountName.isNullOrBlank()) {
                val prefix = when(it.type) {
                    "CONTRA_IN" -> "Transfer from "
                    "CONTRA_OUT" -> "Transfer to "
                    "EXPENSE_OUT" -> "Paid for "
                    "CAPITAL_IN" -> "Capital from "
                    "LOAN_IN" -> "Loan from "
                    else -> ""
                }
                "$prefix${row.targetAccountName}"
            } else {
                it.remarks.ifBlank { it.type }
            }

            LedgerRow(
                it.transactionDate, 
                it.type, 
                particulars, 
                it.referenceNumber, 
                debit = if (isInflow) it.amount else 0.0,
                credit = if (!isInflow) it.amount else 0.0
            )
        }

        // 3. Sort (DAO already sorts but let's be sure)
        val sortedRows = transactionRows.sortedBy { 
            try { dbSdf.format(sdf.parse(it.date)!!) } catch (e: Exception) { it.date } 
        }

        // 4. Running Balance
        var currentBalance = openingBalance
        val rowsWithBalance = sortedRows.map { row ->
            currentBalance += (row.debit - row.credit)
            row.copy(balance = currentBalance)
        }

        return FinancialStatement(
            openingBalance = openingBalance,
            rows = rowsWithBalance,
            closingBalance = currentBalance,
            totalDebit = sortedRows.sumOf { it.debit },
            totalCredit = sortedRows.sumOf { it.credit }
        )
    }
}
