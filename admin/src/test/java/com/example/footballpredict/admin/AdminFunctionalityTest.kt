package com.example.footballpredict.admin

import android.app.Application
import android.os.Looper
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.footballpredict.admin.db.AdminDatabase
import com.example.footballpredict.admin.db.AdminMatchResultEntity
import com.example.footballpredict.admin.db.AdminSettings
import com.example.footballpredict.admin.scoring.ScoringCalculator
import com.example.footballpredict.admin.util.WifiDirectTransferHelper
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdminFunctionalityTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: AdminDatabase

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        db = AdminDatabase.getDatabase(app)
        AdminSettings.init(app)
        AdminSettings.resetForTesting()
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

    @Test
    fun scoringCalculator_canceledMatchReturnsZeroEvenForExactZeroZero() {
        assertEquals(3, ScoringCalculator.calculatePoints(0, 0, 0, 0, isCanceled = false))
        assertEquals(ScoringCalculator.AccuracyType.EXACT, ScoringCalculator.getAccuracyType(0, 0, 0, 0, isCanceled = false))

        assertEquals(0, ScoringCalculator.calculatePoints(0, 0, 0, 0, isCanceled = true))
        assertEquals(ScoringCalculator.AccuracyType.CANCELED, ScoringCalculator.getAccuracyType(0, 0, 0, 0, isCanceled = true))

        assertEquals(0, ScoringCalculator.calculatePoints(2, 1, 2, 1, isCanceled = true))
        assertEquals(ScoringCalculator.AccuracyType.CANCELED, ScoringCalculator.getAccuracyType(2, 1, 2, 1, isCanceled = true))
    }

    @Test
    fun adminViewModel_persistsFixturesDetectsDuplicatesPlacesSelfPredictionLocksAndClearsNextWeek() = runBlocking {
        val viewModel = AdminViewModel(app)
        viewModel.selectMatchweek(11)

        // 1. Add fixtures & verify persisted to Room and restored in a fresh ViewModel
        viewModel.addMatchFixture("Premier League", "Arsenal", "Chelsea", "21 Nov 2026", "15:00")
        viewModel.addMatchFixture("Premier League", "Liverpool", "Manchester City", "21 Nov 2026", "17:30")
        waitUntil {
            runBlocking(Dispatchers.IO) { db.adminDao().getFixturesForMatchweek(11).first().size == 2 }
        }
        val persistedFixtures = db.adminDao().getFixturesForMatchweek(11).first()
        val f1Id = persistedFixtures[0].id
        val f2Id = persistedFixtures[1].id

        val freshVm = AdminViewModel(app)
        waitUntil { freshVm.publishedFixtures.value.size == 2 }

        val fixturesExport = viewModel.generateGameweekFixturesJsonPayload(freshVm.publishedFixtures.value)
        assertEquals("FP_GAMEWEEK_FIXTURES_EXPORT", fixturesExport.getString("type"))
        assertTrue(fixturesExport.has("batchId"))
        assertEquals(2, fixturesExport.getJSONArray("fixtures").length())

        // 2. Receive Alice (dev-alice1), duplicate Alice (dev-alice2), and Bob
        val alice1Payload = JSONObject().apply {
            put("t", "FP_SUB")
            put("d", "dev-alice1")
            put("u", "Alice")
            put("mw", 11)
            put("p", JSONArray().apply {
                put(JSONObject().apply { put("id", f1Id); put("h", "Arsenal"); put("a", "Chelsea"); put("hs", 0); put("as", 0) })
                put(JSONObject().apply { put("id", f2Id); put("h", "Liverpool"); put("a", "Manchester City"); put("hs", 2); put("as", 1) })
            })
        }.toString()

        val aliceDupDevicePayload = JSONObject().apply {
            put("t", "FP_SUB")
            put("d", "dev-alice2")
            put("u", "Alice")
            put("mw", 11)
            put("p", JSONArray().apply {
                put(JSONObject().apply { put("id", f1Id); put("h", "Arsenal"); put("a", "Chelsea"); put("hs", 1); put("as", 1) })
                put(JSONObject().apply { put("id", f2Id); put("h", "Liverpool"); put("a", "Manchester City"); put("hs", 0); put("as", 0) })
            })
        }.toString()

        val bobPayload = JSONObject().apply {
            put("t", "FP_SUB")
            put("d", "dev-bob")
            put("u", "Bob")
            put("mw", 11)
            put("p", JSONArray().apply {
                put(JSONObject().apply { put("id", f1Id); put("h", "Arsenal"); put("a", "Chelsea"); put("hs", 1); put("as", 0) })
                put(JSONObject().apply { put("id", f2Id); put("h", "Liverpool"); put("a", "Manchester City"); put("hs", 2); put("as", 0) })
            })
        }.toString()

        viewModel.processScannedQrCode(alice1Payload)
        waitUntil { runBlocking(Dispatchers.IO) { db.adminDao().getPredictionsForMatchweek(11).first().size == 1 } }

        // Exact same payload from dev-alice1 ignored cleanly
        viewModel.processScannedQrCode(alice1Payload)
        waitUntil { viewModel.statusMessage.value?.contains("ignored", ignoreCase = true) == true }
        assertEquals(1, db.adminDao().getPredictionsForMatchweek(11).first().size)

        // Same username from dev-alice2 deterministically identified & flagged as duplicate!
        viewModel.processScannedQrCode(aliceDupDevicePayload)
        viewModel.processScannedQrCode(bobPayload)
        waitUntil { runBlocking(Dispatchers.IO) { db.adminDao().getPredictionsForMatchweek(11).first().size == 3 } }

        val mw11Preds = db.adminDao().getPredictionsForMatchweek(11).first()
        val aliceEntries = mw11Preds.filter { it.baseUsername.equals("Alice", ignoreCase = true) }
        assertEquals(2, aliceEntries.size)
        assertTrue(aliceEntries.all { it.isDuplicateUsername })
        assertTrue(aliceEntries.any { it.username == "Alice#ICE2" })

        // 3. Admin places self-prediction: duplicate "Alice" blocked, unique "CoachSam" allowed
        val dupAdminResult = CompletableDeferred<Boolean>()
        viewModel.placeAdminPrediction("Alice", mapOf(f1Id to (1 to 0), f2Id to (1 to 0))) { ok, _ ->
            dupAdminResult.complete(ok)
        }
        waitUntil { dupAdminResult.isCompleted }
        assertFalse(dupAdminResult.await())

        val okAdminResult = CompletableDeferred<Boolean>()
        viewModel.placeAdminPrediction("CoachSam", mapOf(f1Id to (2 to 2), f2Id to (2 to 1))) { ok, _ ->
            okAdminResult.complete(ok)
        }
        waitUntil { okAdminResult.isCompleted }
        assertTrue(okAdminResult.await())
        assertEquals(4, db.adminDao().getPredictionsForMatchweek(11).first().size)

        // 4. Share All Predictions -> locks Admin irreversibly & blocks further incoming/Admin predictions
        val allPicksPayload = viewModel.generateAllPredictionsExportPayloadJson()
        assertNotNull(allPicksPayload)
        assertTrue(allPicksPayload!!.contains("FP_ALL_PICKS_EXPORT"))
        assertTrue(viewModel.isMatchweekLocked.value)
        assertTrue(viewModel.isAllPicksShared.value)
        assertNotNull(viewModel.lockedAtTimestamp.value)

        // Cannot clear matchweek before all matches have results!
        val earlyClearResult = CompletableDeferred<Boolean>()
        viewModel.clearMatchweekAndStartNew { ok, _ -> earlyClearResult.complete(ok) }
        waitUntil { earlyClearResult.isCompleted }
        assertFalse(earlyClearResult.await())
        assertEquals(11, viewModel.selectedMatchweek.value)

        // Blocked incoming prediction while locked
        viewModel.processScannedQrCode(
            JSONObject().apply {
                put("t", "FP_SUB"); put("d", "dev-late"); put("u", "LateComer"); put("mw", 11); put("p", JSONArray())
            }.toString()
        )
        waitUntil { viewModel.statusMessage.value?.contains("locked", ignoreCase = true) == true }
        assertEquals(4, db.adminDao().getPredictionsForMatchweek(11).first().size)

        // 5. Enter results (1101 canceled, 1102 = 2-1) -> calculate standings -> clear matchweek & advance to GW 12
        val doneCalled = CompletableDeferred<Boolean>()
        viewModel.saveResultsAndCalculateStandings(
            listOf(
                AdminMatchResultEntity(fixtureId = f1Id, matchweek = 11, homeScore = 0, awayScore = 0, isCanceled = true),
                AdminMatchResultEntity(fixtureId = f2Id, matchweek = 11, homeScore = 2, awayScore = 1, isCanceled = false)
            )
        ) {
            doneCalled.complete(true)
        }
        withTimeout(5000) {
            while (!doneCalled.isCompleted) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(20)
            }
        }

        viewModel.setPrizes("100", "50", "25")
        val syncPayload = viewModel.generateGameweekSyncJsonPayload(requirePrizes = true)!!
        assertEquals("FP_STANDINGS_RESULTS_EXPORT", syncPayload.getString("type"))
        val leaderboardArr = syncPayload.getJSONArray("leaderboard")
        val aliceRow = (0 until leaderboardArr.length()).map { leaderboardArr.getJSONObject(it) }
            .first { it.getString("username") == "Alice" }
        assertEquals(3, aliceRow.getInt("points"))

        // Now all matches are finished -> Clear Matchweek & Post New succeeds and advances to GW 12 unlocked!
        val clearOk = CompletableDeferred<Boolean>()
        viewModel.clearMatchweekAndStartNew { ok, _ -> clearOk.complete(ok) }
        waitUntil { clearOk.isCompleted }
        assertTrue(clearOk.await())
        assertEquals(12, viewModel.selectedMatchweek.value)
        assertFalse(viewModel.isMatchweekLocked.value)
        assertNull(viewModel.lockedAtTimestamp.value)
        assertTrue(db.adminDao().getFixturesForMatchweek(11).first().isEmpty())
    }

    @Test
    fun adminLockUi_confirmationAndPasswordFlowLocksWithTimestampAndDisablesPredict() {
        val viewModel = AdminViewModel(app)
        viewModel.selectMatchweek(11)
        viewModel.addMatchFixture("Premier League", "Arsenal", "Chelsea", "27 Nov 2026", "15:00")
        waitUntil { viewModel.publishedFixtures.value.isNotEmpty() }

        composeTestRule.setContent {
            MaterialTheme {
                AdminAppContent(
                    viewModel = viewModel,
                    isDarkTheme = true,
                    onToggleTheme = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Navigate to Preds tab -> click Lock Week
        composeTestRule.onNodeWithText("Preds (0)").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_lock_matchweek_button").performClick()
        composeTestRule.waitForIdle()

        // Confirm lock dialog
        composeTestRule.onNodeWithTag("admin_lock_confirm_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_lock_confirm_yes").performClick()
        composeTestRule.waitForIdle()

        // Fallback Password dialog -> enter & confirm password
        composeTestRule.onNodeWithTag("admin_lock_password_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_password_input").performTextInput("9876")
        composeTestRule.onNodeWithTag("admin_password_confirm_input").performTextInput("9876")
        composeTestRule.onNodeWithTag("admin_password_verify_button").performClick()
        composeTestRule.waitForIdle()

        waitUntil { viewModel.isMatchweekLocked.value }

        // Top lock banner with timestamp is visible, locked card visible, no Lock/Unlock switch!
        composeTestRule.onNodeWithTag("admin_top_lock_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_locked_status_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_lock_matchweek_button").assertDoesNotExist()

        // Check Predict tab is locked too
        composeTestRule.onNodeWithText("Predict").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_predict_locked_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_predict_submit_button").assertIsNotEnabled()
    }

    @Test
    fun wifiDirectTransfer_unlockedAcceptsAndLockedRejectsRoundtrip() = runBlocking {
        var accepting = true
        val received = mutableListOf<String>()
        val boundPort = CompletableDeferred<Int>()
        val receivedSignal = AtomicInteger(0)

        val serverJob = launch(Dispatchers.IO) {
            WifiDirectTransferHelper.startServer(
                port = 0,
                isAccepting = { accepting },
                onServerStarted = { port -> boundPort.complete(port) },
                onDataReceived = { data ->
                    received.add(data)
                    receivedSignal.incrementAndGet()
                }
            )
        }

        val port = withTimeout(5000) { boundPort.await() }
        val samplePayload = """{"type":"FP_GAMEWEEK_FIXTURES_EXPORT","matchweek":11}"""

        val resUnlocked = WifiDirectTransferHelper.sendDataToIpWithStatus("127.0.0.1", port, samplePayload)
        assertTrue(resUnlocked.success)
        assertEquals(1, receivedSignal.get())
        assertEquals(samplePayload, received.first())

        accepting = false
        val resLocked = WifiDirectTransferHelper.sendDataToIpWithStatus("127.0.0.1", port, samplePayload)
        assertFalse(resLocked.success)
        assertTrue(resLocked.message.contains("locked", ignoreCase = true))
        assertEquals(1, receivedSignal.get())

        serverJob.cancelAndJoin()
    }

    @Test
    fun adminMatchResultsUi_clickMatchCanceledTogglesAndSavesCanceledResult() {
        val viewModel = AdminViewModel(app)
        viewModel.selectMatchweek(11)
        viewModel.updatePublishedFixtures(
            listOf(
                mapOf(
                    "id" to 1101,
                    "matchweek" to 11,
                    "homeTeamName" to "Arsenal",
                    "awayTeamName" to "Chelsea",
                    "league" to "Premier League",
                    "date" to "27 Nov 2026",
                    "time" to "15:00"
                ),
                mapOf(
                    "id" to 1102,
                    "matchweek" to 11,
                    "homeTeamName" to "Real Madrid",
                    "awayTeamName" to "FC Barcelona",
                    "league" to "LaLiga",
                    "date" to "27 Nov 2026",
                    "time" to "20:00"
                )
            )
        )

        var calculatedTriggered = false
        composeTestRule.setContent {
            val results by viewModel.currentMatchResults.collectAsState()
            MaterialTheme {
                AdminMatchResultsTab(
                    viewModel = viewModel,
                    selectedMatchweek = 11,
                    currentMatchResults = results,
                    onDoneCalculated = { calculatedTriggered = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("admin_match_canceled_button_1101").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("MATCH CANCELED (0 PTS)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Canceled ✓").assertIsDisplayed()

        composeTestRule.onNodeWithTag("admin_calculate_standings_button").performClick()
        composeTestRule.waitForIdle()

        waitUntil {
            calculatedTriggered && runBlocking(Dispatchers.IO) {
                db.adminDao().getMatchResultsForMatchweek(11).first().any { it.fixtureId == 1101 && it.isCanceled }
            }
        }

        val savedResults = runBlocking(Dispatchers.IO) { db.adminDao().getMatchResultsForMatchweek(11).first() }
        val canceledMatch = savedResults.first { it.fixtureId == 1101 }
        assertTrue(canceledMatch.isCanceled)
    }
}
