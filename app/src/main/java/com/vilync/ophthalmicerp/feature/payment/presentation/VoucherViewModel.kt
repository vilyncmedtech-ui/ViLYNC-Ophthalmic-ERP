package com.vilync.ophthalmicerp.feature.payment.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vilync.ophthalmicerp.data.dao.FinancialTransactionRow
import com.vilync.ophthalmicerp.data.entity.AccountEntity
import com.vilync.ophthalmicerp.data.repository.AccountRepository
import com.vilync.ophthalmicerp.data.repository.FinancialTransactionRepository
import com.vilync.ophthalmicerp.feature.payment.domain.VoucherEntry
import com.vilync.ophthalmicerp.feature.payment.domain.VoucherType
import com.vilync.ophthalmicerp.feature.payment.logic.FinancialTransactionUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

import androidx.lifecycle.ViewModelProvider

import com.vilync.ophthalmicerp.feature.payment.domain.ExpenseCategory
import com.vilync.ophthalmicerp.feature.payment.domain.ExpenseCategoryRegistry

data class VoucherUiState(
    val isLoading: Boolean = false,
    val accounts: List<AccountEntity> = emptyList(),
    
    // Form
    val id: Long = 0L,
    val documentNumber: String? = null,
    val isEditMode: Boolean = false,
    
    val selectedType: VoucherType = VoucherType.GENERAL_EXPENSE,
    val date: String = "",
    val amount: String = "",
    val sourceAccountId: Long = 0L,
    val targetAccountId: Long = 0L,
    val reference: String = "",
    val remarks: String = "",
    
    // Expense Category selection state
    val showExpenseCategoryPicker: Boolean = false,
    val selectedExpenseCategory: ExpenseCategory? = null,

    // Delete confirmation state
    val showDeleteConfirmation: Boolean = false,

    // Masters for selection
    val paymentAccounts: List<AccountEntity> = emptyList(),
    val targetAccounts: List<AccountEntity> = emptyList(),
    
    // History
    val vouchers: List<FinancialTransactionRow> = emptyList(),

    val isSaving: Boolean = false,
    val saveSuccess: Boolean = false,
    val successMessage: String? = null,
    val errorMessage: String? = null
)

