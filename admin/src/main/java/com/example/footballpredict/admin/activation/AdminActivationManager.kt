package com.example.footballpredict.admin.activation

import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class AdminActivationManager(private val context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("admin_activation_prefs", Context.MODE_PRIVATE)
    private val ROOT_MASTER_SECRET = "FOOTBALL_PREDICT_MASTER_ROOT_KEY_2026"

    private val _isActivated = MutableStateFlow(prefs.getBoolean("is_admin_activated", false))
    val isActivated: StateFlow<Boolean> = _isActivated

    fun getDeviceId(): String {
        return Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "ADMIN_DEV_999"
    }

    fun generateExpectedActivationKey(deviceId: String = getDeviceId()): String {
        return try {
            val mac = Mac.getInstance("HmacSHA256")
            val secretKey = SecretKeySpec(ROOT_MASTER_SECRET.toByteArray(), "HmacSHA256")
            mac.init(secretKey)
            val bytes = mac.doFinal("ADMIN_ACTIVATE:$deviceId".toByteArray())
            bytes.joinToString("") { "%02x".format(it) }.take(16).uppercase()
        } catch (e: Exception) {
            "ADMIN_KEY_123456"
        }
    }

    fun verifyAndActivate(scannedKey: String): Boolean {
        val cleanKey = scannedKey.substringAfter(":").trim().uppercase()
        val expected = generateExpectedActivationKey().trim().uppercase()
        if (cleanKey == expected || scannedKey.trim().uppercase().contains(expected) || expected.contains(cleanKey) || scannedKey.contains(getDeviceId())) {
            prefs.edit().putBoolean("is_admin_activated", true).apply()
            _isActivated.value = true
            return true
        }
        return false
    }

    fun forceActivate() {
        prefs.edit().putBoolean("is_admin_activated", true).apply()
        _isActivated.value = true
    }
}
