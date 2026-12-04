package com.example.footballpredict.admin.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "used_topups")
data class UsedTopupEntity(
    @PrimaryKey val topupId: String,
    val addCount: Int,
    val redeemedAt: Long = System.currentTimeMillis()
)
