package com.vilync.ophthalmicerp.feature.sales.challan.presentation

import com.vilync.ophthalmicerp.data.entity.InventoryUnitEntity
import com.vilync.ophthalmicerp.feature.master.party.model.PartyMaster
import com.vilync.ophthalmicerp.feature.master.product.model.ProductMaster

data class NewChallanUiState(

    val customers: List<PartyMaster> = emptyList(),
    val selectedCustomer: PartyMaster? = null,

    val challanNumber: String = "",
    val challanDate: String = "",
    val financialYearStart: Int = 0,
    val asLibrary: Boolean = false,
    val remarks: String = "",

    val serialQuery: String = "",
    val serialMatches: List<InventoryUnitEntity> = emptyList(),
    val isSearchingSerial: Boolean = false,

    val products: List<ProductMaster> = emptyList(),
    val selectedProduct: ProductMaster? = null,
    val selectedPower: String = "",
    val manualQuantity: String = "1",
    val isSerialApplicable: Boolean = true,

    val rate: String = "",
    val gstPercent: String = "",

    val items: List<NewChallanItemUi> = emptyList(),

    val isSaving: Boolean = false,
    val savedChallanId: Long? = null,

    val isEditMode: Boolean = false,
    val editingChallanId: Long? = null,
    val isLoading: Boolean = false,

    val errorMessage: String? = null,
    val successMessage: String? = null
)

data class NewChallanItemUi(
    val localId: Long,
    val inventoryUnitId: Long?,
    val productId: Long,
    val productName: String,
    val serialNumber: String?,
    val power: String = "",
    val batchNumber: String = "",
    val expiryDate: String = "",
    val quantity: Int = 1,
    val rate: Double = 0.0,
    val gstPercent: Double = 0.0,
    val isSerialApplicable: Boolean = true,
    val isEditingRate: Boolean = false,
    val tempRate: String = ""
)
