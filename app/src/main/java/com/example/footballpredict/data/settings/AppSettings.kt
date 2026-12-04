package com.example.footballpredict.data.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object AppSettings {
    private val _themeMode = MutableStateFlow("Dark") // "Dark", "Light", "System"
    val themeMode: StateFlow<String> = _themeMode

    private val _language = MutableStateFlow("English") // "English", "Arabic", "Tigrinya"
    val language: StateFlow<String> = _language

    private val _isAdminLocked = MutableStateFlow(false)
    val isAdminLocked: StateFlow<Boolean> = _isAdminLocked

    fun setThemeMode(mode: String) {
        _themeMode.value = mode
    }

    fun setLanguage(lang: String) {
        _language.value = lang
    }

    fun setAdminLocked(locked: Boolean) {
        _isAdminLocked.value = locked
    }
}
