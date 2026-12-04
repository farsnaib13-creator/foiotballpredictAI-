package com.example.footballpredict.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "fixtures")
data class FixtureEntity(
    @PrimaryKey val id: Int,
    val matchweek: Int,
    val homeTeamId: Int,
    val awayTeamId: Int,
    val kickoffTimestamp: Long, // Monotonic kickoff time
    val homeScore: Int? = null,
    val awayScore: Int? = null,
    val isFinished: Boolean = false,
    val isCanceled: Boolean = false
)
