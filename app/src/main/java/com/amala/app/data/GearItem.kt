package com.amala.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** One item in the local Gear Locker. No third-party measurement data is included. */
@Entity(tableName = "gear_items")
data class GearItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val typeKey: String,
    val deviceId: String? = null,
    val deviceTypeName: String? = null,
    val photoPath: String? = null,
    val purchaseDateMillis: Long? = null,
    val notes: String = "",
    val linkedPreset: String = "FLAT",
    val createdAt: Long = System.currentTimeMillis(),
)
