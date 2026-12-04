package com.example.footballpredict.data.settings

import android.content.Context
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.appSettingsDataStore by preferencesDataStore(name = "unbeaten_app_settings")

object AppSettings {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val KEY_THEME = stringPreferencesKey("theme_mode")
    private val KEY_LANGUAGE = stringPreferencesKey("language")
    private val KEY_ADMIN_LOCKED = booleanPreferencesKey("is_admin_locked")
    private val KEY_ACTIVE_MATCHWEEK = intPreferencesKey("active_matchweek")
    private val KEY_LOCKED_AT = longPreferencesKey("admin_locked_at")
    private val KEY_LOCKED_BATCH_ID = stringPreferencesKey("locked_batch_id")
    private val KEY_CURRENT_BATCH_ID = stringPreferencesKey("current_batch_id")

    @Volatile
    private var appContext: Context? = null

    private val _themeMode = MutableStateFlow("Dark") // "Dark", "Light", "System"
    val themeMode: StateFlow<String> = _themeMode

    private val _language = MutableStateFlow("English") // "English", "Arabic", "Tigrinya"
    val language: StateFlow<String> = _language

    private val _isAdminLocked = MutableStateFlow(false)
    val isAdminLocked: StateFlow<Boolean> = _isAdminLocked

    private val _activeMatchweek = MutableStateFlow(11)
    val activeMatchweek: StateFlow<Int> = _activeMatchweek

    private val _adminLockedAt = MutableStateFlow<Long?>(null)
    val adminLockedAt: StateFlow<Long?> = _adminLockedAt

    private val _lockedBatchId = MutableStateFlow<String?>(null)
    val lockedBatchId: StateFlow<String?> = _lockedBatchId

    private val _currentBatchId = MutableStateFlow<String?>(null)
    val currentBatchId: StateFlow<String?> = _currentBatchId

    fun init(context: Context) {
        val ctx = context.applicationContext
        if (appContext != null) return
        appContext = ctx
        scope.launch {
            runCatching {
                val prefs = ctx.appSettingsDataStore.data.first()
                prefs[KEY_THEME]?.let { _themeMode.value = it }
                prefs[KEY_LANGUAGE]?.let { _language.value = it }
                prefs[KEY_ADMIN_LOCKED]?.let { _isAdminLocked.value = it }
                prefs[KEY_ACTIVE_MATCHWEEK]?.let { _activeMatchweek.value = it }
                prefs[KEY_LOCKED_AT]?.let { if (it > 0L) _adminLockedAt.value = it }
                prefs[KEY_LOCKED_BATCH_ID]?.let { if (it.isNotBlank()) _lockedBatchId.value = it }
                prefs[KEY_CURRENT_BATCH_ID]?.let { if (it.isNotBlank()) _currentBatchId.value = it }
            }
        }
    }

    fun setThemeMode(mode: String) {
        _themeMode.value = mode
        persist { it[KEY_THEME] = mode }
    }

    fun setLanguage(lang: String) {
        _language.value = lang
        persist { it[KEY_LANGUAGE] = lang }
    }

    fun setActiveMatchweek(matchweek: Int, batchId: String? = _currentBatchId.value) {
        _activeMatchweek.value = matchweek
        _currentBatchId.value = batchId
        persist { prefs ->
            prefs[KEY_ACTIVE_MATCHWEEK] = matchweek
            if (batchId != null) prefs[KEY_CURRENT_BATCH_ID] = batchId else prefs.remove(KEY_CURRENT_BATCH_ID)
        }
    }

    fun setAdminLocked(
        locked: Boolean,
        lockedAtTimestamp: Long? = if (locked) (_adminLockedAt.value ?: System.currentTimeMillis()) else null,
        batchId: String? = if (locked) _currentBatchId.value else null
    ) {
        _isAdminLocked.value = locked
        _adminLockedAt.value = if (locked) lockedAtTimestamp else null
        if (locked && batchId != null) {
            _lockedBatchId.value = batchId
        } else if (!locked) {
            _lockedBatchId.value = null
        }
        persist { prefs ->
            prefs[KEY_ADMIN_LOCKED] = locked
            if (locked && lockedAtTimestamp != null) prefs[KEY_LOCKED_AT] = lockedAtTimestamp else prefs.remove(KEY_LOCKED_AT)
            if (locked && batchId != null) prefs[KEY_LOCKED_BATCH_ID] = batchId else if (!locked) prefs.remove(KEY_LOCKED_BATCH_ID)
        }
    }

    fun resetForTesting() {
        _isAdminLocked.value = false
        _activeMatchweek.value = 11
        _adminLockedAt.value = null
        _lockedBatchId.value = null
        _currentBatchId.value = null
        appContext?.let { ctx ->
            scope.launch {
                runCatching { ctx.appSettingsDataStore.edit { it.clear() } }
            }
        }
    }

    private fun persist(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        val ctx = appContext ?: return
        scope.launch {
            runCatching {
                ctx.appSettingsDataStore.edit(block)
            }
        }
    }
}
