package com.example.footballpredict.ui.picks

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import androidx.core.graphics.set
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.footballpredict.data.activation.ActivationManager
import com.example.footballpredict.data.db.FootballDatabase
import com.example.footballpredict.data.db.ParticipantPredictionEntity
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class MyPicksViewModel(application: Application) : AndroidViewModel(application) {
    private val db = FootballDatabase.getDatabase(application)
    private val dao = db.footballDao()
    private val activationManager = ActivationManager(application)

    val currentUsername: StateFlow<String> = activationManager.userProfileFlow
        .map { it.username }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val localDeviceId: String = activationManager.getDeviceId()

    val participantPredictions: StateFlow<List<ParticipantPredictionEntity>> = dao.getParticipantPredictions(11)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _scanMessage = MutableStateFlow<String?>(null)
    val scanMessage: StateFlow<String?> = _scanMessage.asStateFlow()

    private val _scanComplete = MutableStateFlow(false)
    val scanComplete: StateFlow<Boolean> = _scanComplete.asStateFlow()

    private val _animatedQrBitmaps = MutableStateFlow<List<Bitmap>>(emptyList())
    val animatedQrBitmaps: StateFlow<List<Bitmap>> = _animatedQrBitmaps.asStateFlow()

    private val _singleQrBitmap = MutableStateFlow<Bitmap?>(null)
    val singleQrBitmap: StateFlow<Bitmap?> = _singleQrBitmap.asStateFlow()

    private val accumulatedPicksFrames = mutableMapOf<Int, List<ParticipantPredictionEntity>>()

    fun generateAllPicksQrData() {
        viewModelScope.launch {
            val picks = participantPredictions.value
            val chunkedPicks = picks.chunked(3) // 3 predictions per frame
            val frameBitmaps = mutableListOf<Bitmap>()

            chunkedPicks.forEachIndexed { idx, chunk ->
                val arr = JSONArray()
                chunk.forEach { p ->
                    arr.put(JSONObject().apply {
                        put("username", p.username)
                        put("deviceId", p.deviceId)
                        put("matchweek", p.matchweek)
                        put("predictionsJson", p.predictionsJson)
                    })
                }

                val framePayload = JSONObject().apply {
                    put("type", "FP_ALL_PICKS_EXPORT")
                    put("matchweek", 11)
                    put("f", idx + 1)
                    put("total", chunkedPicks.size)
                    put("allPredictions", arr)
                    put("exportedAt", System.currentTimeMillis())
                }.toString()

                createQrBitmap(framePayload, 640, 640)?.let { frameBitmaps.add(it) }
            }

            if (frameBitmaps.isNotEmpty()) {
                _singleQrBitmap.value = frameBitmaps.first()
                _animatedQrBitmaps.value = frameBitmaps
            }
        }
    }

    fun exportAllPicksFileUri(context: Context): Uri? {
        return try {
            val picks = participantPredictions.value
            val arr = JSONArray()
            picks.forEach { p ->
                arr.put(JSONObject().apply {
                    put("username", p.username)
                    put("deviceId", p.deviceId)
                    put("matchweek", p.matchweek)
                    put("predictionsJson", p.predictionsJson)
                })
            }

            val payload = JSONObject().apply {
                put("type", "FP_ALL_PICKS_EXPORT")
                put("matchweek", 11)
                put("predictions", arr)
                put("exportedAt", System.currentTimeMillis())
            }

            val file = File(context.cacheDir, "All_Participant_Predictions_GW11.fnc")
            com.example.footballpredict.util.FncFileCodec.writeFncFile(file, payload)

            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun deletePrediction(id: Int) {
        viewModelScope.launch {
            dao.deleteParticipantPrediction(id)
        }
    }

    fun processAdminSyncQr(qrContent: String) {
        viewModelScope.launch {
            try {
                if (qrContent.contains("FP_GAMEWEEK_SYNC") || qrContent.contains("FP_GAMEWEEK_RESULTS") || qrContent.contains("FP_SUB") || qrContent.contains("FP_ALL_PICKS_EXPORT")) {
                    val json = JSONObject(qrContent)
                    val mw = json.optInt("mw", json.optInt("matchweek", 11))
                    val frameIdx = json.optInt("f", 1)
                    val totalFrames = json.optInt("total", 1)

                    if (json.has("allPredictions")) {
                        val arr = json.getJSONArray("allPredictions")
                        val list = mutableListOf<ParticipantPredictionEntity>()
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            list.add(
                                ParticipantPredictionEntity(
                                    matchweek = mw,
                                    username = obj.getString("username"),
                                    deviceId = obj.getString("deviceId"),
                                    predictionsJson = obj.optString("predictionsJson", obj.optJSONArray("predictions")?.toString() ?: "[]")
                                )
                            )
                        }
                        accumulatedPicksFrames[frameIdx] = list

                        if (accumulatedPicksFrames.size >= totalFrames || totalFrames <= 1) {
                            val allCombined = accumulatedPicksFrames.values.flatten()
                            dao.insertParticipantPredictions(allCombined)
                            accumulatedPicksFrames.clear()
                            com.example.footballpredict.data.settings.AppSettings.setAdminLocked(true)
                            _scanMessage.value = "All participant picks successfully scanned, accumulated (${allCombined.size} picks), and loaded!"
                            _scanComplete.value = true
                        } else {
                            _scanMessage.value = "Scanned frame $frameIdx of $totalFrames. Keep camera pointed to scan next frame..."
                        }
                    } else if (json.has("predictions") || json.has("p")) {
                        val username = json.optString("u", json.optString("username", "Predictor"))
                        val deviceId = json.optString("d", json.optString("deviceId", "DEV"))
                        val predsArray = json.optJSONArray("p") ?: json.optJSONArray("predictions")

                        if (predsArray != null) {
                            val entity = ParticipantPredictionEntity(
                                matchweek = mw,
                                username = username,
                                deviceId = deviceId,
                                predictionsJson = predsArray.toString()
                            )
                            dao.insertParticipantPredictions(listOf(entity))
                            com.example.footballpredict.data.settings.AppSettings.setAdminLocked(true)
                            _scanMessage.value = "Successfully imported picks for '$username'!"
                            _scanComplete.value = true
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _scanMessage.value = "Error scanning QR: ${e.localizedMessage}"
            }
        }
    }

    fun importPicksFromJsonUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                val jsonString = inputStream?.bufferedReader().use { it?.readText() } ?: return@launch
                val json = JSONObject(jsonString)
                val mw = json.optInt("matchweek", 11)
                val arr = json.optJSONArray("predictions") ?: json.optJSONArray("allPredictions")
                if (arr != null) {
                    val list = mutableListOf<ParticipantPredictionEntity>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        list.add(
                            ParticipantPredictionEntity(
                                matchweek = mw,
                                username = obj.optString("username", "Predictor"),
                                deviceId = obj.optString("deviceId", "DEV"),
                                predictionsJson = obj.optString("predictionsJson", obj.optJSONArray("predictions")?.toString() ?: "[]")
                            )
                        )
                    }
                    dao.insertParticipantPredictions(list)
                    com.example.footballpredict.data.settings.AppSettings.setAdminLocked(true)
                    _scanMessage.value = "Successfully imported picks for ${list.size} participants (GW $mw)!"
                    _scanComplete.value = true
                } else {
                    _scanMessage.value = "Invalid JSON file structure."
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _scanMessage.value = "Error importing JSON file: ${e.localizedMessage}"
            }
        }
    }

    fun resetScanComplete() {
        _scanComplete.value = false
    }

    fun clearScanMessage() {
        _scanMessage.value = null
    }

    private fun createQrBitmap(content: String, width: Int, height: Int): Bitmap? {
        return try {
            val writer = QRCodeWriter()
            val bitMatrix = writer.encode(content, BarcodeFormat.QR_CODE, width, height)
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
}
