package com.vilync.ophthalmicerp.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.vilync.ophthalmicerp.data.entity.ProductCategoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductCategoryDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(category: ProductCategoryEntity): Long

    @Query("SELECT * FROM product_categories WHERE isActive = 1 ORDER BY name ASC")
    fun getAllActive(): Flow<List<ProductCategoryEntity>>

    @Query("SELECT COUNT(*) FROM product_categories WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name))")
    suspend fun countByName(name: String): Int

    @Query("SELECT * FROM product_categories WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
    suspend fun getByName(name: String): ProductCategoryEntity?
}
