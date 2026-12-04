package com.example.footballpredict.admin.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "admin_predictions")
data class AdminPredictionEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val deviceId: String,
    val username: String,
    val matchweek: Int,
    val predictionsJson: String,
    val submittedAtTimestamp: Long = System.currentTimeMillis(),
    val baseUsername: String = username,
    val isDuplicateUsername: Boolean = false
)
