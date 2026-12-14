package com.cmassistant.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "customers")
data class CustomerEntity(
    @PrimaryKey val customerCode: String,
    val licenseNo: String,
    val companyName: String,
    val shopName: String,
    val ownerName: String,
    val maskedPhone: String,
    val patchedPhone: String = "",
    val address: String,
    val tierCode: String = "",
    val tierName: String = "",
    val terminalType: String = "普通终端",
    val marketType: String = "农网",
    val businessType: String = "便利店",
    val routeLine: String = "",
    val orderBatch: String = "",
    val creditLevel: String = "",
    val creditScore: String = "",
    val licenseStatus: String = "有效",
    val longTermInactive: Boolean = false,
    val wgsLng: Double = 0.0,
    val wgsLat: Double = 0.0,
    val gcjLng: Double = 0.0,
    val gcjLat: Double = 0.0,
    val coordCalibrated: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
) {
    /** 主标题：优先展示企业（字号）名称 */
    val displayName: String
        get() = companyName.ifBlank { shopName.ifBlank { customerCode } }

    /** 副标题：店铺门头名称 */
    val displayShopSubtitle: String
        get() = if (shopName.isNotBlank()) "门头：$shopName" else ""

    val displayPhone: String
        get() = patchedPhone.ifBlank { maskedPhone }

    val hasRealPhone: Boolean
        get() = patchedPhone.isNotBlank() && !patchedPhone.contains("*")

    val hasValidCoord: Boolean
        get() = gcjLat in 3.0..54.0 && gcjLng in 73.0..136.0
}
