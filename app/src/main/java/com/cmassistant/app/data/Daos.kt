package com.cmassistant.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerDao {

    @Query("SELECT * FROM customers ORDER BY routeLine ASC, companyName ASC")
    fun observeAll(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers")
    suspend fun getAllOnce(): List<CustomerEntity>

    @Query("SELECT * FROM customers WHERE customerCode = :code LIMIT 1")
    suspend fun getByCode(code: String): CustomerEntity?

    @Query("SELECT COUNT(*) FROM customers")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(list: List<CustomerEntity>)

    @Transaction
    suspend fun mergeImported(imported: List<CustomerEntity>): Pair<Int, Int> {
        var added = 0
        var updated = 0
        val toSave = imported.map { incoming ->
            val existing = getByCode(incoming.customerCode)
            if (existing == null) {
                added++
                incoming
            } else {
                updated++
                incoming.copy(
                    patchedPhone = existing.patchedPhone,
                    gcjLng = if (existing.coordCalibrated) existing.gcjLng else incoming.gcjLng,
                    gcjLat = if (existing.coordCalibrated) existing.gcjLat else incoming.gcjLat,
                    coordCalibrated = existing.coordCalibrated
                )
            }
        }
        upsertAll(toSave)
        return added to updated
    }

    @Query("UPDATE customers SET patchedPhone = :phone, updatedAt = :ts WHERE customerCode = :code")
    suspend fun updatePatchedPhone(code: String, phone: String, ts: Long = System.currentTimeMillis())

    @Query("UPDATE customers SET gcjLng = :lng, gcjLat = :lat, coordCalibrated = 1, updatedAt = :ts WHERE customerCode = :code")
    suspend fun updateCalibratedCoord(code: String, lng: Double, lat: Double, ts: Long = System.currentTimeMillis())

    @Query("DELETE FROM customers WHERE customerCode = :code")
    suspend fun deleteByCode(code: String)

    @Query("DELETE FROM customers WHERE customerCode IN (:codes)")
    suspend fun deleteByCodes(codes: List<String>)
}

@Dao
interface PhotoDao {

    @Query("SELECT * FROM customer_photos ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PhotoEntity>>

    @Query("SELECT * FROM customer_photos WHERE customerCode IN (:codes)")
    suspend fun getByCustomerCodes(codes: List<String>): List<PhotoEntity>

    @Insert
    suspend fun insert(photo: PhotoEntity): Long

    @Query("UPDATE customer_photos SET category = :newCategory, filePath = :newFilePath, relativePath = :newRelPath WHERE id = :photoId")
    suspend fun updateCategoryAndPath(photoId: Long, newCategory: String, newFilePath: String, newRelPath: String)

    @Query("DELETE FROM customer_photos WHERE id = :photoId")
    suspend fun deleteById(photoId: Long)
}
