package com.example.footballpredict.ui.test

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.footballpredict.data.activation.ActivationManager
import com.example.footballpredict.data.db.FixtureWithTeams
import com.example.footballpredict.data.db.FootballDatabase
import com.example.footballpredict.data.db.LeaderboardEntity
import com.example.footballpredict.data.scoring.ScoringCalculator
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.json.JSONArray

data class UserTestScoreBreakdown(
    val totalPoints: Int,
    val exactCount: Int,
    val marginCount: Int,
    val outcomeCount: Int
)

class TestPredictionViewModel(application: Application) : AndroidViewModel(application) {
    private val db = FootballDatabase.getDatabase(application)
    private val dao = db.footballDao()
    private val activationManager = ActivationManager(application)

    val currentMatchweek = 11

    val fixtures: StateFlow<List<FixtureWithTeams>> = dao.getFixturesForMatchweek(currentMatchweek)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentUsername: StateFlow<String> = activationManager.userProfileFlow
        .map { it.username }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "Predictor")

    val userImportedPredictions: StateFlow<Map<Int, Pair<Int, Int>>> = combine(
        currentUsername,
        dao.getParticipantPredictions(currentMatchweek)
    ) { username, picks ->
        val userPickEntity = picks.firstOrNull { it.username.equals(username, ignoreCase = true) }
        val map = mutableMapOf<Int, Pair<Int, Int>>()
        if (userPickEntity != null) {
            try {
                val arr = JSONArray(userPickEntity.predictionsJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val fId = obj.optInt("fixtureId", 0)
                    val hScore = obj.optInt("homeScore", 0)
                    val aScore = obj.optInt("awayScore", 0)
                    if (fId > 0) {
                        map[fId] = hScore to aScore
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        map
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _calculatedStandings = MutableStateFlow<List<LeaderboardEntity>>(emptyList())
    val calculatedStandings: StateFlow<List<LeaderboardEntity>> = _calculatedStandings.asStateFlow()

    private val _userStandingRank = MutableStateFlow<Pair<Int, Int>?>(null)
    val userStandingRank: StateFlow<Pair<Int, Int>?> = _userStandingRank.asStateFlow()

    private val _userScoreBreakdown = MutableStateFlow<UserTestScoreBreakdown?>(null)
    val userScoreBreakdown: StateFlow<UserTestScoreBreakdown?> = _userScoreBreakdown.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun calculateStandingsWithScores(scoreMap: Map<Int, Pair<Int, Int>>, onCanProceed: (Boolean) -> Unit) {
        viewModelScope.launch {
            val importedPicks = dao.getParticipantPredictions(currentMatchweek).first()
            val importedLeaderboard = dao.getOverallLeaderboard().first()

            if (importedPicks.isEmpty() && importedLeaderboard.isEmpty()) {
                _statusMessage.value = "Participant predictions and standings data have not been imported yet! Please import the Standings JSON file from the Admin first."
                onCanProceed(false)
                return@launch
            }

            onCanProceed(true)
            val currentFixtures = fixtures.value
            val username = currentUsername.value.ifBlank { "Predictor" }
            val deviceId = activationManager.getDeviceId()

            val importedPicksMap = userImportedPredictions.value
            var userPoints = 0
            var exacts = 0
            var margins = 0
            var outcomes = 0

            currentFixtures.forEach { f ->
                val simulated = scoreMap[f.fixtureId] ?: (2 to 1)
                val predPair = importedPicksMap[f.fixtureId] ?: (f.predictedHomeScore to f.predictedAwayScore).let { (h, a) -> (h ?: 0) to (a ?: 0) }
                val predHome = predPair.first
                val predAway = predPair.second

                val pts = ScoringCalculator.calculatePoints(
                    predHome = predHome,
                    predAway = predAway,
                    actualHome = simulated.first,
                    actualAway = simulated.second,
                    isCanceled = f.isCanceled
                )
                userPoints += pts
                when (pts) {
                    3 -> exacts++
                    2 -> margins++
                    1 -> outcomes++
                }
            }

            _userScoreBreakdown.value = UserTestScoreBreakdown(
                totalPoints = userPoints,
                exactCount = exacts,
                marginCount = margins,
                outcomeCount = outcomes
            )

            val userEntry = LeaderboardEntity(
                matchweek = currentMatchweek,
                username = username,
                deviceId = deviceId,
                points = userPoints,
                exactScores = exacts,
                marginScores = margins,
                outcomeScores = outcomes
            )

            dao.deleteLeaderboardForMatchweek(currentMatchweek)
            dao.insertLeaderboardEntries(listOf(userEntry))

            val leaders = dao.getOverallLeaderboard().first()
            _calculatedStandings.value = leaders
            val index = leaders.indexOfFirst { it.username.equals(username, ignoreCase = true) }
            if (index != -1) {
                _userStandingRank.value = (index + 1) to leaders[index].points
            } else {
                _userStandingRank.value = 1 to userPoints
            }
        }
    }
}
