package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackerDao {
    @Query("SELECT * FROM tracked_products ORDER BY createdAt DESC")
    fun observeProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM tracked_products WHERE id = :id LIMIT 1")
    fun observeProductById(id: String): Flow<ProductEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProduct(product: ProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProducts(products: List<ProductEntity>)

    @Query("DELETE FROM tracked_products WHERE id = :id")
    suspend fun deleteProductById(id: String)

    @Query("DELETE FROM tracked_products")
    suspend fun clearProducts()

    @Transaction
    suspend fun replaceAllProducts(products: List<ProductEntity>) {
        clearProducts()
        if (products.isNotEmpty()) {
            upsertProducts(products)
        }
    }

    @Query("SELECT * FROM alert_events ORDER BY createdAt DESC")
    fun observeAlerts(): Flow<List<AlertEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlert(alert: AlertEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlerts(alerts: List<AlertEntity>)

    @Query("DELETE FROM alert_events")
    suspend fun clearAlerts()

    @Transaction
    suspend fun replaceAllAlerts(alerts: List<AlertEntity>) {
        clearAlerts()
        if (alerts.isNotEmpty()) {
            upsertAlerts(alerts)
        }
    }
}
