package com.example.footballpredict.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "participant_predictions")
data class ParticipantPredictionEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val matchweek: Int,
    val username: String,
    val deviceId: String,
    val predictionsJson: String,
    val isSharedToAdmin: Boolean = false,
    val submittedAtTimestamp: Long = System.currentTimeMillis()
)
