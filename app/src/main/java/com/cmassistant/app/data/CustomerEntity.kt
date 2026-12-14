package com.cmassistant.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 客户实体：完整映射《客户信息模板.xlsx》44列核心维度。
 * 以 customerCode（客户编码/零售许可证号）为主键，支持重新导入 Excel 时去重更新，
 * 同时保护用户手动补全的真实手机号（patchedPhone）和现场校准坐标（coordCalibrated）。
 */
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
    val displayPhone: String
        get() = patchedPhone.ifBlank { maskedPhone }

    val hasRealPhone: Boolean
        get() = patchedPhone.isNotBlank() && !patchedPhone.contains("*")

    val hasValidCoord: Boolean
        get() = gcjLat in 3.0..54.0 && gcjLng in 73.0..136.0
}
