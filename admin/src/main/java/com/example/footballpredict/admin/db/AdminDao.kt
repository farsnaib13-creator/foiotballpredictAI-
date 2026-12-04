package com.example.footballpredict.admin.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AdminDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: AdminUserEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPrediction(prediction: AdminPredictionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMatchResults(results: List<AdminMatchResultEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsedTopup(topup: UsedTopupEntity)

    @Query("SELECT * FROM used_topups WHERE topupId = :topupId")
    suspend fun getUsedTopup(topupId: String): UsedTopupEntity?

    @Query("SELECT * FROM used_topups")
    fun getAllUsedTopups(): Flow<List<UsedTopupEntity>>

    @Query("SELECT SUM(addCount) FROM used_topups")
    fun getTotalTopupLicenses(): Flow<Int?>

    @Query("SELECT * FROM admin_users ORDER BY registeredAtTimestamp DESC")
    fun getAllUsers(): Flow<List<AdminUserEntity>>

    @Query("SELECT * FROM admin_predictions ORDER BY submittedAtTimestamp DESC")
    fun getAllPredictions(): Flow<List<AdminPredictionEntity>>

    @Query("SELECT * FROM admin_predictions WHERE matchweek = :matchweek ORDER BY submittedAtTimestamp DESC")
    fun getPredictionsForMatchweek(matchweek: Int): Flow<List<AdminPredictionEntity>>

    @Query("SELECT * FROM admin_match_results WHERE matchweek = :matchweek")
    fun getMatchResultsForMatchweek(matchweek: Int): Flow<List<AdminMatchResultEntity>>

    @Query("SELECT * FROM admin_match_results")
    suspend fun getAllMatchResults(): List<AdminMatchResultEntity>

    @Query("DELETE FROM admin_predictions WHERE matchweek = :matchweek")
    suspend fun deletePredictionsForMatchweek(matchweek: Int)
}
