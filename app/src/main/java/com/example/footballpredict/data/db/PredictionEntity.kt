package com.example.footballpredict.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "predictions")
data class PredictionEntity(
    @PrimaryKey val fixtureId: Int,
    val predictedHomeScore: Int,
    val predictedAwayScore: Int,
    val isSubmitted: Boolean = true,
    val pointsEarned: Int = 0
)
