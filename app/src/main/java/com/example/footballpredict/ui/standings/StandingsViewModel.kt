package com.example.footballpredict.ui.standings

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.footballpredict.data.activation.ActivationManager
import com.example.footballpredict.data.api.PremierLeagueApiRepository
import com.example.footballpredict.data.db.FixtureEntity
import com.example.footballpredict.data.db.FixtureWithTeams
import com.example.footballpredict.data.db.FootballDatabase
import com.example.footballpredict.data.db.LeaderboardEntity
import com.example.footballpredict.data.db.ParticipantPredictionEntity
import com.example.footballpredict.data.db.TeamEntity
import com.example.footballpredict.data.scoring.ScoringCalculator
import com.example.footballpredict.data.settings.AppSettings
import com.example.footballpredict.util.FncFileCodec
import com.example.footballpredict.util.StandingsPdfGenerator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class StandingsViewModel(application: Application) : AndroidViewModel(application) {

    private val db = FootballDatabase.getDatabase(application)
    private val dao = db.footballDao()
    private val activationManager = ActivationManager(application)

    val activeMatchweek: StateFlow<Int> = AppSettings.activeMatchweek
    val localDeviceId: String = activationManager.getDeviceId()

    val currentUsername: StateFlow<String> = activationManager.userProfileFlow
        .map { it.username }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val standings: StateFlow<List<TeamEntity>> = dao.getStandings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val participantLeaderboard: StateFlow<List<LeaderboardEntity>> = dao.getOverallLeaderboard()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val participantPredictions: StateFlow<List<ParticipantPredictionEntity>> = activeMatchweek
        .flatMapLatest { mw -> dao.getParticipantPredictions(mw) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val fixturesForStandings: StateFlow<List<FixtureWithTeams>> = activeMatchweek
        .flatMapLatest { mw -> dao.getFixturesForMatchweek(mw) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _scanMessage = MutableStateFlow<String?>(null)
    val scanMessage: StateFlow<String?> = _scanMessage.asStateFlow()

    init {
        AppSettings.init(application)
    }

    fun saveMatchScoresAndCalculateStandingsLocally(
        resultMap: Map<Int, Pair<Int, Int>>,
        statusMap: Map<Int, Boolean>,
        canceledMap: Map<Int, Boolean> = emptyMap()
    ) {
        viewModelScope.launch {
            try {
                val matchweek = activeMatchweek.value
                val fixturesList = dao.getFixturesForMatchweek(matchweek).first()
                val allPreds = dao.getParticipantPredictions(matchweek).first()
                val leaderboardEntries = mutableListOf<LeaderboardEntity>()

                fixturesList.forEach { f ->
                    val fId = f.fixtureId
                    val isCanceled = canceledMap[fId] == true
                    val isFinished = statusMap[fId] == true
                    val score = resultMap[fId]
                    when {
                        isCanceled -> {
                            dao.updateFixtureResult(fId, null, null, isFinished = true, isCanceled = true)
                            dao.updatePredictionPoints(fId, 0)
                        }
                        isFinished && score != null -> {
                            dao.updateFixtureResult(fId, score.first, score.second, isFinished = true, isCanceled = false)
                            if (f.predictedHomeScore != null && f.predictedAwayScore != null) {
                                val pts = ScoringCalculator.calculatePoints(
                                    f.predictedHomeScore,
                                    f.predictedAwayScore,
                                    score.first,
                                    score.second,
                                    isCanceled = false
                                )
                                dao.updatePredictionPoints(fId, pts)
                            }
                        }
                        else -> {
                            dao.updateFixtureResult(fId, null, null, isFinished = false, isCanceled = false)
                            dao.updatePredictionPoints(fId, 0)
                        }
                    }
                }

                allPreds.forEach { pred ->
                    var userPts = 0
                    var exacts = 0
                    var margins = 0
                    var outcomes = 0

                    try {
                        val arr = JSONArray(pred.predictionsJson)
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val fId = obj.optInt("fixtureId", obj.optInt("id"))
                            val pHome = obj.optInt("homeScore", obj.optInt("hs", 0))
                            val pAway = obj.optInt("awayScore", obj.optInt("as", 0))

                            val isCanceled = canceledMap[fId] == true
                            if (isCanceled) {
                                continue
                            }

                            val isFinished = statusMap[fId] == true
                            if (isFinished) {
                                val actual = resultMap[fId]
                                if (actual != null) {
                                    val pts = ScoringCalculator.calculatePoints(
                                        predHome = pHome,
                                        predAway = pAway,
                                        actualHome = actual.first,
                                        actualAway = actual.second,
                                        isCanceled = false
                                    )
                                    userPts += pts
                                    when (pts) {
                                        3 -> exacts++
                                        2 -> margins++
                                        1 -> outcomes++
                                    }
                                }
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }

                    leaderboardEntries.add(
                        LeaderboardEntity(
                            matchweek = matchweek,
                            username = pred.username,
                            deviceId = pred.deviceId,
                            points = userPts,
                            exactScores = exacts,
                            marginScores = margins,
                            outcomeScores = outcomes
                        )
                    )
                }

                dao.deleteLeaderboardForMatchweek(matchweek)
                dao.insertLeaderboardEntries(leaderboardEntries)

                val canceledCount = canceledMap.values.count { it }
                _scanMessage.value = if (canceledCount > 0) {
                    "Match scores saved! ($canceledCount canceled match(es) awarded 0 pts)"
                } else {
                    "Match scores saved and standings calculated successfully!"
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _scanMessage.value = "Error calculating standings: ${e.localizedMessage}"
            }
        }
    }

    suspend fun buildStandingsShareJson(): String {
        val matchweek = activeMatchweek.value
        val fixtures = dao.getFixturesForMatchweek(matchweek).first()
        val leaderboard = dao.getOverallLeaderboard().first()
        val preds = dao.getParticipantPredictions(matchweek).first()

        val resultsArr = JSONArray()
        fixtures.forEach { f ->
            if (f.isFinished || f.isCanceled) {
                resultsArr.put(JSONObject().apply {
                    put("fixtureId", f.fixtureId)
                    put("homeScore", f.homeScore ?: 0)
                    put("awayScore", f.awayScore ?: 0)
                    put("isCanceled", f.isCanceled)
                })
            }
        }

        val lbArr = JSONArray()
        leaderboard.forEach { row ->
            lbArr.put(JSONObject().apply {
                put("username", row.username)
                put("deviceId", row.deviceId)
                put("points", row.points)
                put("exact", row.exactScores)
                put("margin", row.marginScores)
                put("outcome", row.outcomeScores)
            })
        }

        val allPredsArr = JSONArray()
        preds.forEach { p ->
            allPredsArr.put(JSONObject().apply {
                put("username", p.username)
                put("deviceId", p.deviceId)
                put("matchweek", p.matchweek)
                put("predictionsJson", p.predictionsJson)
            })
        }

        return JSONObject().apply {
            put("type", "FP_STANDINGS_RESULTS_EXPORT")
            put("matchweek", matchweek)
            put("results", resultsArr)
            put("leaderboard", lbArr)
            put("allPredictions", allPredsArr)
            put("exportedAt", System.currentTimeMillis())
        }.toString()
    }

    suspend fun exportStandingsFncFileUri(context: Context): Uri? {
        return try {
            val mw = activeMatchweek.value
            val payload = JSONObject(buildStandingsShareJson())
            val file = File(context.cacheDir, "User_Standings_GW${mw}.fnc")
            FncFileCodec.writeFncFile(file, payload)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun exportStandingsPdfUri(context: Context, rankedLeaderboard: List<Pair<Int, LeaderboardEntity>>): Uri? {
        return StandingsPdfGenerator.generateStandingsPdf(context, activeMatchweek.value, rankedLeaderboard)
    }

    fun processScannedAdminResultsQr(qrContent: String) {
        viewModelScope.launch {
            try {
                val json = FncFileCodec.decodeFncString(qrContent)
                val payloadType = json.optString("type", "")
                val isSupported = payloadType == "FP_STANDINGS_RESULTS_EXPORT" ||
                    payloadType == "FP_GAMEWEEK_RESULTS" ||
                    payloadType == "FP_GAMEWEEK_SYNC" ||
                    json.has("results") ||
                    json.has("leaderboard")

                if (isSupported) {
                    applyAdminResultsPayload(json)
                } else {
                    _scanMessage.value = "Unrecognized Results / Standings payload."
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _scanMessage.value = "Error reading Admin Sync payload: ${e.localizedMessage}"
            }
        }
    }

    fun importStandingsAndResultsFromJson(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                val fileContent = inputStream?.bufferedReader().use { it?.readText() } ?: return@launch
                val json = FncFileCodec.decodeFncString(fileContent)
                applyAdminResultsPayload(json)
            } catch (e: Exception) {
                e.printStackTrace()
                _scanMessage.value = "Error importing standings .fnc file: ${e.localizedMessage}"
            }
        }
    }

    private suspend fun applyAdminResultsPayload(json: JSONObject) {
        val matchweek = json.optInt("matchweek", activeMatchweek.value)
        val lockedAt = json.optLong("lockedAt", System.currentTimeMillis())
        val batchId = json.optString("batchId", AppSettings.currentBatchId.value ?: "")

        if (json.has("fixtures")) {
            val fixturesArray = json.getJSONArray("fixtures")
            val teamsToInsert = mutableListOf<TeamEntity>()
            val publishedFixtures = mutableListOf<FixtureEntity>()
            for (i in 0 until fixturesArray.length()) {
                val fObj = fixturesArray.getJSONObject(i)
                val fId = fObj.optInt("id", matchweek * 100 + i + 1)
                val hName = fObj.optString("homeTeamName", "Home")
                val aName = fObj.optString("awayTeamName", "Away")
                val hShort = fObj.optString("homeTeamShort", hName.take(3).uppercase())
                val aShort = fObj.optString("awayTeamShort", aName.take(3).uppercase())
                val hId = fObj.optInt("homeTeamId", i * 2 + 1001)
                val aId = fObj.optInt("awayTeamId", i * 2 + 1002)
                val league = fObj.optString("league", "Premier League")

                teamsToInsert.add(
                    TeamEntity(
                        id = hId,
                        name = hName,
                        shortName = hShort,
                        logoUrl = PremierLeagueApiRepository.getAssetLogoPath(getApplication(), hName, league) ?: ""
                    )
                )
                teamsToInsert.add(
                    TeamEntity(
                        id = aId,
                        name = aName,
                        shortName = aShort,
                        logoUrl = PremierLeagueApiRepository.getAssetLogoPath(getApplication(), aName, league) ?: ""
                    )
                )
                publishedFixtures.add(
                    FixtureEntity(
                        id = fId,
                        matchweek = fObj.optInt("matchweek", matchweek),
                        homeTeamId = hId,
                        awayTeamId = aId,
                        kickoffTimestamp = fObj.optLong("kickoffTimestamp", System.currentTimeMillis()),
                        homeScore = null,
                        awayScore = null,
                        isFinished = false,
                        isCanceled = false
                    )
                )
            }
            dao.insertTeams(teamsToInsert)
            dao.deleteFixturesForMatchweek(matchweek)
            dao.insertFixtures(publishedFixtures)
        }

        if (json.has("results")) {
            val resultsArray = json.getJSONArray("results")
            val resultMap = mutableMapOf<Int, Triple<Int, Int, Boolean>>()

            for (i in 0 until resultsArray.length()) {
                val resObj = resultsArray.getJSONObject(i)
                val fixtureId = resObj.getInt("fixtureId")
                val homeScore = resObj.optInt("homeScore", 0)
                val awayScore = resObj.optInt("awayScore", 0)
                val isCanceled = resObj.optBoolean("isCanceled", false)

                resultMap[fixtureId] = Triple(homeScore, awayScore, isCanceled)
                if (isCanceled) {
                    dao.updateFixtureResult(fixtureId, null, null, isFinished = true, isCanceled = true)
                    dao.updatePredictionPoints(fixtureId, 0)
                } else {
                    dao.updateFixtureResult(fixtureId, homeScore, awayScore, isFinished = true, isCanceled = false)
                }
            }

            val userFixtures = dao.getFixturesForMatchweek(matchweek).first()
            userFixtures.forEach { f ->
                if (f.predictedHomeScore != null && f.predictedAwayScore != null) {
                    val actual = resultMap[f.fixtureId]
                    if (actual != null) {
                        val pts = ScoringCalculator.calculatePoints(
                            predHome = f.predictedHomeScore,
                            predAway = f.predictedAwayScore,
                            actualHome = actual.first,
                            actualAway = actual.second,
                            isCanceled = actual.third
                        )
                        dao.updatePredictionPoints(f.fixtureId, pts)
                    }
                }
            }
        }

        if (json.has("leaderboard")) {
            val leaderboardArray = json.getJSONArray("leaderboard")
            val leaderboardEntries = mutableListOf<LeaderboardEntity>()
            for (i in 0 until leaderboardArray.length()) {
                val lObj = leaderboardArray.getJSONObject(i)
                leaderboardEntries.add(
                    LeaderboardEntity(
                        matchweek = matchweek,
                        username = lObj.getString("username"),
                        deviceId = lObj.getString("deviceId"),
                        points = lObj.getInt("points"),
                        exactScores = lObj.optInt("exact", 0),
                        marginScores = lObj.optInt("margin", 0),
                        outcomeScores = lObj.optInt("outcome", 0)
                    )
                )
            }
            dao.deleteLeaderboardForMatchweek(matchweek)
            dao.insertLeaderboardEntries(leaderboardEntries)
        }

        if (json.has("allPredictions")) {
            val allPredsArray = json.getJSONArray("allPredictions")
            val participantPredictionsList = mutableListOf<ParticipantPredictionEntity>()
            for (i in 0 until allPredsArray.length()) {
                val obj = allPredsArray.getJSONObject(i)
                participantPredictionsList.add(
                    ParticipantPredictionEntity(
                        matchweek = matchweek,
                        username = obj.getString("username"),
                        deviceId = obj.getString("deviceId"),
                        predictionsJson = obj.getString("predictionsJson"),
                        isSharedToAdmin = true
                    )
                )
            }
            dao.deleteParticipantPredictionsForMatchweek(matchweek)
            dao.insertParticipantPredictions(participantPredictionsList)
        }

        AppSettings.setActiveMatchweek(matchweek, batchId)
        AppSettings.setAdminLocked(true, lockedAt, batchId)
        _scanMessage.value = "MW $matchweek Sync & Standings imported successfully! Predictions locked by Admin."
    }

    fun clearScanMessage() {
        _scanMessage.value = null
    }
}
