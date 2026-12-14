package com.cmassistant.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object PhotoCategories {
    const val COUNTER = "柜台"
    const val MACHINE = "机器"
    const val RECEIPT = "小票"
    const val SCANNER = "扫码枪"
    const val OTHER = "门头/其他"

    val ALL = listOf(COUNTER, MACHINE, RECEIPT, SCANNER, OTHER)
}

@Entity(
    tableName = "customer_photos",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["customerCode"],
            childColumns = ["customerCode"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("customerCode"), Index("category")]
)
data class PhotoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val customerCode: String,
    val category: String,
    val filePath: String,
    val relativePath: String,
    val note: String = "",
    val hasWatermark: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)
