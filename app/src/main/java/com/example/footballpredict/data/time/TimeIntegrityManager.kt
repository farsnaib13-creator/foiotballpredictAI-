package com.example.footballpredict.data.time

import android.content.Context
import android.os.SystemClock
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

private val Context.timeDataStore by preferencesDataStore(name = "time_integrity_prefs")

class TimeIntegrityManager(private val context: Context) {

    private val KEY_ANCHOR_SYSTEM_TIME = longPreferencesKey("anchor_system_time")
    private val KEY_ANCHOR_ELAPSED_REALTIME = longPreferencesKey("anchor_elapsed_realtime")
    private val KEY_LAST_MONOTONIC_TIME = longPreferencesKey("last_monotonic_time")

    companion object {
        // Exactly 3 hours before first match kickoff in GMT+3 (3 * 60 * 60 * 1000L ms)
        const val LOCK_OFFSET_MS = - (3 * 60 * 60 * 1000L)
    }

    init {
        initOrUpdateAnchors()
    }

    private fun initOrUpdateAnchors() {
        runBlocking {
            val prefs = context.timeDataStore.data.first()
            val savedAnchorSystemTime = prefs[KEY_ANCHOR_SYSTEM_TIME] ?: 0L
            val savedAnchorElapsedRealtime = prefs[KEY_ANCHOR_ELAPSED_REALTIME] ?: 0L
            val savedLastMonotonicTime = prefs[KEY_LAST_MONOTONIC_TIME] ?: 0L

            val currentElapsedRealtime = SystemClock.elapsedRealtime()
            val currentSystemTime = System.currentTimeMillis()

            if (savedAnchorSystemTime == 0L || currentElapsedRealtime < savedAnchorElapsedRealtime) {
                val initialAnchor = if (savedLastMonotonicTime > currentSystemTime) savedLastMonotonicTime else currentSystemTime
                context.timeDataStore.edit { p ->
                    p[KEY_ANCHOR_SYSTEM_TIME] = initialAnchor
                    p[KEY_ANCHOR_ELAPSED_REALTIME] = currentElapsedRealtime
                    p[KEY_LAST_MONOTONIC_TIME] = initialAnchor
                }
            } else {
                val elapsedSinceAnchor = currentElapsedRealtime - savedAnchorElapsedRealtime
                val calculatedMonotonicTime = savedAnchorSystemTime + elapsedSinceAnchor
                val finalMonotonicTime = maxOf(calculatedMonotonicTime, savedLastMonotonicTime)

                context.timeDataStore.edit { p ->
                    p[KEY_LAST_MONOTONIC_TIME] = finalMonotonicTime
                }
            }
        }
    }

    fun getCurrentMonotonicTime(): Long {
        return runBlocking {
            val prefs = context.timeDataStore.data.first()
            val anchorSystemTime = prefs[KEY_ANCHOR_SYSTEM_TIME] ?: System.currentTimeMillis()
            val anchorElapsedRealtime = prefs[KEY_ANCHOR_ELAPSED_REALTIME] ?: SystemClock.elapsedRealtime()
            val lastMonotonicTime = prefs[KEY_LAST_MONOTONIC_TIME] ?: System.currentTimeMillis()

            val currentElapsed = SystemClock.elapsedRealtime()
            val elapsedDelta = currentElapsed - anchorElapsedRealtime

            val calculatedTime = anchorSystemTime + elapsedDelta
            val finalTime = maxOf(calculatedTime, lastMonotonicTime)

            context.timeDataStore.edit { p ->
                p[KEY_LAST_MONOTONIC_TIME] = finalTime
            }

            finalTime
        }
    }

    /**
     * Calculates the lock deadline for a gameweek: exactly 3 hours before first match kickoff in GMT+3.
     */
    fun getGameweekLockDeadline(firstMatchKickoffTimestamp: Long): Long {
        return firstMatchKickoffTimestamp + LOCK_OFFSET_MS
    }

    fun isGameweekLocked(firstMatchKickoffTimestamp: Long): Boolean {
        val deadline = getGameweekLockDeadline(firstMatchKickoffTimestamp)
        return getCurrentMonotonicTime() >= deadline
    }

    fun getRemainingTimeUntilGameweekLock(firstMatchKickoffTimestamp: Long): Long {
        val deadline = getGameweekLockDeadline(firstMatchKickoffTimestamp)
        val currentMonotonic = getCurrentMonotonicTime()
        return maxOf(0L, deadline - currentMonotonic)
    }

    fun isPredictionLocked(kickoffTimestamp: Long): Boolean {
        return getCurrentMonotonicTime() >= kickoffTimestamp
    }
}
