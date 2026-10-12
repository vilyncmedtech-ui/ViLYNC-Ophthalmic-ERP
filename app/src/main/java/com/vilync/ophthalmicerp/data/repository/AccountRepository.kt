package com.vilync.ophthalmicerp.data.repository

import com.vilync.ophthalmicerp.data.dao.AccountDao
import com.vilync.ophthalmicerp.data.entity.AccountEntity
import kotlinx.coroutines.flow.Flow

class AccountRepository(
    private val accountDao: AccountDao
) {

    suspend fun insertAccount(account: AccountEntity): Long {
        return accountDao.insertAccount(account)
    }

    suspend fun updateAccount(account: AccountEntity) {
        accountDao.updateAccount(account)
    }

    fun getAllActiveAccounts(): Flow<List<AccountEntity>> {
        return accountDao.getAllActiveAccounts()
    }

    suspend fun getAccountById(id: Long): AccountEntity? {
        return accountDao.getAccountById(id)
    }

    fun getAccountsByType(type: String): Flow<List<AccountEntity>> {
        return accountDao.getAccountsByType(type)
    }

    suspend fun initializeDefaultAccounts() {
        if (!accountDao.accountExistsByName("Main Cash")) {
            insertAccount(AccountEntity(name = "Main Cash", type = "CASH", initialBalance = 0.0))
        }
        if (!accountDao.accountExistsByName("Main Bank Account")) {
            insertAccount(AccountEntity(name = "Main Bank Account", type = "BANK", initialBalance = 0.0))
        }

        // Initialize Expense Accounts
        val expenseHeads = listOf(
            // EMPLOYEE & STAFF
            "Salary & Wages", "Staff Incentives", "Staff Welfare",
            // OFFICE & ADMINISTRATION
            "Office Rent", "Electricity", "Phone & Internet", "Office Expenses", "Repair & Maintenance",
            // SALES & MARKETING
            "Marketing", "Sales Promotion", "Customer/Doctor Meeting", "Exhibition & Conference",
            // TRAVEL & VEHICLE
            "Travel & Conveyance", "Fuel & Vehicle", "Parking & Toll",
            // LOGISTICS & DELIVERY
            "Courier & Freight", "Packing & Delivery",
            // PROFESSIONAL & COMPLIANCE
            "Professional Fees", "Accounting/CA Fees", "Legal Fees", "Taxes & Govt. Fees", "Insurance",
            // FINANCE & OTHER
            "Bank Charges", "Interest & Finance", "Miscellaneous"
        )

        expenseHeads.forEach { name ->
            if (!accountDao.accountExistsByName(name)) {
                insertAccount(AccountEntity(name = name, type = "EXPENSE"))
            }
        }
    }
}
