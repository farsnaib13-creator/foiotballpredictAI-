package com.example.footballpredict.ui.picks

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import androidx.core.graphics.set
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.footballpredict.data.activation.ActivationManager
import com.example.footballpredict.data.db.FootballDatabase
import com.example.footballpredict.data.db.ParticipantPredictionEntity
import com.example.footballpredict.data.settings.AppSettings
import com.example.footballpredict.util.FncFileCodec
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class MyPicksViewModel(application: Application) : AndroidViewModel(application) {
    private val db = FootballDatabase.getDatabase(application)
    private val dao = db.footballDao()
    private val activationManager = ActivationManager(application)

    val activeMatchweek: StateFlow<Int> = AppSettings.activeMatchweek
    val isAdminLocked: StateFlow<Boolean> = AppSettings.isAdminLocked
    val adminLockedAt: StateFlow<Long?> = AppSettings.adminLockedAt

    val currentUsername: StateFlow<String> = activationManager.userProfileFlow
        .map { it.username }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val localDeviceId: String = activationManager.getDeviceId()

    val participantPredictions: StateFlow<List<ParticipantPredictionEntity>> = activeMatchweek
        .flatMapLatest { mw -> dao.getParticipantPredictions(mw) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _scanMessage = MutableStateFlow<String?>(null)
    val scanMessage: StateFlow<String?> = _scanMessage.asStateFlow()

    private val _scanComplete = MutableStateFlow(false)
    val scanComplete: StateFlow<Boolean> = _scanComplete.asStateFlow()

    private val _animatedQrBitmaps = MutableStateFlow<List<Bitmap>>(emptyList())
    val animatedQrBitmaps: StateFlow<List<Bitmap>> = _animatedQrBitmaps.asStateFlow()

    private val _singleQrBitmap = MutableStateFlow<Bitmap?>(null)
    val singleQrBitmap: StateFlow<Bitmap?> = _singleQrBitmap.asStateFlow()

    private val _allPicksPayloadJson = MutableStateFlow<String?>(null)
    val allPicksPayloadJson: StateFlow<String?> = _allPicksPayloadJson.asStateFlow()

    private val accumulatedPicksFrames = mutableMapOf<Int, List<ParticipantPredictionEntity>>()

    init {
        AppSettings.init(application)
    }

    fun buildAllPicksJsonString(picks: List<ParticipantPredictionEntity> = participantPredictions.value): String {
        val mw = activeMatchweek.value
        val arr = JSONArray()
        picks.forEach { p ->
            arr.put(JSONObject().apply {
                put("username", p.username)
                put("deviceId", p.deviceId)
                put("matchweek", p.matchweek)
                put("predictionsJson", p.predictionsJson)
            })
        }
        return JSONObject().apply {
            put("type", "FP_ALL_PICKS_EXPORT")
            put("matchweek", picks.firstOrNull()?.matchweek ?: mw)
            put("allPredictions", arr)
            put("predictions", arr)
            put("exportedAt", System.currentTimeMillis())
        }.toString()
    }

    fun generateAllPicksQrData() {
        viewModelScope.launch {
            val mw = activeMatchweek.value
            val allPicks = dao.getParticipantPredictions(mw).first()
            // Share picks made by this device when sending to Admin (or all if user has received others)
            val devicePicks = allPicks.filter { it.deviceId == localDeviceId }
            val picksToShare = if (devicePicks.isNotEmpty()) devicePicks else allPicks
            _allPicksPayloadJson.value = buildAllPicksJsonString(picksToShare)

            if (picksToShare.isEmpty()) {
                _animatedQrBitmaps.value = emptyList()
                _singleQrBitmap.value = null
                _scanMessage.value = "No predictions to share yet."
                return@launch
            }

            val chunkedPicks = picksToShare.chunked(3)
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
                    put("matchweek", chunk.firstOrNull()?.matchweek ?: mw)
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

    fun markDevicePredictionsSharedToAdmin() {
        viewModelScope.launch {
            val mw = activeMatchweek.value
            dao.markAllDevicePredictionsShared(mw, localDeviceId)
            _scanMessage.value = "Shared predictions to Admin! Shared entries are now locked; you can still add new usernames until Admin locks the matchweek."
        }
    }

    fun exportAllPicksFileUri(context: Context): Uri? {
        return try {
            val mw = activeMatchweek.value
            val allPicks = participantPredictions.value
            val devicePicks = allPicks.filter { it.deviceId == localDeviceId }
            val picks = if (devicePicks.isNotEmpty()) devicePicks else allPicks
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
                put("matchweek", picks.firstOrNull()?.matchweek ?: mw)
                put("allPredictions", arr)
                put("predictions", arr)
                put("exportedAt", System.currentTimeMillis())
            }

            val file = File(context.cacheDir, "Device_Predictions_GW${mw}.fnc")
            FncFileCodec.writeFncFile(file, payload)
            markDevicePredictionsSharedToAdmin()

            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun deletePrediction(id: Int) {
        viewModelScope.launch {
            if (AppSettings.isAdminLocked.value) {
                _scanMessage.value = "Cannot delete: Matchweek ${activeMatchweek.value} is locked by Admin."
                return@launch
            }
            val item = dao.getParticipantPredictionById(id)
            if (item == null) return@launch
            if (item.isSharedToAdmin) {
                _scanMessage.value = "Cannot delete '@${item.username}': already shared to Admin and locked."
                return@launch
            }
            dao.deleteParticipantPrediction(id)
            _scanMessage.value = "Deleted prediction for '@${item.username}'."
        }
    }

    fun processAdminSyncQr(qrContent: String) {
        viewModelScope.launch {
            try {
                val json = FncFileCodec.decodeFncString(qrContent)
                applyImportedPicksPayload(json)
            } catch (e: Exception) {
                e.printStackTrace()
                _scanMessage.value = "Error reading payload: ${e.localizedMessage}"
            }
        }
    }

    fun importPicksFromJsonUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                val fileContent = inputStream?.bufferedReader().use { it?.readText() } ?: return@launch
                val json = FncFileCodec.decodeFncString(fileContent)
                applyImportedPicksPayload(json)
            } catch (e: Exception) {
                e.printStackTrace()
                _scanMessage.value = "Error importing prediction file: ${e.localizedMessage}"
            }
        }
    }

    private suspend fun applyImportedPicksPayload(json: JSONObject) {
        val mw = json.optInt("mw", json.optInt("matchweek", activeMatchweek.value))
        val frameIdx = json.optInt("f", 1)
        val totalFrames = json.optInt("total", 1)
        val lockedAt = json.optLong("lockedAt", System.currentTimeMillis())
        val batchId = json.optString("batchId", AppSettings.currentBatchId.value ?: "")
        val fromAdmin = json.optBoolean("fromAdmin", json.optBoolean("isLocked", true))

        when {
            json.has("allPredictions") -> {
                val arr = json.getJSONArray("allPredictions")
                val list = mutableListOf<ParticipantPredictionEntity>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    list.add(
                        ParticipantPredictionEntity(
                            matchweek = mw,
                            username = obj.getString("username"),
                            deviceId = obj.getString("deviceId"),
                            predictionsJson = obj.optString("predictionsJson", obj.optJSONArray("predictions")?.toString() ?: "[]"),
                            isSharedToAdmin = true
                        )
                    )
                }
                accumulatedPicksFrames[frameIdx] = list

                if (accumulatedPicksFrames.size >= totalFrames || totalFrames <= 1) {
                    val allCombined = accumulatedPicksFrames.values.flatten()
                    if (fromAdmin) {
                        dao.deleteParticipantPredictionsForMatchweek(mw)
                    } else {
                        allCombined.forEach { dao.deleteParticipantPredictionForUser(it.matchweek, it.username) }
                    }
                    dao.insertParticipantPredictions(allCombined)
                    dao.markAllMatchweekPredictionsShared(mw)
                    accumulatedPicksFrames.clear()
                    AppSettings.setActiveMatchweek(mw, batchId)
                    AppSettings.setAdminLocked(true, lockedAt, batchId)
                    _scanMessage.value = "All participant picks successfully imported (${allCombined.size} picks) & locked by Admin!"
                    _scanComplete.value = true
                } else {
                    _scanMessage.value = "Scanned frame $frameIdx of $totalFrames. Keep camera pointed to scan next frame..."
                }
            }
            json.has("predictions") || json.has("p") -> {
                val arr = json.optJSONArray("predictions") ?: json.optJSONArray("p")
                val firstObj = arr?.optJSONObject(0)
                if (firstObj != null && (firstObj.has("predictionsJson") || firstObj.has("username"))) {
                    val list = mutableListOf<ParticipantPredictionEntity>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val uname = obj.optString("username", "Predictor")
                        val devId = obj.optString("deviceId", "DEV")
                        val pJson = obj.optString("predictionsJson", obj.optJSONArray("predictions")?.toString() ?: "[]")
                        dao.deleteParticipantPredictionForUser(mw, uname)
                        list.add(
                            ParticipantPredictionEntity(
                                matchweek = mw,
                                username = uname,
                                deviceId = devId,
                                predictionsJson = pJson,
                                isSharedToAdmin = true
                            )
                        )
                    }
                    dao.insertParticipantPredictions(list)
                    dao.markAllMatchweekPredictionsShared(mw)
                    AppSettings.setActiveMatchweek(mw, batchId)
                    AppSettings.setAdminLocked(true, lockedAt, batchId)
                    _scanMessage.value = "Successfully imported picks for ${list.size} participants (GW $mw) & locked by Admin!"
                    _scanComplete.value = true
                } else if (arr != null) {
                    val username = json.optString("u", json.optString("username", "Predictor"))
                    val deviceId = json.optString("d", json.optString("deviceId", "DEV"))
                    dao.deleteParticipantPredictionForUser(mw, username)
                    dao.insertParticipantPredictions(
                        listOf(
                            ParticipantPredictionEntity(
                                matchweek = mw,
                                username = username,
                                deviceId = deviceId,
                                predictionsJson = arr.toString(),
                                isSharedToAdmin = true
                            )
                        )
                    )
                    AppSettings.setActiveMatchweek(mw, batchId)
                    AppSettings.setAdminLocked(true, lockedAt, batchId)
                    _scanMessage.value = "Successfully imported picks for '$username' & locked by Admin!"
                    _scanComplete.value = true
                } else {
                    _scanMessage.value = "Invalid prediction payload structure."
                }
            }
            else -> {
                _scanMessage.value = "Unrecognized prediction payload."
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