class VoucherViewModel(
    private val transactionUseCase: FinancialTransactionUseCase,
    private val accountRepository: AccountRepository,
    private val transactionRepository: FinancialTransactionRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(VoucherUiState())
    val uiState: StateFlow<VoucherUiState> = _uiState.asStateFlow()

    init {
        val today = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date())
        _uiState.update { it.copy(date = today) }
        loadMasters()
        loadVouchers()
    }

    private fun loadMasters() {
        viewModelScope.launch {
            accountRepository.initializeDefaultAccounts()
            accountRepository.getAllActiveAccounts().collect { allAccounts ->
                _uiState.update { it.copy(accounts = allAccounts) }
                updateFilterableAccounts()
            }
        }
    }

    fun loadVouchers() {
        viewModelScope.launch {
            transactionRepository.getAllTransactionRows().collect { rows ->
                // Filter rows that are internal vouchers (partyId is null)
                val voucherRows = rows.filter { it.transaction.partyId == null && it.transaction.type != "OPENING_BALANCE" }
                
                // Group by documentNumber and pick the "Source" side for display
                // Source side types as defined in saveVoucher: 
                // GENERAL_EXPENSE, CAPITAL_IN, LOAN_IN, LOAN_OUT, CONTRA_OUT
                val sourceTypes = setOf("GENERAL_EXPENSE", "CAPITAL_IN", "LOAN_IN", "LOAN_OUT", "CONTRA_OUT")
                
                val userVouchers = voucherRows.filter { it.transaction.type in sourceTypes }
                
                _uiState.update { it.copy(vouchers = userVouchers) }
            }
        }
    }

    fun updateType(type: VoucherType) {
        _uiState.update { it.copy(selectedType = type, sourceAccountId = 0L, targetAccountId = 0L) }
        updateFilterableAccounts()
    }

    private fun updateFilterableAccounts() {
        val state = _uiState.value
        val all = state.accounts
        
        val payment = all.filter { it.type == "CASH" || it.type == "BANK" }
        val target = when (state.selectedType) {
            VoucherType.GENERAL_EXPENSE -> all.filter { it.type == "EXPENSE" }
            VoucherType.CAPITAL_CONTRIBUTION -> all.filter { it.type == "CAPITAL" }
            VoucherType.LOAN_RECEIVED -> all.filter { it.type == "LIABILITY" }
            VoucherType.LOAN_REPAYMENT -> all.filter { it.type == "LIABILITY" }
            VoucherType.BANK_TRANSFER -> all.filter { it.type == "CASH" || it.type == "BANK" }
        }
        
        _uiState.update { it.copy(paymentAccounts = payment, targetAccounts = target) }
    }

    fun updateDate(value: String) { _uiState.update { it.copy(date = value) } }
    fun updateAmount(value: String) { _uiState.update { it.copy(amount = value) } }
    fun updateSourceAccount(id: Long) { _uiState.update { it.copy(sourceAccountId = id) } }
    fun updateTargetAccount(id: Long) { _uiState.update { it.copy(targetAccountId = id) } }
    fun updateReference(value: String) { _uiState.update { it.copy(reference = value) } }
    fun updateRemarks(value: String) { _uiState.update { it.copy(remarks = value) } }

    fun setShowExpenseCategoryPicker(show: Boolean) {
        _uiState.update { it.copy(showExpenseCategoryPicker = show, selectedExpenseCategory = null) }
    }

    fun selectExpenseCategory(category: ExpenseCategory) {
        _uiState.update { it.copy(selectedExpenseCategory = category) }
    }

    fun clearExpenseCategory() {
        _uiState.update { it.copy(selectedExpenseCategory = null) }
    }

    fun setShowDeleteConfirmation(show: Boolean) {
        _uiState.update { it.copy(showDeleteConfirmation = show) }
    }

    fun deleteVoucher() {
        val state = _uiState.value
        val docNo = state.documentNumber ?: return
        
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            try {
                transactionUseCase.deleteVoucher(docNo)
                _uiState.update { it.copy(isSaving = false, showDeleteConfirmation = false, saveSuccess = true, successMessage = "Voucher deleted successfully") }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, showDeleteConfirmation = false, errorMessage = e.message) }
            }
        }
    }

    fun resetForm() {
        val today = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date())
        _uiState.update { 
            VoucherUiState(
                accounts = it.accounts,
                date = today,
                vouchers = it.vouchers
            )
        }
        updateFilterableAccounts()
    }

    fun loadForEdit(transactionId: Long) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, isEditMode = true) }
            val tx = transactionRepository.getTransactionById(transactionId)
            if (tx != null) {
                val type = when(tx.type) {
                    "GENERAL_EXPENSE" -> VoucherType.GENERAL_EXPENSE
                    "CAPITAL_IN" -> VoucherType.CAPITAL_CONTRIBUTION
                    "LOAN_IN" -> VoucherType.LOAN_RECEIVED
                    "LOAN_OUT" -> VoucherType.LOAN_REPAYMENT
                    "CONTRA_OUT" -> VoucherType.BANK_TRANSFER
                    else -> VoucherType.GENERAL_EXPENSE
                }
                
                _uiState.update { 
                    it.copy(
                        isLoading = false,
                        id = tx.id,
                        documentNumber = tx.documentNumber,
                        selectedType = type,
                        date = tx.transactionDate,
                        amount = tx.amount.toString(),
                        sourceAccountId = tx.accountId,
                        targetAccountId = tx.targetAccountId ?: 0L,
                        reference = tx.referenceNumber,
                        remarks = tx.remarks
                    )
                }
                updateFilterableAccounts()
            }
        }
    }

    fun save(fyStart: Int) {
        val state = _uiState.value
        if (state.sourceAccountId == 0L || state.targetAccountId == 0L || state.amount.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Please fill mandatory fields") }
            return
        }
        
        if (state.sourceAccountId == state.targetAccountId) {
            _uiState.update { it.copy(errorMessage = "Source and Target accounts cannot be same") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            try {
                val voucher = VoucherEntry(
                    id = state.id,
                    documentNumber = state.documentNumber,
                    type = state.selectedType,
                    date = state.date,
                    amount = state.amount.toDoubleOrNull() ?: 0.0,
                    sourceAccountId = state.sourceAccountId,
                    targetAccountId = state.targetAccountId,
                    reference = state.reference,
                    remarks = state.remarks,
                    financialYearStart = fyStart
                )
                transactionUseCase.saveVoucher(voucher)
                _uiState.update { it.copy(isSaving = false, saveSuccess = true, successMessage = "Voucher saved successfully") }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, errorMessage = e.message) }
            }
        }
    }

    fun clearSuccess() { _uiState.update { it.copy(saveSuccess = false) } }
    fun clearError() { _uiState.update { it.copy(errorMessage = null) } }
}

class VoucherViewModelFactory(
    private val transactionUseCase: FinancialTransactionUseCase,
    private val accountRepository: AccountRepository,
    private val transactionRepository: FinancialTransactionRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return VoucherViewModel(transactionUseCase, accountRepository, transactionRepository) as T
    }
}
