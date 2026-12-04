package com.example.footballpredict.ui.standings

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.footballpredict.data.activation.ActivationManager
import com.example.footballpredict.data.db.FixtureWithTeams
import com.example.footballpredict.data.db.FootballDatabase
import com.example.footballpredict.data.db.LeaderboardEntity
import com.example.footballpredict.data.db.ParticipantPredictionEntity
import com.example.footballpredict.data.db.TeamEntity
import com.example.footballpredict.data.scoring.ScoringCalculator
import com.example.footballpredict.util.FncFileCodec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class StandingsViewModel(application: Application) : AndroidViewModel(application) {

    private val db = FootballDatabase.getDatabase(application)
    private val dao = db.footballDao()
    private val activationManager = ActivationManager(application)

    val currentUsername: StateFlow<String> = activationManager.userProfileFlow
        .map { it.username }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val standings: StateFlow<List<TeamEntity>> = dao.getStandings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val participantLeaderboard: StateFlow<List<LeaderboardEntity>> = dao.getOverallLeaderboard()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val participantPredictions: StateFlow<List<ParticipantPredictionEntity>> = dao.getParticipantPredictions(11)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val fixturesForStandings: StateFlow<List<FixtureWithTeams>> = dao.getFixturesForMatchweek(11)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _scanMessage = MutableStateFlow<String?>(null)
    val scanMessage: StateFlow<String?> = _scanMessage.asStateFlow()

    fun saveMatchScoresAndCalculateStandingsLocally(resultMap: Map<Int, Pair<Int, Int>>, statusMap: Map<Int, Boolean>) {
        viewModelScope.launch {
            try {
                val matchweek = 11
                val allPreds = dao.getParticipantPredictions(matchweek).first()
                val leaderboardEntries = mutableListOf<LeaderboardEntity>()

                resultMap.forEach { (fixtureId, score) ->
                    val isFinished = statusMap[fixtureId] == true
                    if (isFinished) {
                        dao.updateFixtureResult(fixtureId, score.first, score.second, isFinished = true)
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

                            val isFinished = statusMap[fId] == true
                            if (isFinished) {
                                val actual = resultMap[fId]
                                if (actual != null) {
                                    val pts = ScoringCalculator.calculatePoints(pHome, pAway, actual.first, actual.second)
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

                dao.insertLeaderboardEntries(leaderboardEntries)
                _scanMessage.value = "Match scores saved and standings calculated successfully!"
            } catch (e: Exception) {
                e.printStackTrace()
                _scanMessage.value = "Error calculating standings: ${e.localizedMessage}"
            }
        }
    }

    fun processScannedAdminResultsQr(qrContent: String) {
        viewModelScope.launch {
            try {
                if (qrContent.contains("FP_GAMEWEEK_RESULTS") || qrContent.contains("FP_GAMEWEEK_SYNC")) {
                    val json = JSONObject(qrContent)
                    val matchweek = json.getInt("matchweek")

                    if (json.has("fixtures")) {
                        val fixturesArray = json.getJSONArray("fixtures")
                        val publishedFixtures = mutableListOf<com.example.footballpredict.data.db.FixtureEntity>()
                        for (i in 0 until fixturesArray.length()) {
                            val fObj = fixturesArray.getJSONObject(i)
                            publishedFixtures.add(
                                com.example.footballpredict.data.db.FixtureEntity(
                                    id = fObj.getInt("id"),
                                    matchweek = fObj.getInt("matchweek"),
                                    homeTeamId = fObj.getInt("homeTeamId"),
                                    awayTeamId = fObj.getInt("awayTeamId"),
                                    kickoffTimestamp = fObj.getLong("kickoffTimestamp"),
                                    homeScore = null,
                                    awayScore = null,
                                    isFinished = false
                                )
                            )
                        }
                        dao.deleteFixturesForMatchweek(matchweek)
                        dao.insertFixtures(publishedFixtures)
                    }

                    if (json.has("results")) {
                        val resultsArray = json.getJSONArray("results")
                        val resultMap = mutableMapOf<Int, Pair<Int, Int>>()

                        for (i in 0 until resultsArray.length()) {
                            val resObj = resultsArray.getJSONObject(i)
                            val fixtureId = resObj.getInt("fixtureId")
                            val homeScore = resObj.getInt("homeScore")
                            val awayScore = resObj.getInt("awayScore")

                            resultMap[fixtureId] = homeScore to awayScore
                            dao.updateFixtureResult(fixtureId, homeScore, awayScore, isFinished = true)
                        }

                        val userFixtures = dao.getFixturesForMatchweek(matchweek).first()
                        userFixtures.forEach { f ->
                            if (f.predictedHomeScore != null && f.predictedAwayScore != null) {
                                val actual = resultMap[f.fixtureId]
                                if (actual != null) {
                                    val pts = ScoringCalculator.calculatePoints(
                                        f.predictedHomeScore,
                                        f.predictedAwayScore,
                                        actual.first,
                                        actual.second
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
                                    predictionsJson = obj.getString("predictionsJson")
                                )
                            )
                        }
                        dao.insertParticipantPredictions(participantPredictionsList)
                    }

                    com.example.footballpredict.data.settings.AppSettings.setAdminLocked(true)
                    _scanMessage.value = "MW $matchweek Sync & All Picks updated successfully! Predictions locked by Admin."

                } else {
                    _scanMessage.value = "Unrecognized QR Code payload."
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _scanMessage.value = "Error reading Admin Sync QR: ${e.localizedMessage}"
            }
        }
    }

    fun importStandingsAndResultsFromJson(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                val fileContent = inputStream?.bufferedReader().use { it?.readText() } ?: return@launch
                val json = FncFileCodec.decodeFncString(fileContent)
                val matchweek = json.optInt("matchweek", 11)

                if (json.has("results")) {
                    val resultsArray = json.getJSONArray("results")
                    for (i in 0 until resultsArray.length()) {
                        val resObj = resultsArray.getJSONObject(i)
                        val fixtureId = resObj.getInt("fixtureId")
                        val homeScore = resObj.getInt("homeScore")
                        val awayScore = resObj.getInt("awayScore")
                        dao.updateFixtureResult(fixtureId, homeScore, awayScore, isFinished = true)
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
                                predictionsJson = obj.getString("predictionsJson")
                            )
                        )
                    }
                    dao.insertParticipantPredictions(participantPredictionsList)
                }

                com.example.footballpredict.data.settings.AppSettings.setAdminLocked(true)
                _scanMessage.value = "Standings and results successfully imported for GW $matchweek! Predictions locked by Admin."
            } catch (e: Exception) {
                e.printStackTrace()
                _scanMessage.value = "Error importing standings .fnc file: ${e.localizedMessage}"
            }
        }
    }

    fun clearScanMessage() {
        _scanMessage.value = null
    }
}
