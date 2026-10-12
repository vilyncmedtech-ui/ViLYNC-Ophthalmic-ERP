package com.vilync.ophthalmicerp.feature.purchase.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.vilync.ophthalmicerp.data.repository.PurchaseRepository
import com.vilync.ophthalmicerp.feature.product.data.ProductCategoryRepository
import com.vilync.ophthalmicerp.feature.master.product.data.ProductMasterRepository

class AddPurchaseItemViewModelFactory(
    private val productRepository: ProductMasterRepository,
    private val purchaseRepository: PurchaseRepository,
    private val categoryRepository: ProductCategoryRepository
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(
        modelClass: Class<T>
    ): T {
        if (modelClass.isAssignableFrom(AddPurchaseItemViewModel::class.java)) {
            return AddPurchaseItemViewModel(
                productRepository = productRepository,
                purchaseRepository = purchaseRepository,
                categoryRepository = categoryRepository
            ) as T
        }

        throw IllegalArgumentException(
            "Unknown ViewModel class: ${modelClass.name}"
        )
    }
}
