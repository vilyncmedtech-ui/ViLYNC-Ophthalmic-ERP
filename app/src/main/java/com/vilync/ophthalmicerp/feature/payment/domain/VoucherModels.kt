package com.vilync.ophthalmicerp.feature.payment.domain

enum class VoucherType(val displayName: String) {
    GENERAL_EXPENSE("General Expense"),
    CAPITAL_CONTRIBUTION("Capital Contribution"),
    LOAN_RECEIVED("Loan Received"),
    LOAN_REPAYMENT("Loan Repayment"),
    BANK_TRANSFER("Bank Transfer")
}

data class VoucherEntry(
    val id: Long = 0L,
    val documentNumber: String? = null,
    val type: VoucherType,
    val date: String,
    val amount: Double,
    val sourceAccountId: Long,
    val targetAccountId: Long,
    val reference: String = "",
    val remarks: String = "",
    val status: String = "POSTED",
    val financialYearStart: Int
)
