package com.example.footballpredict.admin

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import androidx.core.graphics.set
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.footballpredict.admin.archive.DatabaseArchiver
import com.example.footballpredict.admin.db.*
import com.example.footballpredict.admin.scoring.ScoringCalculator
import com.example.footballpredict.admin.util.FncFileCodec
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class AdminViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AdminDatabase.getDatabase(application)
    private val dao = db.adminDao()

    val registeredUsers: StateFlow<List<AdminUserEntity>> = dao.getAllUsers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPredictions: StateFlow<List<AdminPredictionEntity>> = dao.getAllPredictions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val topupLicensesAdded: StateFlow<Int> = dao.getTotalTopupLicenses()
        .map { it ?: 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val totalLicenseCapacity: StateFlow<Int> = topupLicensesAdded
        .map { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val remainingLicenses: StateFlow<Int> = combine(totalLicenseCapacity, registeredUsers) { total, users ->
        (total - users.size).coerceAtLeast(0)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _selectedMatchweek = MutableStateFlow(11)
    val selectedMatchweek: StateFlow<Int> = _selectedMatchweek.asStateFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val currentMatchResults: StateFlow<List<AdminMatchResultEntity>> = selectedMatchweek.flatMapLatest { mw ->
        dao.getMatchResultsForMatchweek(mw)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val firstPrize = MutableStateFlow("")
    val secondPrize = MutableStateFlow("")
    val thirdPrize = MutableStateFlow("")

    fun setPrizes(first: String, second: String, third: String) {
        firstPrize.value = first
        secondPrize.value = second
        thirdPrize.value = third
    }

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _lastScannedUser = MutableStateFlow<AdminUserEntity?>(null)
    val lastScannedUser: StateFlow<AdminUserEntity?> = _lastScannedUser.asStateFlow()

    private val _activationQrBitmap = MutableStateFlow<Bitmap?>(null)
    val activationQrBitmap: StateFlow<Bitmap?> = _activationQrBitmap.asStateFlow()

    private val _resultsQrBitmap = MutableStateFlow<Bitmap?>(null)
    val resultsQrBitmap: StateFlow<Bitmap?> = _resultsQrBitmap.asStateFlow()

    private val _publishedFixtures = MutableStateFlow<List<Map<String, Any>>>(emptyList())
    val publishedFixtures: StateFlow<List<Map<String, Any>>> = _publishedFixtures.asStateFlow()

    private val accumulatedAdminPicksFrames = mutableMapOf<Int, List<AdminPredictionEntity>>()

    init {
        restoreLicenseVaultFromRootDirectory()
        exportDataToRootDirectory()
    }

    fun updatePublishedFixtures(fixtures: List<Map<String, Any>>) {
        _publishedFixtures.value = fixtures
    }

    fun selectMatchweek(mw: Int) {
        _selectedMatchweek.value = mw
    }

    fun saveMatchResults(results: List<AdminMatchResultEntity>) {
        viewModelScope.launch {
            dao.insertMatchResults(results)
            exportDataToRootDirectory()
            val archiveFile = DatabaseArchiver.archiveGameweekData(getApplication(), selectedMatchweek.value, dao)
            _statusMessage.value = if (archiveFile != null) {
                "Saved official scores & auto-archived GW ${selectedMatchweek.value} data!"
            } else {
                "Saved official scores for MW ${selectedMatchweek.value}!"
            }
        }
    }

    fun saveResultsAndCalculateStandings(results: List<AdminMatchResultEntity>, onCalculated: () -> Unit) {
        viewModelScope.launch {
            dao.insertMatchResults(results)
            val matchweek = selectedMatchweek.value

            DatabaseArchiver.archiveGameweekData(getApplication(), matchweek, dao)

            dao.deletePredictionsForMatchweek(matchweek)
            exportDataToRootDirectory()

            _statusMessage.value = "Standings calculated and predictions archived for Matchweek $matchweek!"
            onCalculated()
        }
    }

    fun dismissActivationDialog() {
        _activationQrBitmap.value = null
        _lastScannedUser.value = null
    }

    fun dismissResultsDialog() {
        _resultsQrBitmap.value = null
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private fun resolveUniqueUsername(rawUsername: String, deviceId: String, existingPredictions: List<AdminPredictionEntity>): String {
        val sameDeviceMatch = existingPredictions.firstOrNull { it.deviceId == deviceId && it.username.equals(rawUsername, ignoreCase = true) }
        if (sameDeviceMatch != null) {
            return sameDeviceMatch.username
        }

        var candidate = rawUsername
        while (existingPredictions.any { it.username.equals(candidate, ignoreCase = true) && it.deviceId != deviceId }) {
            val randomNum = (100..999).random()
            candidate = "$rawUsername$randomNum"
        }
        return candidate
    }

    fun importPredictionsFromJsonUri(context: android.content.Context, uri: android.net.Uri) {
        viewModelScope.launch {
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                val jsonString = inputStream?.bufferedReader().use { it?.readText() } ?: return@launch
                val json = FncFileCodec.decodeFncString(jsonString)
                val mw = json.optInt("matchweek", 11)
                val arr = json.optJSONArray("predictions") ?: json.optJSONArray("allPredictions")

                if (arr != null) {
                    val existing = dao.getAllPredictions().first()

                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val uname = obj.optString("username", obj.optString("u", "Predictor"))
                        val devId = obj.optString("deviceId", obj.optString("d", "DEV"))
                        val pJson = obj.optString("predictionsJson", obj.optJSONArray("predictions")?.toString() ?: "[]")

                        val uniqueUsername = resolveUniqueUsername(uname, devId, existing)
                        dao.insertPrediction(
                            AdminPredictionEntity(
                                deviceId = devId,
                                username = uniqueUsername,
                                matchweek = mw,
                                predictionsJson = pJson
                            )
                        )
                    }
                    exportDataToRootDirectory()
                    _statusMessage.value = "Successfully imported and added new participant predictions!"
                } else {
                    _statusMessage.value = "Invalid prediction file structure."
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _statusMessage.value = "Error importing prediction file: ${e.localizedMessage}"
            }
        }
    }

    private fun restoreLicenseVaultFromRootDirectory() {
        viewModelScope.launch {
            try {
                val rootDir = File(Environment.getExternalStorageDirectory(), "FootballPredict")
                val vaultFile = File(rootDir, "admin_license_vault.fnc")
                if (vaultFile.exists()) {
                    val json = FncFileCodec.readFncFile(vaultFile)
                    if (json.has("topups")) {
                        val topupsArray = json.getJSONArray("topups")
                        for (i in 0 until topupsArray.length()) {
                            val tObj = topupsArray.getJSONObject(i)
                            dao.insertUsedTopup(
                                UsedTopupEntity(
                                    topupId = tObj.getString("topup_id"),
                                    addCount = tObj.getInt("add_count")
                                )
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun exportDataToRootDirectory() {
        viewModelScope.launch {
            try {
                val rootDir = File(Environment.getExternalStorageDirectory(), "FootballPredict")
                if (!rootDir.exists()) {
                    rootDir.mkdirs()
                }

                val users = dao.getAllUsers().first()
                val preds = dao.getAllPredictions().first()

                val usersObj = JSONObject().apply {
                    val usersArray = JSONArray()
                    users.forEach { u ->
                        usersArray.put(JSONObject().apply {
                            put("username", u.username)
                            put("deviceId", u.deviceId)
                            put("age", u.age)
                            put("password", u.password)
                            put("activationKey", u.activationKey)
                            put("registeredAtTimestamp", u.registeredAtTimestamp)
                        })
                    }
                    put("users", usersArray)
                }
                val usersFile = File(rootDir, "admin_users.fnc")
                FncFileCodec.writeFncFile(usersFile, usersObj)

                val predsObj = JSONObject().apply {
                    val predsArray = JSONArray()
                    preds.forEach { p ->
                        predsArray.put(JSONObject().apply {
                            put("username", p.username)
                            put("deviceId", p.deviceId)
                            put("matchweek", p.matchweek)
                            put("predictionsJson", p.predictionsJson)
                            put("submittedAtTimestamp", p.submittedAtTimestamp)
                        })
                    }
                    put("predictions", predsArray)
                }
                val predsFile = File(rootDir, "admin_predictions.fnc")
                FncFileCodec.writeFncFile(predsFile, predsObj)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    suspend fun generateMasterAccessReportFile(context: android.content.Context): android.net.Uri? {
        return withContext(Dispatchers.IO) {
            try {
                val users = dao.getAllUsers().first()
                val predictions = dao.getAllPredictions().first()
                val results = dao.getAllMatchResults()

                val usersArray = JSONArray()
                users.forEach { u ->
                    usersArray.put(JSONObject().apply {
                        put("username", u.username)
                        put("deviceId", u.deviceId)
                        put("age", u.age)
                        put("registeredAt", u.registeredAtTimestamp)
                    })
                }

                val predictionsArray = JSONArray()
                predictions.forEach { p ->
                    predictionsArray.put(JSONObject().apply {
                        put("username", p.username)
                        put("deviceId", p.deviceId)
                        put("matchweek", p.matchweek)
                        put("predictionsJson", JSONArray(p.predictionsJson))
                        put("submittedAt", p.submittedAtTimestamp)
                    })
                }

                val resultsArray = JSONArray()
                results.forEach { r ->
                    resultsArray.put(JSONObject().apply {
                        put("fixtureId", r.fixtureId)
                        put("matchweek", r.matchweek)
                        put("homeScore", r.homeScore)
                        put("awayScore", r.awayScore)
                    })
                }

                val masterReport = JSONObject().apply {
                    put("type", "FP_MASTER_ACCESS_REPORT")
                    put("generatedAt", System.currentTimeMillis())
                    put("totalUsers", users.size)
                    put("totalPredictions", predictions.size)
                    put("users", usersArray)
                    put("predictions", predictionsArray)
                    put("results", resultsArray)
                }

                val rootDir = File(Environment.getExternalStorageDirectory(), "FootballPredict")
                if (!rootDir.exists()) rootDir.mkdirs()

                val cacheFile = File(context.cacheDir, "FootballPredict_Master_Access_Report.fnc")
                FncFileCodec.writeFncFile(cacheFile, masterReport)

                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cacheFile)
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
    }

    fun generateGameweekFixturesJsonFile(context: android.content.Context, fixturesList: List<Map<String, Any>>): android.net.Uri? {
        return try {
            val matchweek = selectedMatchweek.value
            val fixturesJsonArray = JSONArray()

            fixturesList.forEach { f ->
                fixturesJsonArray.put(JSONObject().apply {
                    put("id", f["id"])
                    put("matchweek", f["matchweek"] ?: matchweek)
                    put("homeTeamId", f["homeTeamId"] ?: 1)
                    put("homeTeamName", f["homeTeamName"] ?: "Arsenal")
                    put("homeTeamShort", f["homeTeamShort"] ?: "ARS")
                    put("awayTeamId", f["awayTeamId"] ?: 6)
                    put("awayTeamName", f["awayTeamName"] ?: "Chelsea")
                    put("awayTeamShort", f["awayTeamShort"] ?: "CHE")
                    put("kickoffTimestamp", f["kickoffTimestamp"] ?: System.currentTimeMillis())
                    put("date", f["date"] ?: "21 Nov 2026")
                    put("time", f["time"] ?: "15:00")
                })
            }

            val payloadJson = JSONObject().apply {
                put("type", "FP_GAMEWEEK_FIXTURES_EXPORT")
                put("matchweek", matchweek)
                put("exportedAt", System.currentTimeMillis())
                put("fixtures", fixturesJsonArray)
            }

            val exportFile = File(context.cacheDir, "FootballPredict_GW${matchweek}_Fixtures.fnc")
            FncFileCodec.writeFncFile(exportFile, payloadJson)

            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", exportFile)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun generateGameweekFixturesAnimatedQrBitmaps(fixturesList: List<Map<String, Any>>): List<Bitmap> {
        val bitmaps = mutableListOf<Bitmap>()
        try {
            val matchweek = selectedMatchweek.value
            val chunkedFixtures = fixturesList.chunked(3)

            chunkedFixtures.forEachIndexed { idx, chunk ->
                val fixturesJsonArray = JSONArray()
                chunk.forEach { f ->
                    fixturesJsonArray.put(JSONObject().apply {
                        put("id", f["id"])
                        put("matchweek", f["matchweek"] ?: matchweek)
                        put("homeTeamName", f["homeTeamName"] ?: "Arsenal")
                        put("awayTeamName", f["awayTeamName"] ?: "Chelsea")
                        put("kickoffTimestamp", f["kickoffTimestamp"] ?: System.currentTimeMillis())
                    })
                }

                val framePayload = JSONObject().apply {
                    put("type", "FP_GAMEWEEK_FIXTURES_EXPORT")
                    put("matchweek", matchweek)
                    put("f", idx + 1)
                    put("total", chunkedFixtures.size)
                    put("fixtures", fixturesJsonArray)
                }.toString()

                createQrBitmap(framePayload, 640, 640)?.let { bitmaps.add(it) }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return bitmaps
    }

    fun processScannedQrCode(qrContent: String) {
        viewModelScope.launch {
            try {
                if (qrContent.contains("FP_SUB") || qrContent.contains("\"t\":\"FP_SUB\"") || qrContent.contains("FP_ALL_PICKS_EXPORT")) {
                    val json = JSONObject(qrContent)
                    val matchweek = json.optInt("matchweek", json.optInt("mw", 11))
                    val frameIdx = json.optInt("f", 1)
                    val totalFrames = json.optInt("total", 1)

                    val existing = dao.getAllPredictions().first()

                    if (json.has("allPredictions")) {
                        val arr = json.getJSONArray("allPredictions")
                        val list = mutableListOf<AdminPredictionEntity>()
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val uname = obj.optString("username", "Predictor")
                            val devId = obj.optString("deviceId", "DEV")
                            val pJson = obj.optString("predictionsJson", "[]")

                            val uniqueUsername = resolveUniqueUsername(uname, devId, existing)
                            list.add(
                                AdminPredictionEntity(
                                    deviceId = devId,
                                    username = uniqueUsername,
                                    matchweek = matchweek,
                                    predictionsJson = pJson
                                )
                            )
                        }
                        accumulatedAdminPicksFrames[frameIdx] = list

                        if (accumulatedAdminPicksFrames.size >= totalFrames || totalFrames <= 1) {
                            val allCombined = accumulatedAdminPicksFrames.values.flatten()
                            allCombined.forEach { dao.insertPrediction(it) }
                            accumulatedAdminPicksFrames.clear()
                            exportDataToRootDirectory()
                            _statusMessage.value = "Successfully received and added all ${allCombined.size} participant predictions!"
                        } else {
                            _statusMessage.value = "Frame $frameIdx of $totalFrames scanned. Keep camera pointed to capture remaining frames."
                        }
                    } else {
                        val deviceId = json.optString("deviceId", json.optString("d", "DEV"))
                        val username = json.optString("username", json.optString("u", "Predictor"))
                        val rawPredsArray = json.optJSONArray("predictions") ?: json.optJSONArray("p")

                        val normalizedPredsArray = JSONArray()
                        if (rawPredsArray != null) {
                            for (i in 0 until rawPredsArray.length()) {
                                val obj = rawPredsArray.getJSONObject(i)
                                val normalized = JSONObject().apply {
                                    put("fixtureId", obj.optInt("fixtureId", obj.optInt("id")))
                                    put("home", obj.optString("home", obj.optString("h")))
                                    put("away", obj.optString("away", obj.optString("a")))
                                    put("homeScore", obj.optInt("homeScore", obj.optInt("hs")))
                                    put("awayScore", obj.optInt("awayScore", obj.optInt("as")))
                                }
                                normalizedPredsArray.put(normalized)
                            }
                        }

                        val uniqueUsername = resolveUniqueUsername(username, deviceId, existing)
                        val predictionEntity = AdminPredictionEntity(
                            deviceId = deviceId,
                            username = uniqueUsername,
                            matchweek = matchweek,
                            predictionsJson = normalizedPredsArray.toString()
                        )
                        dao.insertPrediction(predictionEntity)
                        exportDataToRootDirectory()
                        _statusMessage.value = "Successfully received participant prediction for '$uniqueUsername'!"
                    }
                } else {
                    _statusMessage.value = "Unrecognized QR Code payload."
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _statusMessage.value = "Error parsing QR code: ${e.localizedMessage}"
            }
        }
    }

    suspend fun generateGameweekSyncJsonFile(context: android.content.Context): android.net.Uri? {
        return try {
            val matchweek = selectedMatchweek.value
            val matchResults = dao.getMatchResultsForMatchweek(matchweek).first()
            val userPredictions = dao.getPredictionsForMatchweek(matchweek).first()

            val fPrize = firstPrize.value.trim()
            val sPrize = secondPrize.value.trim()
            val tPrize = thirdPrize.value.trim()

            if (fPrize.isBlank() || fPrize == "0" || sPrize.isBlank() || sPrize == "0" || tPrize.isBlank() || tPrize == "0") {
                return null
            }

            val matchResultMap = matchResults.associateBy { it.fixtureId }
            val leaderboardRowsList = mutableListOf<LeaderboardRow>()

            userPredictions.forEach { userPred ->
                val pArray = JSONArray(userPred.predictionsJson)
                var userTotalPoints = 0
                var exactCount = 0
                var marginCount = 0
                var outcomeCount = 0

                for (i in 0 until pArray.length()) {
                    val pObj = pArray.getJSONObject(i)
                    val fixtureId = pObj.getInt("fixtureId")
                    val pHome = pObj.getInt("homeScore")
                    val pAway = pObj.getInt("awayScore")

                    val actual = matchResultMap[fixtureId]
                    if (actual != null) {
                        val pts = ScoringCalculator.calculatePoints(pHome, pAway, actual.homeScore, actual.awayScore)
                        userTotalPoints += pts
                        when (pts) {
                            3 -> exactCount++
                            2 -> marginCount++
                            1 -> outcomeCount++
                        }
                    }
                }

                leaderboardRowsList.add(
                    LeaderboardRow(
                        username = userPred.username,
                        deviceId = userPred.deviceId,
                        points = userTotalPoints,
                        exact = exactCount,
                        margin = marginCount,
                        outcome = outcomeCount,
                        predictionRows = emptyList()
                    )
                )
            }

            val sortedList = leaderboardRowsList.sortedWith(
                compareByDescending<LeaderboardRow> { it.points }
                    .thenByDescending { it.exact }
                    .thenByDescending { it.margin }
            )

            val ranked = mutableListOf<Pair<Int, LeaderboardRow>>()
            var currentRank = 1
            sortedList.forEachIndexed { index, item ->
                if (index > 0) {
                    val prev = sortedList[index - 1]
                    if (item.points == prev.points && item.exact == prev.exact && item.margin == prev.margin && item.outcome == prev.outcome) {
                        ranked.add(ranked.last().first to item)
                    } else {
                        currentRank = index + 1
                        ranked.add(currentRank to item)
                    }
                } else {
                    ranked.add(1 to item)
                }
            }

            val rank1Count = ranked.count { it.first == 1 }
            val rank2Count = ranked.count { it.first == 2 }
            val rank3Count = ranked.count { it.first == 3 }

            val fPool = fPrize.toIntOrNull() ?: 0
            val sPool = sPrize.toIntOrNull() ?: 0
            val tPool = tPrize.toIntOrNull() ?: 0

            val share1 = if (rank1Count > 0) fPool / rank1Count else 0
            val share2 = if (rank2Count > 0) sPool / rank2Count else 0
            val share3 = if (rank3Count > 0) tPool / rank3Count else 0

            val scoresJsonArray = JSONArray()
            matchResults.forEach { r ->
                scoresJsonArray.put(JSONObject().apply {
                    put("fixtureId", r.fixtureId)
                    put("homeScore", r.homeScore)
                    put("awayScore", r.awayScore)
                })
            }

            val leaderboardJsonArray = JSONArray()
            ranked.forEach { (rank, row) ->
                val prizeShare = when (rank) {
                    1 -> share1
                    2 -> share2
                    3 -> share3
                    else -> 0
                }
                val prizeStr = if (prizeShare > 0) "$prizeShare Nakfa ($rank" + when(rank){1->"st";2->"nd";3->"rd";else->"th"} + " Place Share)" else ""
                leaderboardJsonArray.put(
                    JSONObject().apply {
                        put("username", row.username)
                        put("deviceId", row.deviceId)
                        put("points", row.points)
                        put("exact", row.exact)
                        put("margin", row.margin)
                        put("outcome", row.outcome)
                        put("rank", rank)
                        put("prize", prizeStr)
                        put("prizeAmount", prizeShare)
                    }
                )
            }

            val allPredictionsArray = JSONArray()
            userPredictions.forEach { up ->
                allPredictionsArray.put(JSONObject().apply {
                    put("username", up.username)
                    put("deviceId", up.deviceId)
                    put("matchweek", up.matchweek)
                    put("predictionsJson", up.predictionsJson)
                })
            }

            val payloadJson = JSONObject().apply {
                put("type", "FP_STANDINGS_RESULTS_EXPORT")
                put("matchweek", matchweek)
                put("results", scoresJsonArray)
                put("leaderboard", leaderboardJsonArray)
                put("allPredictions", allPredictionsArray)
                put("prizes", JSONObject().apply {
                    put("firstPlacePool", "$fPrize Nakfa (Share: $share1 Nfk each)")
                    put("secondPlacePool", "$sPrize Nakfa (Share: $share2 Nfk each)")
                    put("thirdPlacePool", "$tPrize Nakfa (Share: $share3 Nfk each)")
                })
                put("exportedAt", System.currentTimeMillis())
            }

            val file = File(context.cacheDir, "FootballPredict_GW${matchweek}_StandingsAndResults.fnc")
            FncFileCodec.writeFncFile(file, payloadJson)

            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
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
