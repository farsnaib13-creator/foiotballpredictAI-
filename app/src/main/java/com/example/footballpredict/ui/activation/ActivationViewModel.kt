package com.example.footballpredict.ui.activation

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.footballpredict.data.activation.ActivationManager
import com.example.footballpredict.data.activation.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ActivationViewModel(application: Application) : AndroidViewModel(application) {

    private val activationManager = ActivationManager(application)

    val isActivated: StateFlow<Boolean> = activationManager.isActivatedFlow
        .asStateFlowFlow(viewModelScope, false)

    val userProfile: StateFlow<UserProfile> = activationManager.userProfileFlow
        .asStateFlowFlow(viewModelScope, UserProfile())

    private val _deviceQrBitmap = MutableStateFlow<Bitmap?>(null)
    val deviceQrBitmap: StateFlow<Bitmap?> = _deviceQrBitmap.asStateFlow()

    private val _deviceId = MutableStateFlow("")
    val deviceId: StateFlow<String> = _deviceId.asStateFlow()

    private val _activationStatusMessage = MutableStateFlow<String?>(null)
    val activationStatusMessage: StateFlow<String?> = _activationStatusMessage.asStateFlow()

    init {
        _deviceId.value = activationManager.getDeviceId()
        viewModelScope.launch {
            userProfile.collect { profile ->
                if (profile.username.isNotEmpty()) {
                    _deviceQrBitmap.value = activationManager.generateDeviceQrCode(profile)
                }
            }
        }
    }

    fun saveRegistrationAndGenerateQr(username: String, ageStr: String) {
        val age = ageStr.toIntOrNull() ?: 0
        viewModelScope.launch {
            activationManager.saveUserProfile(username, age)
            val updatedProfile = UserProfile(username, age)
            _deviceQrBitmap.value = activationManager.generateDeviceQrCode(updatedProfile)
        }
    }

    fun verifyAdminCode(scannedCode: String) {
        viewModelScope.launch {
            val success = activationManager.verifyAndActivate(scannedCode)
            if (success) {
                _activationStatusMessage.value = "Device Successfully Activated!"
            } else {
                _activationStatusMessage.value = "Invalid Activation Code for this Device."
            }
        }
    }

    fun resetActivationForTesting() {
        viewModelScope.launch {
            activationManager.resetActivationForTesting()
            _activationStatusMessage.value = "Activation Reset for Testing."
        }
    }

    private fun <T> kotlinx.coroutines.flow.Flow<T>.asStateFlowFlow(
        scope: kotlinx.coroutines.CoroutineScope,
        initialValue: T
    ): StateFlow<T> {
        val flow = MutableStateFlow(initialValue)
        scope.launch {
            this@asStateFlowFlow.collect { flow.value = it }
        }
        return flow.asStateFlow()
    }
}
