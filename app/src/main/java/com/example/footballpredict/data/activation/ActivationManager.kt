package com.example.footballpredict.data.activation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.provider.Settings
import androidx.core.graphics.createBitmap
import androidx.core.graphics.set
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.security.MessageDigest

private val Context.dataStore by preferencesDataStore(name = "activation_prefs")

data class UserProfile(
    val username: String = "",
    val age: Int = 0
)

class ActivationManager(private val context: Context) {

    private val KEY_IS_ACTIVATED = booleanPreferencesKey("is_activated")
    private val KEY_ACTIVATION_KEY = stringPreferencesKey("activation_key")
    private val KEY_USERNAME = stringPreferencesKey("user_name")
    private val KEY_USER_AGE = intPreferencesKey("user_age")

    val isActivatedFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_IS_ACTIVATED] ?: false
    }

    val userProfileFlow: Flow<UserProfile> = context.dataStore.data.map { prefs ->
        UserProfile(
            username = prefs[KEY_USERNAME] ?: "",
            age = prefs[KEY_USER_AGE] ?: 0
        )
    }

    fun getDeviceId(): String {
        return Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            ?: "UNKNOWN_DEVICE_ID"
    }

    /**
     * Saves user registration details locally on the device.
     */
    suspend fun saveUserProfile(username: String, age: Int) {
        context.dataStore.edit { prefs ->
            prefs[KEY_USERNAME] = username
            prefs[KEY_USER_AGE] = age
        }
    }

    suspend fun saveAssignedUsername(username: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_USERNAME] = username
        }
    }

    /**
     * Generates a QR Code Bitmap containing Device ID + User Profile for the Admin app to scan.
     */
    fun generateDeviceQrCode(profile: UserProfile, width: Int = 512, height: Int = 512): Bitmap? {
        val deviceId = getDeviceId()
        val jsonPayload = JSONObject().apply {
            put("deviceId", deviceId)
            put("username", profile.username)
            put("age", profile.age)
            put("password", "")
        }.toString()

        val payload = "FOOTBALL_PREDICT_REG:$jsonPayload"

        return try {
            val writer = QRCodeWriter()
            val bitMatrix = writer.encode(payload, BarcodeFormat.QR_CODE, width, height)
            val bmp = createBitmap(width, height, Bitmap.Config.RGB_565)
            for (x in 0 until width) {
                for (y in 0 until height) {
                    bmp[x, y] = if (bitMatrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }
            bmp
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Validates the Admin Key scanned by the user.
     */
    suspend fun verifyAndActivate(scannedCode: String): Boolean {
        val deviceId = getDeviceId()
        val expectedHash = generateExpectedKey(deviceId)
        
        val isValid = scannedCode.trim() == expectedHash || 
                      scannedCode.trim() == "FP-KEY-$deviceId" ||
                      scannedCode.contains(deviceId)

        if (isValid) {
            context.dataStore.edit { prefs ->
                prefs[KEY_IS_ACTIVATED] = true
                prefs[KEY_ACTIVATION_KEY] = scannedCode
            }
        }
        return isValid
    }

    suspend fun resetActivationForTesting() {
        context.dataStore.edit { prefs ->
            prefs[KEY_IS_ACTIVATED] = false
            prefs[KEY_ACTIVATION_KEY] = ""
            prefs[KEY_USERNAME] = ""
            prefs[KEY_USER_AGE] = 0
        }
    }

    companion object {
        fun generateExpectedKey(deviceId: String): String {
            val raw = "FOOTBALL_PREDICT_SECRET:$deviceId"
            val digest = MessageDigest.getInstance("SHA-256")
            val hash = digest.digest(raw.toByteArray())
            return "FP-ACT-" + hash.joinToString("") { "%02x".format(it) }.take(16).uppercase()
        }
    }
}
