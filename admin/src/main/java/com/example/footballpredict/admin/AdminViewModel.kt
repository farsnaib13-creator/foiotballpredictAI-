package com.example.footballpredict.admin

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.provider.Settings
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class AdminViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AdminDatabase.getDatabase(application)
    private val dao = db.adminDao()

    init {
        AdminSettings.init(application)
    }

    val registeredUsers: StateFlow<List<AdminUserEntity>> = dao.getAllUsers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedMatchweek: StateFlow<Int> = AdminSettings.selectedMatchweek
    val currentBatchId: StateFlow<String> = AdminSettings.currentBatchId
    val isMatchweekLocked: StateFlow<Boolean> = AdminSettings.isMatchweekLocked
    val lockedAtTimestamp: StateFlow<Long?> = AdminSettings.lockedAtTimestamp
    val isAllPicksShared: StateFlow<Boolean> = AdminSettings.isAllPicksShared
    val hasFallbackPasscode: StateFlow<Boolean> = AdminSettings.hasFallbackPasscode

    val allPredictions: StateFlow<List<AdminPredictionEntity>> = selectedMatchweek
        .flatMapLatest { mw -> dao.getPredictionsForMatchweek(mw) }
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

    val currentMatchResults: StateFlow<List<AdminMatchResultEntity>> = selectedMatchweek
        .flatMapLatest { mw -> dao.getMatchResultsForMatchweek(mw) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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

    @Volatile
    private var localWriteGeneration = 0L

    private val fixtureMutex = Mutex()
    private val predictionsMutex = Mutex()

    private val accumulatedAdminPicksFrames = mutableMapOf<Int, List<AdminPredictionEntity>>()

    init {
        viewModelScope.launch {
            selectedMatchweek.flatMapLatest { mw ->
                dao.getFixturesForMatchweek(mw)
            }.collect { entities ->
                // Only sync empty DB emissions if a local synchronous write isn't actively in flight
                if (entities.isNotEmpty() || localWriteGeneration == 0L) {
                    _publishedFixtures.value = entities.map { it.toFixtureMap() }
                }
            }
        }
        restoreLicenseVaultFromRootDirectory()
        exportDataToRootDirectory()
    }

    fun getAdminDeviceShortId(): String {
        val raw = runCatching {
            Settings.Secure.getString(getApplication<Application>().contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()
        return raw.filter { it.isLetterOrDigit() }.takeLast(6).uppercase().ifEmpty { "ADMIN1" }
    }

    private fun getAppStorageDir(): File {
        val ctx = getApplication<Application>()
        val baseDir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        return File(baseDir, "FootballPredict").also { if (!it.exists()) it.mkdirs() }
    }

    fun updatePublishedFixtures(fixtures: List<Map<String, Any>>) {
        val mw = selectedMatchweek.value
        val gen = System.nanoTime()
        localWriteGeneration = gen
        _publishedFixtures.value = fixtures
        viewModelScope.launch {
            fixtureMutex.withLock {
                val entities = fixtures.mapIndexed { idx, f ->
                    AdminFixtureEntity.fromFixtureMap(mw, idx, f)
                }
                dao.deleteFixturesForMatchweek(mw)
                if (entities.isNotEmpty()) {
                    dao.insertFixtures(entities)
                }
                if (localWriteGeneration == gen) {
                    localWriteGeneration = 0L
                }
            }
        }
    }

    fun addMatchFixture(
        league: String,
        homeTeamName: String,
        awayTeamName: String,
        date: String,
        time: String
    ) {
        viewModelScope.launch {
            fixtureMutex.withLock {
                if (isMatchweekLocked.value) {
                    _statusMessage.value = "Matchweek ${selectedMatchweek.value} is locked. Finish matches and clear matchweek to post new ones."
                    return@withLock
                }
                val mw = selectedMatchweek.value
                val preds = dao.getPredictionsForMatchweek(mw).first()
                val results = dao.getMatchResultsForMatchweek(mw).first()
                if (preds.isNotEmpty() && results.isEmpty()) {
                    _statusMessage.value = "Cannot modify fixtures after participant predictions are received."
                    return@withLock
                }

                val existing = dao.getFixturesForMatchweek(mw).first()
                val maxIdFromDb = existing.maxOfOrNull { it.id } ?: (mw * 100)
                val maxIdFromMem = _publishedFixtures.value.mapNotNull { it["id"] as? Int }.maxOrNull() ?: (mw * 100)
                val nextId = (maxOf(maxIdFromDb, maxIdFromMem) + 1).coerceAtLeast(mw * 100 + 1)
                val index = maxOf(existing.size, _publishedFixtures.value.size)
                val entity = AdminFixtureEntity(
                    id = nextId,
                    matchweek = mw,
                    homeTeamId = mw * 100 + index * 2 + 1,
                    homeTeamName = homeTeamName,
                    homeTeamShort = homeTeamName.take(3).uppercase(),
                    awayTeamId = mw * 100 + index * 2 + 2,
                    awayTeamName = awayTeamName,
                    awayTeamShort = awayTeamName.take(3).uppercase(),
                    kickoffTimestamp = System.currentTimeMillis() + 86_400_000L,
                    date = date,
                    time = time,
                    league = league
                )
                _publishedFixtures.value = _publishedFixtures.value + entity.toFixtureMap()
                dao.insertFixture(entity)
            }
        }
    }

    fun updateMatchFixture(
        fixtureId: Int,
        homeTeamName: String? = null,
        awayTeamName: String? = null,
        date: String? = null,
        time: String? = null
    ) {
        viewModelScope.launch {
            fixtureMutex.withLock {
                if (isMatchweekLocked.value) return@withLock
                val mw = selectedMatchweek.value
                val current = dao.getFixturesForMatchweek(mw).first()
                val target = current.firstOrNull { it.id == fixtureId } ?: return@withLock
                val updated = target.copy(
                    homeTeamName = homeTeamName ?: target.homeTeamName,
                    homeTeamShort = (homeTeamName ?: target.homeTeamName).take(3).uppercase(),
                    awayTeamName = awayTeamName ?: target.awayTeamName,
                    awayTeamShort = (awayTeamName ?: target.awayTeamName).take(3).uppercase(),
                    date = date ?: target.date,
                    time = time ?: target.time
                )
                dao.insertFixture(updated)
            }
        }
    }

    fun deleteMatchFixture(fixtureId: Int) {
        viewModelScope.launch {
            fixtureMutex.withLock {
                if (isMatchweekLocked.value) {
                    _statusMessage.value = "Matchweek ${selectedMatchweek.value} is locked. Cannot delete matches."
                    return@withLock
                }
                val mw = selectedMatchweek.value
                val preds = dao.getPredictionsForMatchweek(mw).first()
                val results = dao.getMatchResultsForMatchweek(mw).first()
                if (preds.isNotEmpty() && results.isEmpty()) {
                    _statusMessage.value = "Cannot delete fixtures after participant predictions are received."
                    return@withLock
                }
                _publishedFixtures.value = _publishedFixtures.value.filterNot { (it["id"] as? Int) == fixtureId }
                dao.deleteFixtureById(fixtureId)
            }
        }
    }

    fun areAllCurrentMatchesFinished(): Boolean {
        val fixtures = _publishedFixtures.value
        if (fixtures.isEmpty()) return true
        val resultsById = currentMatchResults.value.associateBy { it.fixtureId }
        return fixtures.indices.all { idx ->
            val fId = (fixtures[idx]["id"] as? Int) ?: (selectedMatchweek.value * 100 + idx + 1)
            resultsById.containsKey(fId)
        }
    }

    fun clearMatchweekAndStartNew(onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            fixtureMutex.withLock {
                val mw = selectedMatchweek.value
                val fixtures = dao.getFixturesForMatchweek(mw).first()
                val preds = dao.getPredictionsForMatchweek(mw).first()
                val results = dao.getMatchResultsForMatchweek(mw).first().associateBy { it.fixtureId }

                if (fixtures.isNotEmpty() && (preds.isNotEmpty() || isMatchweekLocked.value)) {
                    val unresolved = fixtures.count { !results.containsKey(it.id) }
                    if (unresolved > 0) {
                        val msg = "Finish all matches in Results first ($unresolved of ${fixtures.size} still pending) before clearing Matchweek $mw."
                        _statusMessage.value = msg
                        onResult(false, msg)
                        return@withLock
                    }
                }

                // Archive completed matchweek before moving to the next matchweek
                DatabaseArchiver.archiveGameweekData(getApplication(), mw, dao)
                dao.deleteFixturesForMatchweek(mw)
                _publishedFixtures.value = emptyList()

                val nextMw = mw + 1
                AdminSettings.startNewMatchweek(nextMw)
                firstPrize.value = ""
                secondPrize.value = ""
                thirdPrize.value = ""

                val msg = "Matchweek $mw cleared & archived! Ready to post new matches for Matchweek $nextMw."
                _statusMessage.value = msg
                onResult(true, msg)
            }
        }
    }

    fun selectMatchweek(mw: Int) {
        AdminSettings.setMatchweek(mw)
    }

    fun lockMatchweekPermanently() {
        if (isMatchweekLocked.value) return
        val now = System.currentTimeMillis()
        AdminSettings.lockPermanently(now)
        _statusMessage.value = "Matchweek ${selectedMatchweek.value} is now permanently locked!"
    }

    fun setFallbackPasscodeAndLock(passcode: String): String? {
        val clean = passcode.trim()
        if (clean.length < 4) {
            return "Password must be at least 4 characters."
        }
        AdminSettings.setFallbackPasscode(clean)
        lockMatchweekPermanently()
        return null
    }

    fun verifyFallbackPasscodeAndLock(passcode: String): Boolean {
        val ok = AdminSettings.verifyFallbackPasscode(passcode)
        if (ok) {
            lockMatchweekPermanently()
        }
        return ok
    }

    fun placeAdminPrediction(
        rawUsername: String,
        scoresMap: Map<Int, Pair<Int, Int>>,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            predictionsMutex.withLock {
                val mw = selectedMatchweek.value
                if (isMatchweekLocked.value) {
                    val msg = "Matchweek $mw is locked. Admin cannot add or change predictions until matches finish and a new matchweek is posted."
                    _statusMessage.value = msg
                    onComplete(false, msg)
                    return@withLock
                }

                val username = rawUsername.trim()
                if (username.isEmpty()) {
                    val msg = "Please enter a unique username before submitting Admin prediction."
                    _statusMessage.value = msg
                    onComplete(false, msg)
                    return@withLock
                }

                val fixtures = _publishedFixtures.value
                if (fixtures.isEmpty()) {
                    val msg = "Post matches in the Fixtures tab first before placing predictions."
                    _statusMessage.value = msg
                    onComplete(false, msg)
                    return@withLock
                }

                val existing = dao.getPredictionsForMatchweek(mw).first()
                val duplicate = existing.any {
                    it.username.equals(username, ignoreCase = true) ||
                        it.baseUsername.equals(username, ignoreCase = true)
                }
                if (duplicate) {
                    val msg = "Username '@$username' is already used for Matchweek $mw! Please enter a different username."
                    _statusMessage.value = msg
                    onComplete(false, msg)
                    return@withLock
                }

                val predictionsArray = JSONArray()
                fixtures.forEachIndexed { idx, f ->
                    val fId = (f["id"] as? Int) ?: (mw * 100 + idx + 1)
                    val home = (f["homeTeamName"] as? String) ?: "Home"
                    val away = (f["awayTeamName"] as? String) ?: "Away"
                    val score = scoresMap[fId] ?: (0 to 0)
                    predictionsArray.put(JSONObject().apply {
                        put("fixtureId", fId)
                        put("home", home)
                        put("away", away)
                        put("homeScore", score.first)
                        put("awayScore", score.second)
                    })
                }

                val adminEntity = AdminPredictionEntity(
                    deviceId = "ADMIN_${getAdminDeviceShortId()}",
                    username = username,
                    matchweek = mw,
                    predictionsJson = predictionsArray.toString(),
                    submittedAtTimestamp = System.currentTimeMillis(),
                    baseUsername = username,
                    isDuplicateUsername = false
                )
                dao.insertPrediction(adminEntity)
                exportDataToRootDirectory()

                val msg = "Admin prediction placed for '@$username' (GW $mw)!"
                _statusMessage.value = msg
                onComplete(true, msg)
            }
        }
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
            exportDataToRootDirectory()

            val canceledCount = results.count { it.isCanceled }
            _statusMessage.value = if (canceledCount > 0) {
                "Standings calculated for MW $matchweek ($canceledCount canceled match(es) awarded 0 pts)!"
            } else {
                "Standings calculated and archived for Matchweek $matchweek!"
            }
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

    private data class ResolvedIdentity(
        val finalUsername: String,
        val baseUsername: String,
        val isDuplicate: Boolean,
        val skipExactDuplicate: Boolean = false
    )

    private fun shortDeviceTag(deviceId: String): String {
        return deviceId.filter { it.isLetterOrDigit() }.takeLast(4).uppercase().ifEmpty { "DEV" }
    }

    private fun resolveIncomingUsername(
        rawUsername: String,
        deviceId: String,
        normalizedPredsJson: String,
        existingPredictions: List<AdminPredictionEntity>
    ): ResolvedIdentity {
        val base = rawUsername.trim().ifEmpty { "Predictor" }
        val sameDeviceExact = existingPredictions.firstOrNull {
            it.deviceId == deviceId &&
                (it.username.equals(base, ignoreCase = true) || it.baseUsername.equals(base, ignoreCase = true))
        }
        if (sameDeviceExact != null) {
            if (sameDeviceExact.predictionsJson == normalizedPredsJson) {
                return ResolvedIdentity(
                    finalUsername = sameDeviceExact.username,
                    baseUsername = sameDeviceExact.baseUsername.ifBlank { base },
                    isDuplicate = sameDeviceExact.isDuplicateUsername,
                    skipExactDuplicate = true
                )
            }
            // Same device submitted conflicting picks with the same username -> identify deterministically
            var idx = 2
            var candidate = "$base#DUP$idx"
            while (existingPredictions.any { it.username.equals(candidate, ignoreCase = true) }) {
                idx++
                candidate = "$base#DUP$idx"
            }
            return ResolvedIdentity(
                finalUsername = candidate,
                baseUsername = base,
                isDuplicate = true,
                skipExactDuplicate = false
            )
        }

        val otherDeviceConflict = existingPredictions.any {
            it.username.equals(base, ignoreCase = true) || it.baseUsername.equals(base, ignoreCase = true)
        }
        if (!otherDeviceConflict) {
            return ResolvedIdentity(
                finalUsername = base,
                baseUsername = base,
                isDuplicate = false,
                skipExactDuplicate = false
            )
        }

        val devTag = shortDeviceTag(deviceId)
        var candidate = "$base#$devTag"
        var suffix = 2
        while (existingPredictions.any { it.username.equals(candidate, ignoreCase = true) }) {
            candidate = "$base#$devTag-$suffix"
            suffix++
        }
        return ResolvedIdentity(
            finalUsername = candidate,
            baseUsername = base,
            isDuplicate = true,
            skipExactDuplicate = false
        )
    }

    fun importPredictionsFromJsonUri(context: android.content.Context, uri: android.net.Uri) {
        viewModelScope.launch {
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                val jsonString = inputStream?.bufferedReader().use { it?.readText() } ?: return@launch
                processIncomingPredictionPayload(jsonString, isLocked = isMatchweekLocked.value)
            } catch (e: Exception) {
                e.printStackTrace()
                _statusMessage.value = "Error importing prediction file: ${e.localizedMessage}"
            }
        }
    }

    private fun restoreLicenseVaultFromRootDirectory() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val rootDir = getAppStorageDir()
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
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val rootDir = getAppStorageDir()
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
                            put("baseUsername", p.baseUsername)
                            put("isDuplicateUsername", p.isDuplicateUsername)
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

    suspend fun generateAllPredictionsExportPayloadJson(): String? {
        return withContext(Dispatchers.IO) {
            try {
                val mw = selectedMatchweek.value
                val preds = dao.getPredictionsForMatchweek(mw).first()
                if (preds.isEmpty()) return@withContext null

                if (!isMatchweekLocked.value) {
                    AdminSettings.lockPermanently(System.currentTimeMillis())
                }
                AdminSettings.markAllPicksShared()

                val arr = JSONArray()
                preds.forEach { p ->
                    arr.put(JSONObject().apply {
                        put("username", p.username)
                        put("baseUsername", p.baseUsername)
                        put("isDuplicateUsername", p.isDuplicateUsername)
                        put("deviceId", p.deviceId)
                        put("matchweek", p.matchweek)
                        put("predictionsJson", p.predictionsJson)
                    })
                }
                JSONObject().apply {
                    put("type", "FP_ALL_PICKS_EXPORT")
                    put("fromAdmin", true)
                    put("isLocked", true)
                    put("lockedAt", AdminSettings.lockedAtTimestamp.value ?: System.currentTimeMillis())
                    put("batchId", AdminSettings.currentBatchId.value)
                    put("matchweek", mw)
                    put("allPredictions", arr)
                    put("predictions", arr)
                    put("exportedAt", System.currentTimeMillis())
                }.toString()
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
    }

    suspend fun generateAllPredictionsExportFile(context: android.content.Context): android.net.Uri? {
        return withContext(Dispatchers.IO) {
            try {
                val payloadStr = generateAllPredictionsExportPayloadJson() ?: return@withContext null
                val mw = selectedMatchweek.value
                val cacheFile = File(context.cacheDir, "FootballPredict_GW${mw}_All_Predictions.fnc")
                FncFileCodec.writeFncFile(cacheFile, JSONObject(payloadStr))
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cacheFile)
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
    }

    suspend fun generateAllPredictionsAnimatedQrBitmaps(): List<Bitmap> {
        return withContext(Dispatchers.IO) {
            val bitmaps = mutableListOf<Bitmap>()
            try {
                val mw = selectedMatchweek.value
                val preds = dao.getPredictionsForMatchweek(mw).first()
                if (preds.isEmpty()) return@withContext emptyList()

                if (!isMatchweekLocked.value) {
                    AdminSettings.lockPermanently(System.currentTimeMillis())
                }
                AdminSettings.markAllPicksShared()

                val lockedAt = AdminSettings.lockedAtTimestamp.value ?: System.currentTimeMillis()
                val batchId = AdminSettings.currentBatchId.value
                val chunked = preds.chunked(3)
                chunked.forEachIndexed { idx, chunk ->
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
                        put("fromAdmin", true)
                        put("isLocked", true)
                        put("lockedAt", lockedAt)
                        put("batchId", batchId)
                        put("matchweek", mw)
                        put("f", idx + 1)
                        put("total", chunked.size)
                        put("allPredictions", arr)
                        put("exportedAt", System.currentTimeMillis())
                    }.toString()
                    createQrBitmap(framePayload, 640, 640)?.let { bitmaps.add(it) }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            bitmaps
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
                        put("baseUsername", p.baseUsername)
                        put("isDuplicateUsername", p.isDuplicateUsername)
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
                        put("isCanceled", r.isCanceled)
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

                val cacheFile = File(context.cacheDir, "FootballPredict_Master_Access_Report.fnc")
                FncFileCodec.writeFncFile(cacheFile, masterReport)

                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cacheFile)
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
    }

    fun generateGameweekFixturesJsonPayload(fixturesList: List<Map<String, Any>>): JSONObject {
        val matchweek = selectedMatchweek.value
        val batchId = AdminSettings.currentBatchId.value
        val fixturesJsonArray = JSONArray()

        fixturesList.forEachIndexed { index, f ->
            val hName = (f["homeTeamName"] as? String) ?: "Arsenal"
            val aName = (f["awayTeamName"] as? String) ?: "Chelsea"
            val hId = (f["homeTeamId"] as? Int) ?: (index * 2 + 1001)
            val aId = (f["awayTeamId"] as? Int) ?: (index * 2 + 1002)
            fixturesJsonArray.put(JSONObject().apply {
                put("id", f["id"] ?: (matchweek * 100 + index + 1))
                put("matchweek", f["matchweek"] ?: matchweek)
                put("homeTeamId", hId)
                put("homeTeamName", hName)
                put("homeTeamShort", f["homeTeamShort"] ?: hName.take(3).uppercase())
                put("awayTeamId", aId)
                put("awayTeamName", aName)
                put("awayTeamShort", f["awayTeamShort"] ?: aName.take(3).uppercase())
                put("kickoffTimestamp", f["kickoffTimestamp"] ?: System.currentTimeMillis())
                put("date", f["date"] ?: "21 Nov 2026")
                put("time", f["time"] ?: "15:00")
                put("league", f["league"] ?: "Premier League")
            })
        }

        return JSONObject().apply {
            put("type", "FP_GAMEWEEK_FIXTURES_EXPORT")
            put("fromAdmin", true)
            put("matchweek", matchweek)
            put("batchId", batchId)
            put("exportedAt", System.currentTimeMillis())
            put("fixtures", fixturesJsonArray)
        }
    }

    fun generateGameweekFixturesJsonFile(context: android.content.Context, fixturesList: List<Map<String, Any>>): android.net.Uri? {
        return try {
            val matchweek = selectedMatchweek.value
            val payloadJson = generateGameweekFixturesJsonPayload(fixturesList)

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
            val batchId = AdminSettings.currentBatchId.value
            val chunkedFixtures = fixturesList.chunked(3)

            chunkedFixtures.forEachIndexed { idx, chunk ->
                val fixturesJsonArray = JSONArray()
                chunk.forEachIndexed { localIdx, f ->
                    val globalIndex = idx * 3 + localIdx
                    val hName = (f["homeTeamName"] as? String) ?: "Arsenal"
                    val aName = (f["awayTeamName"] as? String) ?: "Chelsea"
                    fixturesJsonArray.put(JSONObject().apply {
                        put("id", f["id"] ?: (matchweek * 100 + globalIndex + 1))
                        put("matchweek", f["matchweek"] ?: matchweek)
                        put("homeTeamId", f["homeTeamId"] ?: (globalIndex * 2 + 1001))
                        put("homeTeamName", hName)
                        put("homeTeamShort", f["homeTeamShort"] ?: hName.take(3).uppercase())
                        put("awayTeamId", f["awayTeamId"] ?: (globalIndex * 2 + 1002))
                        put("awayTeamName", aName)
                        put("awayTeamShort", f["awayTeamShort"] ?: aName.take(3).uppercase())
                        put("kickoffTimestamp", f["kickoffTimestamp"] ?: System.currentTimeMillis())
                        put("league", f["league"] ?: "Premier League")
                    })
                }

                val framePayload = JSONObject().apply {
                    put("type", "FP_GAMEWEEK_FIXTURES_EXPORT")
                    put("fromAdmin", true)
                    put("matchweek", matchweek)
                    put("batchId", batchId)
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

    fun processScannedQrCode(qrContent: String, isLocked: Boolean = isMatchweekLocked.value) {
        viewModelScope.launch {
            processIncomingPredictionPayload(qrContent, isLocked)
        }
    }

    private suspend fun insertValidatedEntries(
        matchweek: Int,
        candidates: List<Triple<String, String, String>> // username, deviceId, normalizedPredsJson
    ): String {
        val currentList = dao.getPredictionsForMatchweek(matchweek).first().toMutableList()
        var insertedCount = 0
        var duplicateCount = 0
        var skippedSameCount = 0
        var lastUsername = ""

        candidates.forEach { (rawUsername, deviceId, pJson) ->
            val resolved = resolveIncomingUsername(rawUsername, deviceId, pJson, currentList)
            if (resolved.skipExactDuplicate) {
                skippedSameCount++
                return@forEach
            }
            if (resolved.isDuplicate) {
                duplicateCount++
                dao.markDuplicateBaseUsername(matchweek, resolved.baseUsername)
            }
            val entity = AdminPredictionEntity(
                deviceId = deviceId,
                username = resolved.finalUsername,
                matchweek = matchweek,
                predictionsJson = pJson,
                submittedAtTimestamp = System.currentTimeMillis(),
                baseUsername = resolved.baseUsername,
                isDuplicateUsername = resolved.isDuplicate
            )
            dao.insertPrediction(entity)
            currentList.add(entity)
            insertedCount++
            lastUsername = resolved.finalUsername
        }

        if (insertedCount > 0) {
            exportDataToRootDirectory()
        }

        return when {
            duplicateCount > 0 && insertedCount == 1 ->
                "⚠ Duplicate username detected! Identified & saved as '@$lastUsername'."
            duplicateCount > 0 ->
                "⚠ Imported $insertedCount predictions ($duplicateCount duplicate username(s) flagged & tagged by Device ID)."
            insertedCount == 1 ->
                "Successfully received participant prediction for '@$lastUsername'!"
            insertedCount > 1 ->
                "Successfully received $insertedCount participant predictions!"
            skippedSameCount > 0 ->
                "Duplicate submission ignored: predictions were already received."
            else -> "No new predictions to import."
        }
    }

    private suspend fun processIncomingPredictionPayload(rawContent: String, isLocked: Boolean) = predictionsMutex.withLock {
        if (isLocked || isMatchweekLocked.value) {
            _statusMessage.value = "Matchweek ${selectedMatchweek.value} is locked. New incoming predictions are blocked."
            return@withLock
        }
        try {
            val json = FncFileCodec.decodeFncString(rawContent)
            val payloadType = json.optString("type", json.optString("t", ""))
            val matchweek = json.optInt("matchweek", json.optInt("mw", selectedMatchweek.value))
            val frameIdx = json.optInt("f", 1)
            val totalFrames = json.optInt("total", 1)

            when {
                json.has("allPredictions") -> {
                    val arr = json.getJSONArray("allPredictions")
                    val list = mutableListOf<AdminPredictionEntity>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val uname = obj.optString("username", "Predictor")
                        val devId = obj.optString("deviceId", "DEV")
                        val pJson = obj.optString("predictionsJson", obj.optJSONArray("predictions")?.toString() ?: "[]")
                        list.add(
                            AdminPredictionEntity(
                                deviceId = devId,
                                username = uname,
                                matchweek = matchweek,
                                predictionsJson = pJson,
                                baseUsername = uname
                            )
                        )
                    }
                    accumulatedAdminPicksFrames[frameIdx] = list

                    if (accumulatedAdminPicksFrames.size >= totalFrames || totalFrames <= 1) {
                        val allCombined = accumulatedAdminPicksFrames.values.flatten()
                        accumulatedAdminPicksFrames.clear()
                        val candidates = allCombined.map { Triple(it.username, it.deviceId, it.predictionsJson) }
                        _statusMessage.value = insertValidatedEntries(matchweek, candidates)
                    } else {
                        _statusMessage.value = "Frame $frameIdx of $totalFrames scanned. Keep camera pointed to capture remaining frames."
                    }
                }

                payloadType == "FP_PARTICIPANT_PREDICTION_EXPORT" && json.has("predictions") -> {
                    val uname = json.optString("username", json.optString("u", "Predictor"))
                    val devId = json.optString("deviceId", json.optString("d", "DEV"))
                    val rawPreds = json.optJSONArray("predictions") ?: JSONArray()
                    val firstObj = rawPreds.optJSONObject(0)
                    if (firstObj != null && firstObj.has("predictionsJson")) {
                        val candidates = (0 until rawPreds.length()).map { i ->
                            val obj = rawPreds.getJSONObject(i)
                            Triple(
                                obj.optString("username", "Predictor"),
                                obj.optString("deviceId", "DEV"),
                                obj.optString("predictionsJson", "[]")
                            )
                        }
                        _statusMessage.value = insertValidatedEntries(matchweek, candidates)
                    } else {
                        val normalized = normalizePredictionsArray(rawPreds)
                        _statusMessage.value = insertValidatedEntries(
                            matchweek,
                            listOf(Triple(uname, devId, normalized.toString()))
                        )
                    }
                }

                payloadType == "FP_ALL_PICKS_EXPORT" && json.has("predictions") -> {
                    val arr = json.getJSONArray("predictions")
                    val candidates = (0 until arr.length()).map { i ->
                        val obj = arr.getJSONObject(i)
                        Triple(
                            obj.optString("username", obj.optString("u", "Predictor")),
                            obj.optString("deviceId", obj.optString("d", "DEV")),
                            obj.optString("predictionsJson", obj.optJSONArray("predictions")?.toString() ?: "[]")
                        )
                    }
                    _statusMessage.value = insertValidatedEntries(matchweek, candidates)
                }

                payloadType == "FP_SUB" || json.has("p") || json.has("predictions") -> {
                    val deviceId = json.optString("deviceId", json.optString("d", "DEV"))
                    val username = json.optString("username", json.optString("u", "Predictor"))
                    val rawPredsArray = json.optJSONArray("predictions") ?: json.optJSONArray("p")
                    val normalizedPredsArray = normalizePredictionsArray(rawPredsArray)
                    _statusMessage.value = insertValidatedEntries(
                        matchweek,
                        listOf(Triple(username, deviceId, normalizedPredsArray.toString()))
                    )
                }

                else -> {
                    _statusMessage.value = "Unrecognized prediction payload."
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            _statusMessage.value = "Error parsing prediction payload: ${e.localizedMessage}"
        }
    }

    private fun normalizePredictionsArray(rawPredsArray: JSONArray?): JSONArray {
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
        return normalizedPredsArray
    }

    suspend fun generateGameweekSyncJsonPayload(requirePrizes: Boolean = true): JSONObject? {
        return try {
            val matchweek = selectedMatchweek.value
            val matchResults = dao.getMatchResultsForMatchweek(matchweek).first()
            val userPredictions = dao.getPredictionsForMatchweek(matchweek).first()

            val fPrize = firstPrize.value.trim()
            val sPrize = secondPrize.value.trim()
            val tPrize = thirdPrize.value.trim()

            if (requirePrizes && (fPrize.isBlank() || fPrize == "0" || sPrize.isBlank() || sPrize == "0" || tPrize.isBlank() || tPrize == "0")) {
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
                        val pts = ScoringCalculator.calculatePoints(
                            predHome = pHome,
                            predAway = pAway,
                            actualHome = actual.homeScore,
                            actualAway = actual.awayScore,
                            isCanceled = actual.isCanceled
                        )
                        userTotalPoints += pts
                        if (!actual.isCanceled) {
                            when (pts) {
                                3 -> exactCount++
                                2 -> marginCount++
                                1 -> outcomeCount++
                            }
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
                    put("isCanceled", r.isCanceled)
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
                val prizeStr = if (prizeShare > 0) "$prizeShare Nakfa ($rank" + when (rank) {
                    1 -> "st"
                    2 -> "nd"
                    3 -> "rd"
                    else -> "th"
                } + " Place Share)" else ""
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

            JSONObject().apply {
                put("type", "FP_STANDINGS_RESULTS_EXPORT")
                put("fromAdmin", true)
                put("isLocked", true)
                put("lockedAt", AdminSettings.lockedAtTimestamp.value ?: System.currentTimeMillis())
                put("batchId", AdminSettings.currentBatchId.value)
                put("matchweek", matchweek)
                put("results", scoresJsonArray)
                put("leaderboard", leaderboardJsonArray)
                put("allPredictions", allPredictionsArray)
                put("prizes", JSONObject().apply {
                    put("firstPlacePool", "${fPrize.ifBlank { "0" }} Nakfa (Share: $share1 Nfk each)")
                    put("secondPlacePool", "${sPrize.ifBlank { "0" }} Nakfa (Share: $share2 Nfk each)")
                    put("thirdPlacePool", "${tPrize.ifBlank { "0" }} Nakfa (Share: $share3 Nfk each)")
                })
                put("exportedAt", System.currentTimeMillis())
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend fun generateGameweekSyncJsonFile(context: android.content.Context): android.net.Uri? {
        return try {
            val matchweek = selectedMatchweek.value
            val payloadJson = generateGameweekSyncJsonPayload(requirePrizes = true) ?: return null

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
