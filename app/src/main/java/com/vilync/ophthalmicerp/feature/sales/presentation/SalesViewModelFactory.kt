package com.vilync.ophthalmicerp.feature.sales.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.vilync.ophthalmicerp.data.repository.ChallanRepository
import com.vilync.ophthalmicerp.data.repository.DocumentNumberingRepository
import com.vilync.ophthalmicerp.data.repository.InventoryRepository
import com.vilync.ophthalmicerp.data.repository.ProductRepository
import com.vilync.ophthalmicerp.data.repository.SalesRepository
import com.vilync.ophthalmicerp.data.repository.SampleIssueRepository
import com.vilync.ophthalmicerp.feature.product.data.ProductCategoryRepository
import com.vilync.ophthalmicerp.feature.master.party.data.PartyRepository
import com.vilync.ophthalmicerp.feature.companyprofile.data.CompanyProfileDao

class SalesViewModelFactory(
    private val salesRepository: SalesRepository,
    private val partyRepository: PartyRepository,
    private val productRepository: ProductRepository,
    private val inventoryRepository: InventoryRepository,
    private val challanRepository: ChallanRepository,
    private val sampleIssueRepository: SampleIssueRepository,
    private val categoryRepository: ProductCategoryRepository,
    private val numberingRepository: DocumentNumberingRepository,
    private val editSaleId: Long? = null,
    private val companyProfileDao: CompanyProfileDao
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SalesViewModel::class.java)) {
            return SalesViewModel(
                salesRepository = salesRepository,
                partyRepository = partyRepository,
                productRepository = productRepository,
                inventoryRepository = inventoryRepository,
                challanRepository = challanRepository,
                sampleIssueRepository = sampleIssueRepository,
                categoryRepository = categoryRepository,
                numberingRepository = numberingRepository,
                editSaleId = editSaleId,
                companyProfileDao = companyProfileDao
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
