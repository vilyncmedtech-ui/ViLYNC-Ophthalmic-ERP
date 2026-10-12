package com.vilync.ophthalmicerp.feature.product.data

import com.vilync.ophthalmicerp.data.dao.ProductCategoryDao
import com.vilync.ophthalmicerp.data.entity.ProductCategoryEntity
import kotlinx.coroutines.flow.Flow

class ProductCategoryRepository(
    private val categoryDao: ProductCategoryDao
) {

    fun getAllActiveCategories(): Flow<List<ProductCategoryEntity>> =
        categoryDao.getAllActive()

    suspend fun addCategory(name: String): Long {
        val normalized = name.trim()
        if (normalized.isBlank()) return -1L
        
        val existingCount = categoryDao.countByName(normalized)
        if (existingCount > 0) return -2L // Duplicate
        
        return categoryDao.insert(
            ProductCategoryEntity(name = normalized)
        )
    }
    
    suspend fun getCategoryByName(name: String): ProductCategoryEntity? =
        categoryDao.getByName(name)
}
