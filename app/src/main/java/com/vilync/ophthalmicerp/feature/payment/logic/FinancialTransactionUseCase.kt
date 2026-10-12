package com.vilync.ophthalmicerp.feature.payment.logic

import androidx.room.withTransaction
import com.vilync.ophthalmicerp.data.database.AppDatabase
import com.vilync.ophthalmicerp.data.entity.FinancialTransactionEntity
import com.vilync.ophthalmicerp.data.repository.AccountRepository
import com.vilync.ophthalmicerp.data.repository.FinancialTransactionRepository
import com.vilync.ophthalmicerp.data.repository.AuditTrailRepository
import com.vilync.ophthalmicerp.data.repository.DocumentNumberingRepository
import com.vilync.ophthalmicerp.data.repository.DocumentType

import com.vilync.ophthalmicerp.feature.payment.domain.VoucherEntry
import com.vilync.ophthalmicerp.feature.payment.domain.VoucherType

class FinancialTransactionUseCase(
    private val transactionRepository: FinancialTransactionRepository,
    private val accountRepository: AccountRepository,
    private val auditTrailRepository: AuditTrailRepository,
    private val numberingRepository: DocumentNumberingRepository,
    private val database: AppDatabase
) {

    suspend fun saveTransaction(transaction: FinancialTransactionEntity): Long {
        validateTransaction(transaction)
        return if (transaction.id == 0L) {
            transactionRepository.insertTransaction(transaction)
        } else {
            transactionRepository.updateTransaction(transaction)
            transaction.id
        }
    }

    suspend fun saveVoucher(voucher: VoucherEntry): String {
        return database.withTransaction {
            // 1. Determine Transaction Types
            val (sourceType, targetType) = when (voucher.type) {
                VoucherType.GENERAL_EXPENSE -> "GENERAL_EXPENSE" to "EXPENSE_IN"
                VoucherType.CAPITAL_CONTRIBUTION -> "CAPITAL_IN" to "CAPITAL_OUT"
                VoucherType.LOAN_RECEIVED -> "LOAN_IN" to "LOAN_OUT"
                VoucherType.LOAN_REPAYMENT -> "LOAN_OUT" to "LOAN_IN"
                VoucherType.BANK_TRANSFER -> "CONTRA_OUT" to "CONTRA_IN"
            }

            // 2. Determine Document Number & Find existing pair if editing
            val existingTxs = if (!voucher.documentNumber.isNullOrBlank()) {
                database.financialTransactionDao().getTransactionsByDocumentNumber(voucher.documentNumber)
            } else emptyList()

            val voucherNumber = if (voucher.documentNumber != null) {
                voucher.documentNumber
            } else {
                val docType = when(voucher.type) {
                    VoucherType.BANK_TRANSFER -> DocumentType.CONTRA
                    else -> DocumentType.PAYMENT
                }
                numberingRepository.getNextDocumentNumber(docType, voucher.financialYearStart)
            }

            // 3. Prepare Transactions
            // If editing, try to map existing records to source/target based on types
            // For simplicity, we can also delete and re-insert, but updating is safer if IDs are referenced.
            // Since this is a simple pair, we'll try to find by original ID and other record.
            
            val sourceTxId = if (voucher.id > 0) voucher.id else 0L
            val targetTxId = if (existingTxs.size >= 2) {
                existingTxs.find { it.id != sourceTxId }?.id ?: 0L
            } else 0L

            // Source Transaction
            val sourceTx = FinancialTransactionEntity(
                id = sourceTxId,
                transactionDate = voucher.date,
                amount = voucher.amount,
                type = sourceType,
                documentNumber = voucherNumber,
                accountId = voucher.sourceAccountId,
                targetAccountId = voucher.targetAccountId,
                referenceNumber = voucher.reference,
                remarks = voucher.remarks,
                status = "POSTED",
                financialYearStart = voucher.financialYearStart
            )
            validateTransaction(sourceTx)

            // Target Transaction
            val targetTx = FinancialTransactionEntity(
                id = targetTxId,
                transactionDate = voucher.date,
                amount = voucher.amount,
                type = targetType,
                documentNumber = voucherNumber,
                accountId = voucher.targetAccountId,
                targetAccountId = voucher.sourceAccountId,
                referenceNumber = voucher.reference,
                remarks = voucher.remarks,
                status = "POSTED",
                financialYearStart = voucher.financialYearStart
            )
            validateTransaction(targetTx)

            // Save
            if (sourceTx.id == 0L) transactionRepository.insertTransaction(sourceTx)
            else transactionRepository.updateTransaction(sourceTx)
            
            if (targetTx.id == 0L) transactionRepository.insertTransaction(targetTx)
            else transactionRepository.updateTransaction(targetTx)

            auditTrailRepository.recordEvent(
                module = "PAYMENT",
                action = if (voucher.id > 0) "UPDATE_VOUCHER" else "CREATE_VOUCHER",
                recordId = sourceTx.id,
                referenceNumber = voucherNumber,
                description = "${if (voucher.id > 0) "Updated" else "Created"} ${voucher.type.displayName} of amount ${voucher.amount}"
            )

            voucherNumber
        }
    }

    suspend fun deleteVoucher(documentNumber: String) {
        database.withTransaction {
            val transactions = database.financialTransactionDao().getTransactionsByDocumentNumber(documentNumber)
            if (transactions.isEmpty()) {
                throw IllegalArgumentException("Voucher not found")
            }

            val amount = transactions.firstOrNull()?.amount ?: 0.0
            val type = transactions.firstOrNull()?.type ?: "UNKNOWN"

            database.financialTransactionDao().deleteTransactionsByDocumentNumber(documentNumber)

            auditTrailRepository.recordEvent(
                module = "PAYMENT",
                action = "DELETE_VOUCHER",
                recordId = 0L,
                referenceNumber = documentNumber,
                description = "Deleted voucher $documentNumber of amount $amount (Type: $type)"
            )
        }
    }

    suspend fun postTransaction(transactionId: Long) {
        database.withTransaction {
            val transaction = transactionRepository.getTransactionById(transactionId)
                ?: throw IllegalArgumentException("Transaction not found")

            // Allow re-posting if already POSTED (for edits), but check logic
            if (transaction.status != "DRAFT" && transaction.status != "POSTED") {
                throw IllegalStateException("Only DRAFT or POSTED transactions can be posted. Current status: ${transaction.status}")
            }

            var updatedTransaction = transaction.copy(
                status = "POSTED",
                updatedAt = System.currentTimeMillis()
            )

            // Business Rule: Assign Receipt Number only when POSTED and if not already assigned.
            if (transaction.type == "CUSTOMER_RECEIPT" && transaction.documentNumber == null) {
                val receiptNumber = numberingRepository.getNextDocumentNumber(
                    type = DocumentType.RECEIPT,
                    financialYearStart = transaction.financialYearStart
                )
                updatedTransaction = updatedTransaction.copy(documentNumber = receiptNumber)
            }

            transactionRepository.updateTransaction(updatedTransaction)

            auditTrailRepository.recordEvent(
                module = "PAYMENT",
                action = if (transaction.status == "POSTED") "UPDATE_TRANSACTION" else "POST_TRANSACTION",
                recordId = transactionId,
                referenceNumber = updatedTransaction.documentNumber ?: transaction.referenceNumber,
                description = "${transaction.type} of amount ${transaction.amount} ${if (transaction.status == "POSTED") "updated" else "posted"}"
            )
        }
    }

    suspend fun cancelTransaction(transactionId: Long, reason: String) {
        val transaction = transactionRepository.getTransactionById(transactionId)
            ?: throw IllegalArgumentException("Transaction not found")

        if (transaction.status != "POSTED") {
            throw IllegalStateException("Only POSTED transactions can be cancelled")
        }

        val cancelledTransaction = transaction.copy(
            status = "CANCELLED",
            updatedAt = System.currentTimeMillis()
        )

        transactionRepository.updateTransaction(cancelledTransaction)

        auditTrailRepository.recordEvent(
            module = "PAYMENT",
            action = "CANCEL_TRANSACTION",
            recordId = transactionId,
            referenceNumber = transaction.referenceNumber,
            description = "${transaction.type} of amount ${transaction.amount} cancelled. Reason: $reason"
        )
    }

    private suspend fun validateTransaction(transaction: FinancialTransactionEntity) {
        if (transaction.amount <= 0) {
            throw IllegalArgumentException("Amount must be greater than zero")
        }

        val account = accountRepository.getAccountById(transaction.accountId)
            ?: throw IllegalArgumentException("Valid account is required")

        if (!account.isActive) {
            throw IllegalStateException("Selected account is inactive")
        }

        // Validate that either partyId OR targetAccountId is present, but usually not both
        // except in specific adjustment cases if any.
        val hasParty = (transaction.partyId ?: 0L) > 0
        val hasTargetAccount = (transaction.targetAccountId ?: 0L) > 0

        if (!hasParty && !hasTargetAccount) {
            throw IllegalArgumentException("Either a Party (Customer/Supplier) or a Target Account is required")
        }

        if (hasParty && hasTargetAccount) {
             // In some advanced cases this might be allowed, but for now let's keep it simple.
             // throw IllegalArgumentException("Transaction cannot have both a Party and a Target Account")
        }
    }
}
