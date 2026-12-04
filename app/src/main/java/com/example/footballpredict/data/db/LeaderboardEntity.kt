package com.example.footballpredict.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "participant_leaderboard")
data class LeaderboardEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val matchweek: Int,
    val username: String,
    val deviceId: String,
    val points: Int,
    val exactScores: Int,
    val marginScores: Int = 0,
    val outcomeScores: Int = 0
)
