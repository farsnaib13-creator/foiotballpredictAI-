package com.example.footballpredict.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class FixtureWithTeams(
    val fixtureId: Int,
    val matchweek: Int,
    val homeTeamId: Int,
    val homeTeamName: String,
    val homeTeamShort: String,
    val homeLogoUrl: String,
    val awayTeamId: Int,
    val awayTeamName: String,
    val awayTeamShort: String,
    val awayLogoUrl: String,
    val kickoffTimestamp: Long,
    val homeScore: Int?,
    val awayScore: Int?,
    val isFinished: Boolean,
    val isCanceled: Boolean,
    val predictedHomeScore: Int?,
    val predictedAwayScore: Int?,
    val pointsEarned: Int?
)

@Dao
interface FootballDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTeams(teams: List<TeamEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFixtures(fixtures: List<FixtureEntity>)

    @Query("DELETE FROM fixtures WHERE matchweek = :matchweek")
    suspend fun deleteFixturesForMatchweek(matchweek: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPrediction(prediction: PredictionEntity)

    @Query("DELETE FROM predictions")
    suspend fun clearAllDraftPredictions()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLeaderboardEntries(entries: List<LeaderboardEntity>)

    @Query("DELETE FROM participant_leaderboard WHERE matchweek = :matchweek")
    suspend fun deleteLeaderboardForMatchweek(matchweek: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertParticipantPredictions(entries: List<ParticipantPredictionEntity>)

    @Query("DELETE FROM participant_predictions WHERE matchweek = :matchweek AND LOWER(username) = LOWER(:username)")
    suspend fun deleteParticipantPredictionForUser(matchweek: Int, username: String)

    @Query("DELETE FROM participant_predictions WHERE matchweek = :matchweek")
    suspend fun deleteParticipantPredictionsForMatchweek(matchweek: Int)

    @Query("DELETE FROM participant_predictions")
    suspend fun clearAllParticipantPredictions()

    @Query("DELETE FROM participant_predictions WHERE id = :id")
    suspend fun deleteParticipantPrediction(id: Int)

    @Query("SELECT * FROM participant_predictions WHERE id = :id LIMIT 1")
    suspend fun getParticipantPredictionById(id: Int): ParticipantPredictionEntity?

    @Query("UPDATE participant_predictions SET isSharedToAdmin = 1 WHERE id IN (:ids)")
    suspend fun markParticipantPredictionsShared(ids: List<Int>)

    @Query("UPDATE participant_predictions SET isSharedToAdmin = 1 WHERE matchweek = :matchweek AND deviceId = :deviceId")
    suspend fun markAllDevicePredictionsShared(matchweek: Int, deviceId: String)

    @Query("UPDATE participant_predictions SET isSharedToAdmin = 1 WHERE matchweek = :matchweek")
    suspend fun markAllMatchweekPredictionsShared(matchweek: Int)

    @Query("SELECT * FROM participant_predictions WHERE matchweek = :matchweek ORDER BY submittedAtTimestamp DESC, username ASC")
    fun getParticipantPredictions(matchweek: Int): Flow<List<ParticipantPredictionEntity>>

    @Query("UPDATE fixtures SET homeScore = :homeScore, awayScore = :awayScore, isFinished = :isFinished, isCanceled = :isCanceled WHERE id = :fixtureId")
    suspend fun updateFixtureResult(
        fixtureId: Int,
        homeScore: Int?,
        awayScore: Int?,
        isFinished: Boolean = true,
        isCanceled: Boolean = false
    )

    @Query("UPDATE predictions SET pointsEarned = :pointsEarned WHERE fixtureId = :fixtureId")
    suspend fun updatePredictionPoints(fixtureId: Int, pointsEarned: Int)

    @Query("SELECT * FROM teams ORDER BY points DESC, (goalsFor - goalsAgainst) DESC, goalsFor DESC")
    fun getStandings(): Flow<List<TeamEntity>>

    @Query("""
        SELECT 
            f.id AS fixtureId,
            f.matchweek AS matchweek,
            ht.id AS homeTeamId,
            ht.name AS homeTeamName,
            ht.shortName AS homeTeamShort,
            ht.logoUrl AS homeLogoUrl,
            at.id AS awayTeamId,
            at.name AS awayTeamName,
            at.shortName AS awayTeamShort,
            at.logoUrl AS awayLogoUrl,
            f.kickoffTimestamp AS kickoffTimestamp,
            f.homeScore AS homeScore,
            f.awayScore AS awayScore,
            f.isFinished AS isFinished,
            f.isCanceled AS isCanceled,
            p.predictedHomeScore AS predictedHomeScore,
            p.predictedAwayScore AS predictedAwayScore,
            p.pointsEarned AS pointsEarned
        FROM fixtures f
        JOIN teams ht ON f.homeTeamId = ht.id
        JOIN teams at ON f.awayTeamId = at.id
        LEFT JOIN predictions p ON f.id = p.fixtureId
        WHERE f.matchweek = :matchweek
        ORDER BY f.kickoffTimestamp ASC
    """)
    fun getFixturesForMatchweek(matchweek: Int): Flow<List<FixtureWithTeams>>

    @Query("SELECT DISTINCT matchweek FROM fixtures ORDER BY matchweek ASC")
    fun getMatchweeks(): Flow<List<Int>>

    @Query("SELECT SUM(pointsEarned) FROM predictions")
    fun getTotalUserPoints(): Flow<Int?>

    @Query("SELECT * FROM participant_leaderboard WHERE matchweek = :matchweek ORDER BY points DESC, exactScores DESC, marginScores DESC, outcomeScores DESC")
    fun getLeaderboardForMatchweek(matchweek: Int): Flow<List<LeaderboardEntity>>

    @Query("SELECT id, matchweek, username, deviceId, SUM(points) as points, SUM(exactScores) as exactScores, SUM(marginScores) as marginScores, SUM(outcomeScores) as outcomeScores FROM participant_leaderboard GROUP BY username, deviceId ORDER BY points DESC, exactScores DESC, marginScores DESC, outcomeScores DESC")
    fun getOverallLeaderboard(): Flow<List<LeaderboardEntity>>
}
