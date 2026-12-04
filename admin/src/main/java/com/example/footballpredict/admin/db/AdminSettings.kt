package com.example.footballpredict.admin.db

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.util.UUID

private val Context.adminSettingsDataStore by preferencesDataStore(name = "unbeaten_admin_settings")

object AdminSettings {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val KEY_MATCHWEEK = intPreferencesKey("selected_matchweek")
    private val KEY_BATCH_ID = stringPreferencesKey("current_batch_id")
    private val KEY_IS_LOCKED = booleanPreferencesKey("is_matchweek_locked")
    private val KEY_LOCKED_AT = longPreferencesKey("locked_at_timestamp")
    private val KEY_ALL_PICKS_SHARED = booleanPreferencesKey("is_all_picks_shared")
    private val KEY_ADMIN_PASSCODE_HASH = stringPreferencesKey("admin_passcode_hash")

    @Volatile
    private var appContext: Context? = null

    private val _selectedMatchweek = MutableStateFlow(11)
    val selectedMatchweek: StateFlow<Int> = _selectedMatchweek.asStateFlow()

    private val _currentBatchId = MutableStateFlow("mw_11_init")
    val currentBatchId: StateFlow<String> = _currentBatchId.asStateFlow()

    private val _isMatchweekLocked = MutableStateFlow(false)
    val isMatchweekLocked: StateFlow<Boolean> = _isMatchweekLocked.asStateFlow()

    private val _lockedAtTimestamp = MutableStateFlow<Long?>(null)
    val lockedAtTimestamp: StateFlow<Long?> = _lockedAtTimestamp.asStateFlow()

    private val _isAllPicksShared = MutableStateFlow(false)
    val isAllPicksShared: StateFlow<Boolean> = _isAllPicksShared.asStateFlow()

    private val _hasFallbackPasscode = MutableStateFlow(false)
    val hasFallbackPasscode: StateFlow<Boolean> = _hasFallbackPasscode.asStateFlow()

    @Volatile
    private var storedPasscodeHash: String? = null

    fun init(context: Context) {
        val ctx = context.applicationContext
        if (appContext != null) return
        appContext = ctx
        scope.launch {
            runCatching {
                val prefs = ctx.adminSettingsDataStore.data.first()
                prefs[KEY_MATCHWEEK]?.let { _selectedMatchweek.value = it }
                prefs[KEY_BATCH_ID]?.let { if (it.isNotBlank()) _currentBatchId.value = it }
                prefs[KEY_IS_LOCKED]?.let { _isMatchweekLocked.value = it }
                prefs[KEY_LOCKED_AT]?.let { if (it > 0L) _lockedAtTimestamp.value = it }
                prefs[KEY_ALL_PICKS_SHARED]?.let { _isAllPicksShared.value = it }
                prefs[KEY_ADMIN_PASSCODE_HASH]?.let {
                    if (it.isNotBlank()) {
                        storedPasscodeHash = it
                        _hasFallbackPasscode.value = true
                    }
                }
            }
        }
    }

    fun setMatchweek(matchweek: Int) {
        _selectedMatchweek.value = matchweek
        persist { it[KEY_MATCHWEEK] = matchweek }
    }

    /**
     * Permanently locks the current matchweek. There is intentionally NO unlock API for the
     * active matchweek — only starting a new matchweek after matches finish resets the lock.
     */
    fun lockPermanently(timestamp: Long = System.currentTimeMillis()) {
        if (_isMatchweekLocked.value) return
        _isMatchweekLocked.value = true
        _lockedAtTimestamp.value = timestamp
        persist { prefs ->
            prefs[KEY_IS_LOCKED] = true
            prefs[KEY_LOCKED_AT] = timestamp
        }
    }

    fun markAllPicksShared(timestamp: Long = System.currentTimeMillis()) {
        if (!_isMatchweekLocked.value) {
            lockPermanently(timestamp)
        }
        _isAllPicksShared.value = true
        persist { prefs ->
            prefs[KEY_ALL_PICKS_SHARED] = true
        }
    }

    fun startNewMatchweek(nextMatchweek: Int) {
        val newBatchId = "mw_${nextMatchweek}_${UUID.randomUUID().toString().take(8)}"
        _selectedMatchweek.value = nextMatchweek
        _currentBatchId.value = newBatchId
        _isMatchweekLocked.value = false
        _lockedAtTimestamp.value = null
        _isAllPicksShared.value = false
        persist { prefs ->
            prefs[KEY_MATCHWEEK] = nextMatchweek
            prefs[KEY_BATCH_ID] = newBatchId
            prefs[KEY_IS_LOCKED] = false
            prefs.remove(KEY_LOCKED_AT)
            prefs[KEY_ALL_PICKS_SHARED] = false
        }
    }

    fun setFallbackPasscode(passcode: String) {
        val hash = sha256(passcode.trim())
        storedPasscodeHash = hash
        _hasFallbackPasscode.value = true
        persist { prefs ->
            prefs[KEY_ADMIN_PASSCODE_HASH] = hash
        }
    }

    fun verifyFallbackPasscode(passcode: String): Boolean {
        val existing = storedPasscodeHash ?: return false
        return sha256(passcode.trim()) == existing
    }

    fun resetForTesting() {
        _selectedMatchweek.value = 11
        _currentBatchId.value = "mw_11_init"
        _isMatchweekLocked.value = false
        _lockedAtTimestamp.value = null
        _isAllPicksShared.value = false
        storedPasscodeHash = null
        _hasFallbackPasscode.value = false
        appContext?.let { ctx ->
            scope.launch {
                runCatching { ctx.adminSettingsDataStore.edit { it.clear() } }
            }
        }
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun persist(block: (MutablePreferences) -> Unit) {
        val ctx = appContext ?: return
        scope.launch {
            runCatching { ctx.adminSettingsDataStore.edit(block) }
        }
    }
}
