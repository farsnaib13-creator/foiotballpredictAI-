package com.example.footballpredict

import android.app.Application
import android.os.Looper
import android.util.Base64
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.footballpredict.data.activation.ActivationManager
import com.example.footballpredict.data.db.FixtureEntity
import com.example.footballpredict.data.db.FootballDatabase
import com.example.footballpredict.data.db.ParticipantPredictionEntity
import com.example.footballpredict.data.db.TeamEntity
import com.example.footballpredict.data.scoring.ScoringCalculator
import com.example.footballpredict.data.settings.AppSettings
import com.example.footballpredict.ui.picks.MyPicksScreen
import com.example.footballpredict.ui.picks.MyPicksViewModel
import com.example.footballpredict.ui.predictions.PredictionsScreen
import com.example.footballpredict.ui.predictions.PredictionsViewModel
import com.example.footballpredict.ui.standings.StandingsScreen
import com.example.footballpredict.ui.standings.StandingsViewModel
import com.example.footballpredict.util.WifiDirectTransferHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UserAppFunctionalityTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: FootballDatabase

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        db = FootballDatabase.getDatabase(app)
        AppSettings.init(app)
        AppSettings.resetForTesting()
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
        }
    }

    private fun waitUntil(timeoutMs: Long = 5000, condition: () -> Boolean) {
        val start = System.currentTimeMillis()
        while (!condition()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (System.currentTimeMillis() - start > timeoutMs) {
                throw AssertionError("Timed out waiting for condition after ${timeoutMs}ms")
            }
            Thread.sleep(30)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun sampleFixturesJson(matchweek: Int = 11, batchId: String = "mw_11_batch_a"): String {
        return JSONObject().apply {
            put("type", "FP_GAMEWEEK_FIXTURES_EXPORT")
            put("fromAdmin", true)
            put("matchweek", matchweek)
            put("batchId", batchId)
            put("fixtures", JSONArray().apply {
                put(JSONObject().apply {
                    put("id", matchweek * 100 + 1)
                    put("matchweek", matchweek)
                    put("homeTeamId", 1001)
                    put("homeTeamName", "Arsenal")
                    put("homeTeamShort", "ARS")
                    put("awayTeamId", 1002)
                    put("awayTeamName", "Chelsea")
                    put("awayTeamShort", "CHE")
                    put("league", "Premier League")
                    put("kickoffTimestamp", System.currentTimeMillis() + 86_400_000L)
                })
                put(JSONObject().apply {
                    put("id", matchweek * 100 + 2)
                    put("matchweek", matchweek)
                    put("homeTeamId", 1003)
                    put("homeTeamName", "Real Madrid")
                    put("homeTeamShort", "RMA")
                    put("awayTeamId", 1004)
                    put("awayTeamName", "FC Barcelona")
                    put("awayTeamShort", "FCB")
                    put("league", "LaLiga")
                    put("kickoffTimestamp", System.currentTimeMillis() + 90_000_000L)
                })
            })
        }.toString()
    }

    @Test
    fun scoringCalculator_canceledMatchGivesZeroPoints() {
        assertEquals(0, ScoringCalculator.calculatePoints(0, 0, 0, 0, isCanceled = true))
        assertEquals(ScoringCalculator.AccuracyType.CANCELED, ScoringCalculator.getAccuracyType(0, 0, 0, 0, isCanceled = true))
        assertEquals(3, ScoringCalculator.calculatePoints(0, 0, 0, 0, isCanceled = false))
    }

    @Test
    fun endToEnd_multiUsernameDuplicateBlockSharingLockCanceledStandingsAndNextWeekUnlock() = runBlocking {
        val predictionsVm = PredictionsViewModel(app)
        val standingsVm = StandingsViewModel(app)
        val myPicksVm = MyPicksViewModel(app)

        // 1. Load dummy fixtures via QR / JSON
        predictionsVm.updateFixturesFromQr(sampleFixturesJson(11, "mw_11_batch_a"))
        waitUntil {
            runBlocking(Dispatchers.IO) { db.footballDao().getFixturesForMatchweek(11).first().size == 2 }
        }

        val loadedFixtures = db.footballDao().getFixturesForMatchweek(11).first()
        predictionsVm.updatePredictorIdentity("Alice")
        predictionsVm.submitPrediction(loadedFixtures[0], 0, 0) // 0-0 on 1101
        predictionsVm.submitPrediction(loadedFixtures[1], 2, 1) // 2-1 on 1102

        waitUntil {
            runBlocking(Dispatchers.IO) {
                db.footballDao().getFixturesForMatchweek(11).first().count { it.predictedHomeScore != null } == 2
            }
        }

        // 2. Lock predictions for Alice -> sends to All Picks & clears draft for next username
        predictionsVm.lockAndSavePredictions()
        waitUntil {
            predictionsVm.lastSubmissionPayloadJson.value != null &&
                runBlocking(Dispatchers.IO) { db.footballDao().getParticipantPredictions(11).first().size == 1 }
        }

        val subJson = predictionsVm.lastSubmissionPayloadJson.value!!
        assertTrue(subJson.contains("FP_SUB"))
        assertTrue(subJson.contains("Alice"))

        // Duplicate username ("Alice" or "alice") MUST NOT be allowed even on the same device!
        predictionsVm.updatePredictorIdentity("alice")
        predictionsVm.submitPrediction(loadedFixtures[0], 1, 0)
        waitUntil {
            runBlocking(Dispatchers.IO) { db.footballDao().getFixturesForMatchweek(11).first().any { it.predictedHomeScore == 1 } }
        }
        predictionsVm.lockAndSavePredictions()
        waitUntil { predictionsVm.predictionError.value?.contains("already used", ignoreCase = true) == true }
        assertEquals(1, db.footballDao().getParticipantPredictions(11).first().size)

        // Different username ("Bob") on the SAME device MUST be allowed and MUST NOT delete Alice!
        predictionsVm.updatePredictorIdentity("Bob")
        predictionsVm.submitPrediction(loadedFixtures[0], 1, 1)
        predictionsVm.submitPrediction(loadedFixtures[1], 1, 0)
        waitUntil {
            runBlocking(Dispatchers.IO) { db.footballDao().getFixturesForMatchweek(11).first().first { it.fixtureId == 1102 }.predictedHomeScore == 1 }
        }
        predictionsVm.lockAndSavePredictions()
        waitUntil {
            runBlocking(Dispatchers.IO) { db.footballDao().getParticipantPredictions(11).first().size == 2 }
        }

        val picksBeforeShare = db.footballDao().getParticipantPredictions(11).first()
        val alicePick = picksBeforeShare.first { it.username == "Alice" }
        val bobPick = picksBeforeShare.first { it.username == "Bob" }
        assertFalse(alicePick.isSharedToAdmin)
        assertFalse(bobPick.isSharedToAdmin)

        // 3. Test All Picks share-lock behavior:
        // Mark Alice shared -> cannot delete Alice, CAN delete unshared Bob, and CAN still add new username (Charlie) until Admin locks!
        db.footballDao().markParticipantPredictionsShared(listOf(alicePick.id))
        myPicksVm.deletePrediction(alicePick.id)
        waitUntil { myPicksVm.scanMessage.value?.contains("already shared", ignoreCase = true) == true }
        assertEquals(2, db.footballDao().getParticipantPredictions(11).first().size)

        myPicksVm.deletePrediction(bobPick.id)
        waitUntil {
            runBlocking(Dispatchers.IO) { db.footballDao().getParticipantPredictions(11).first().size == 1 }
        }

        // Re-add Bob cleanly using a different username still works after sharing Alice
        predictionsVm.updatePredictorIdentity("Bob")
        predictionsVm.submitPrediction(loadedFixtures[0], 1, 1)
        predictionsVm.submitPrediction(loadedFixtures[1], 1, 0)
        waitUntil {
            runBlocking(Dispatchers.IO) { db.footballDao().getFixturesForMatchweek(11).first().count { it.predictedHomeScore != null } == 2 }
        }
        predictionsVm.lockAndSavePredictions()
        waitUntil {
            runBlocking(Dispatchers.IO) { db.footballDao().getParticipantPredictions(11).first().size == 2 }
        }

        // 4. Calculate local standings with match 1101 CANCELED and 1102 = 2-1
        standingsVm.saveMatchScoresAndCalculateStandingsLocally(
            resultMap = mapOf(1101 to (0 to 0), 1102 to (2 to 1)),
            statusMap = mapOf(1101 to false, 1102 to true),
            canceledMap = mapOf(1101 to true, 1102 to false)
        )
        waitUntil {
            runBlocking(Dispatchers.IO) { db.footballDao().getOverallLeaderboard().first().size == 2 }
        }

        // Recalculate a second time -> NO duplicate leaderboard rows!
        standingsVm.saveMatchScoresAndCalculateStandingsLocally(
            resultMap = mapOf(1101 to (0 to 0), 1102 to (2 to 1)),
            statusMap = mapOf(1101 to false, 1102 to true),
            canceledMap = mapOf(1101 to true, 1102 to false)
        )
        waitUntil { standingsVm.scanMessage.value != null }

        val leaderboard = db.footballDao().getOverallLeaderboard().first()
        assertEquals(2, leaderboard.size)
        val aliceScore = leaderboard.first { it.username == "Alice" }
        val bobScore = leaderboard.first { it.username == "Bob" }
        assertEquals(3, aliceScore.points) // 0 canceled + 3 exact
        assertEquals(2, bobScore.points)   // 0 canceled + 2 margin (1-0 vs 2-1)

        // Verify Standings Share (.fnc + JSON + PDF)
        val shareJson = standingsVm.buildStandingsShareJson()
        assertTrue(shareJson.contains("FP_STANDINGS_RESULTS_EXPORT"))
        assertTrue(shareJson.contains("Alice"))
        val pdfUri = standingsVm.exportStandingsPdfUri(app, leaderboard.mapIndexed { i, e -> (i + 1) to e })
        assertNotNull(pdfUri)

        // 5. Receive Admin All-Picks / Results sync -> permanently locks GW 11 on user app
        val adminExportJson = JSONObject().apply {
            put("type", "FP_STANDINGS_RESULTS_EXPORT")
            put("fromAdmin", true)
            put("isLocked", true)
            put("batchId", "mw_11_batch_a")
            put("matchweek", 11)
            put("results", JSONArray().apply {
                put(JSONObject().apply { put("fixtureId", 1101); put("homeScore", 0); put("awayScore", 0); put("isCanceled", true) })
                put(JSONObject().apply { put("fixtureId", 1102); put("homeScore", 3); put("awayScore", 1); put("isCanceled", false) })
            })
            put("leaderboard", JSONArray().apply {
                put(JSONObject().apply { put("username", "Alice"); put("deviceId", alicePick.deviceId); put("points", 1); put("exact", 0); put("margin", 0); put("outcome", 1) })
                put(JSONObject().apply { put("username", "Bob"); put("deviceId", alicePick.deviceId); put("points", 1); put("exact", 0); put("margin", 0); put("outcome", 1) })
            })
        }.toString()
        val encodedFnc = Base64.encodeToString(adminExportJson.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

        standingsVm.processScannedAdminResultsQr(encodedFnc)
        waitUntil { AppSettings.isAdminLocked.value }

        // Cannot place or delete picks when Admin locked
        predictionsVm.updatePredictorIdentity("Charlie")
        predictionsVm.lockAndSavePredictions()
        waitUntil { predictionsVm.predictionError.value?.contains("locked", ignoreCase = true) == true }

        myPicksVm.deletePrediction(db.footballDao().getParticipantPredictions(11).first().first().id)
        waitUntil { myPicksVm.scanMessage.value?.contains("locked", ignoreCase = true) == true }

        // Re-importing the SAME locked GW 11 batch MUST NOT unlock!
        predictionsVm.updateFixturesFromQr(sampleFixturesJson(11, "mw_11_batch_a"))
        waitUntil { predictionsVm.predictionError.value?.contains("Wait for the next matchweek", ignoreCase = true) == true }
        assertTrue(AppSettings.isAdminLocked.value)

        // Importing NEXT matchweek (GW 12) fixtures MUST unlock for the new matchweek!
        predictionsVm.updateFixturesFromQr(sampleFixturesJson(12, "mw_12_batch_new"))
        waitUntil { !AppSettings.isAdminLocked.value && AppSettings.activeMatchweek.value == 12 }
        assertEquals(2, db.footballDao().getFixturesForMatchweek(12).first().size)
    }

    @Test
    fun wifiDirectTransfer_receivesFixturesOverTcpAndLoadsIntoDb() = runBlocking {
        val predictionsVm = PredictionsViewModel(app)
        val boundPort = CompletableDeferred<Int>()
        val payloadReceived = CompletableDeferred<String>()

        val serverJob = launch(Dispatchers.IO) {
            WifiDirectTransferHelper.startServer(
                port = 0,
                onServerStarted = { port -> boundPort.complete(port) },
                onDataReceived = { data -> payloadReceived.complete(data) }
            )
        }

        val port = withTimeout(5000) { boundPort.await() }
        val payload = sampleFixturesJson(11, "mw_11_wifi")
        val transferResult = WifiDirectTransferHelper.sendDataToIpWithStatus("127.0.0.1", port, payload)
        assertTrue(transferResult.success)

        val received = withTimeout(5000) { payloadReceived.await() }
        predictionsVm.updateFixturesFromQr(received)

        waitUntil {
            runBlocking(Dispatchers.IO) { db.footballDao().getFixturesForMatchweek(11).first().size == 2 }
        }
        val fixtures = db.footballDao().getFixturesForMatchweek(11).first()
        assertEquals("Arsenal", fixtures[0].homeTeamName)
        assertEquals("Real Madrid", fixtures[1].homeTeamName)

        serverJob.cancelAndJoin()
    }

    @Test
    fun composeUi_standingsMatchCanceledExportAndWifiDirectButtonsWork() {
        runBlocking(Dispatchers.IO) {
            db.footballDao().insertTeams(
                listOf(
                    TeamEntity(1001, "Arsenal", "ARS", ""),
                    TeamEntity(1002, "Chelsea", "CHE", "")
                )
            )
            db.footballDao().insertFixtures(
                listOf(
                    FixtureEntity(
                        id = 1101,
                        matchweek = 11,
                        homeTeamId = 1001,
                        awayTeamId = 1002,
                        kickoffTimestamp = System.currentTimeMillis() + 3_600_000L
                    )
                )
            )
        }

        val standingsVm = StandingsViewModel(app)

        composeTestRule.setContent {
            MaterialTheme {
                StandingsScreen(viewModel = standingsVm)
            }
        }
        waitUntil { standingsVm.fixturesForStandings.value.isNotEmpty() }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("standings_scores_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("match_canceled_button_1101").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("CANCELED (0 PTS)").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("standings_calculate_button").performClick()
        composeTestRule.waitForIdle()

        waitUntil {
            runBlocking(Dispatchers.IO) {
                db.footballDao().getFixturesForMatchweek(11).first().firstOrNull()?.isCanceled == true
            }
        }

        composeTestRule.onNodeWithTag("standings_scan_qr_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("standings_wifi_direct_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Close").performClick()
        composeTestRule.waitForIdle()

        // Verify Export & Share dialog opens with PDF, .fnc, and Wi-Fi Direct options
        composeTestRule.onNodeWithTag("standings_export_button").performClick()
        waitUntil {
            composeTestRule.onAllNodesWithTag("standings_export_pdf_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("standings_export_pdf_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("standings_export_fnc_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("wifi_send_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun composeUi_predictionsShowsWifiDirectControlsAndLockBanner() {
        val predictionsVm = PredictionsViewModel(app)

        composeTestRule.setContent {
            MaterialTheme {
                PredictionsScreen(viewModel = predictionsVm, onNavigateToStandings = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("predictions_header_wifi_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("predictions_empty_wifi_button").performScrollTo().assertIsDisplayed()

        AppSettings.setAdminLocked(true, System.currentTimeMillis(), "mw_11")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("predictions_admin_lock_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("predictions_lock_button").assertIsNotEnabled()
    }

    @Test
    fun composeUi_myPicksShowsSearchThisDeviceBadgeAndShareControls() {
        val localDeviceId = ActivationManager(app).getDeviceId()
        runBlocking(Dispatchers.IO) {
            db.footballDao().insertParticipantPredictions(
                listOf(
                    ParticipantPredictionEntity(
                        id = 1,
                        matchweek = 11,
                        username = "LocalHero",
                        deviceId = localDeviceId,
                        predictionsJson = "[]",
                        isSharedToAdmin = false
                    ),
                    ParticipantPredictionEntity(
                        id = 2,
                        matchweek = 11,
                        username = "RemoteStar",
                        deviceId = "remote-device-99",
                        predictionsJson = "[]",
                        isSharedToAdmin = true
                    )
                )
            )
        }

        val myPicksVm = MyPicksViewModel(app)

        composeTestRule.setContent {
            MaterialTheme {
                MyPicksScreen(viewModel = myPicksVm)
            }
        }
        waitUntil { myPicksVm.participantPredictions.value.size == 2 }
        composeTestRule.waitForIdle()

        // Verify THIS DEVICE badge and delete button for unshared pick
        composeTestRule.onNodeWithText("THIS DEVICE").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mypicks_delete_button_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mypicks_delete_button_2").assertDoesNotExist()

        // Filter with Search bar
        composeTestRule.onNodeWithTag("mypicks_search_input").performTextInput("Local")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("@LocalHero").assertIsDisplayed()
        composeTestRule.onNodeWithText("@RemoteStar").assertDoesNotExist()

        composeTestRule.onNodeWithTag("mypicks_receive_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("mypicks_receive_wifi_button").assertIsDisplayed()
    }
}
