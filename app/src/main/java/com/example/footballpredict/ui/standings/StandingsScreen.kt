package com.example.footballpredict.ui.standings

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview as CameraPreview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.footballpredict.data.api.PremierLeagueApiRepository
import com.example.footballpredict.data.db.LeaderboardEntity
import com.example.footballpredict.data.scoring.ScoringCalculator
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import org.json.JSONArray
import java.util.concurrent.Executors

@Composable
fun TeamLogo(
    teamName: String,
    league: String = "Premier League",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val assetUrl = remember(teamName, league) {
        PremierLeagueApiRepository.getAssetLogoPath(context, teamName, league)
    }

    if (assetUrl != null) {
        AsyncImage(
            model = assetUrl,
            contentDescription = teamName,
            modifier = modifier
        )
    } else {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(6.dp),
            modifier = modifier.size(28.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Text(
                    text = teamName.take(2).uppercase(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StandingsScreen(
    viewModel: StandingsViewModel
) {
    val context = LocalContext.current
    val participantLeaderboard by viewModel.participantLeaderboard.collectAsState()
    val participantPredictions by viewModel.participantPredictions.collectAsState()
    val fixturesForStandings by viewModel.fixturesForStandings.collectAsState()
    val currentUsername by viewModel.currentUsername.collectAsState()
    val scanMessage by viewModel.scanMessage.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var expandedUserIndex by remember { mutableStateOf<Int?>(null) }
    var showScanDialog by remember { mutableStateOf(false) }
    var showScoresDialog by remember { mutableStateOf(false) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            viewModel.importStandingsAndResultsFromJson(context, it)
        }
    }

    val galleryQrLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { selectedUri ->
            try {
                val image = InputImage.fromFilePath(context, selectedUri)
                BarcodeScanning.getClient().process(image)
                    .addOnSuccessListener { barcodes ->
                        val raw = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
                        if (raw != null) {
                            viewModel.processScannedAdminResultsQr(raw)
                            showScanDialog = false
                        }
                    }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(scanMessage) {
        scanMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearScanMessage()
        }
    }

    val filteredLeaderboard = remember(participantLeaderboard, searchQuery) {
        participantLeaderboard.filter {
            it.username.contains(searchQuery, ignoreCase = true)
        }.sortedWith(
            compareByDescending<LeaderboardEntity> { it.points }
                .thenByDescending { it.exactScores }
                .thenByDescending { it.marginScores }
        )
    }

    val rankedLeaderboard = remember(filteredLeaderboard) {
        calculate1224Ranks(filteredLeaderboard)
    }

    val topLeader = rankedLeaderboard.firstOrNull()?.second
    val totalPredictors = participantLeaderboard.size
    val finishedMatchesCount = fixturesForStandings.count { it.isFinished }
    val totalMatchesCount = fixturesForStandings.size.coerceAtLeast(1)

    val userRankAndEntry = remember(rankedLeaderboard, currentUsername) {
        rankedLeaderboard.firstOrNull { it.second.username.equals(currentUsername, ignoreCase = true) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Official Leaderboard Card with 3 Action Buttons (SCAN QR, SCORES, EXPORT) & Unique Glow Styling
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = Color(0xFFFFC107),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Assessment, contentDescription = null, tint = Color.Black, modifier = Modifier.size(26.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Official Leaderboard", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
                            Text("Unbeaten Live Standings & Point Breakdowns", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // SCAN QR Button
                        Button(
                            onClick = { showScanDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White)
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("SCAN QR", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        // SCORES Button
                        Button(
                            onClick = { showScoresDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("SCORES", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        // EXPORT Button (Yellow/Gold)
                        Button(
                            onClick = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "Official Standings & Leaderboard Report\nTotal Predictors: $totalPredictors")
                                }
                                context.startActivity(Intent.createChooser(intent, "Export Standings PDF"))
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFC107), contentColor = Color.Black)
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("EXPORT", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    // 3 Summary Metric Cards
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Card 1: 1st Place Leader
                        Card(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("1ST PLACE", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFD700))
                                Text("LEADER", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFD700))
                                Text(
                                    text = topLeader?.let { "@${it.username}" } ?: "---",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${topLeader?.points ?: 0} PTS",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF00C853)
                                )
                            }
                        }

                        // Card 2: Matches Finished
                        Card(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("MATCHES", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text("FINISHED", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "$finishedMatchesCount / $totalMatchesCount",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = if (finishedMatchesCount == totalMatchesCount) "Completed" else "In Progress",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }

                        // Card 3: Total Predictors
                        Card(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("TOTAL", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                                Text("PREDICTORS", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                                Text(
                                    text = "$totalPredictors",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = "Avg: ${if (totalPredictors > 0) participantLeaderboard.sumOf { it.points } / totalPredictors else 0} pts",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Personal User Card
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                Surface(color = MaterialTheme.colorScheme.primary, shape = CircleShape, modifier = Modifier.size(32.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Assessment, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("@${currentUsername.ifEmpty { "striker494" }}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("Total Points: ${userRankAndEntry?.second?.points ?: 0} PTS", fontSize = 11.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                                }
                            }
                            Text(
                                text = userRankAndEntry?.let { "Position: #${it.first}" } ?: "Position: Unranked",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search predictor username...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                )
            )

            // Section Header: OFFICIAL LEADERBOARD (X ENTRIES)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "OFFICIAL LEADERBOARD",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "${rankedLeaderboard.size} ENTRIES",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.outline
                )
            }

            if (rankedLeaderboard.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (searchQuery.isNotBlank()) "No predictors found matching '@$searchQuery'." else "No leaderboard entries available.\nTap 'SCAN QR' above to import live results from Admin!",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rankedLeaderboard.forEachIndexed { index, (rank, item) ->
                        val isYou = item.username.equals(currentUsername, ignoreCase = true)
                        val isExpanded = expandedUserIndex == index

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expandedUserIndex = if (isExpanded) null else index },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isYou) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            color = if (rank == 1) Color(0xFFFFD700) else MaterialTheme.colorScheme.surfaceVariant,
                                            shape = CircleShape,
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "$rank",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp,
                                                    color = if (rank == 1) Color.Black else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "@${item.username}" + if (isYou) " (You)" else "",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = if (isYou) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.padding(top = 2.dp)
                                            ) {
                                                Surface(color = Color(0xFF00C853), shape = RoundedCornerShape(4.dp)) {
                                                    Text("${item.exactScores} exact", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                                                }
                                                Surface(color = Color(0xFF38BDF8), shape = RoundedCornerShape(4.dp)) {
                                                    Text("${item.marginScores} margin", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                                                }
                                                Surface(color = Color(0xFFF43F5E), shape = RoundedCornerShape(4.dp)) {
                                                    Text("${item.outcomeScores} out", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                                                }
                                            }
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "${item.points}",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 18.sp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "PTS",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.outline
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                AnimatedVisibility(visible = isExpanded) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text("Match Prediction Breakdown:", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        val userPredEntity = participantPredictions.firstOrNull { it.username.equals(item.username, ignoreCase = true) }
                                        if (userPredEntity != null) {
                                            val arr = JSONArray(userPredEntity.predictionsJson)
                                            for (i in 0 until arr.length()) {
                                                val obj = arr.getJSONObject(i)
                                                val fixtureId = obj.optInt("fixtureId", obj.optInt("id"))
                                                val home = obj.optString("home", "Home")
                                                val away = obj.optString("away", "Away")
                                                val hScore = obj.optInt("homeScore", obj.optInt("hs", 0))
                                                val aScore = obj.optInt("awayScore", obj.optInt("as", 0))

                                                val fixture = fixturesForStandings.firstOrNull { it.fixtureId == fixtureId }
                                                val actualH = fixture?.homeScore
                                                val actualA = fixture?.awayScore

                                                val accuracyType = if (actualH != null && actualA != null) {
                                                    com.example.footballpredict.data.scoring.ScoringCalculator.getAccuracyType(hScore, aScore, actualH, actualA)
                                                } else {
                                                    null
                                                }

                                                val badgeColor = when (accuracyType) {
                                                    com.example.footballpredict.data.scoring.ScoringCalculator.AccuracyType.EXACT -> Color(0xFF00C853) // Green
                                                    com.example.footballpredict.data.scoring.ScoringCalculator.AccuracyType.MARGIN -> Color(0xFFA855F7) // Purple
                                                    com.example.footballpredict.data.scoring.ScoringCalculator.AccuracyType.OUTCOME -> Color(0xFF38BDF8) // Sky Blue
                                                    com.example.footballpredict.data.scoring.ScoringCalculator.AccuracyType.MISS -> Color(0xFFF43F5E) // Red
                                                    null -> MaterialTheme.colorScheme.surface
                                                }

                                                val textColor = when (accuracyType) {
                                                    com.example.footballpredict.data.scoring.ScoringCalculator.AccuracyType.OUTCOME -> Color.Black
                                                    null -> MaterialTheme.colorScheme.onSurface
                                                    else -> Color.White
                                                }

                                                val label = when (accuracyType) {
                                                    com.example.footballpredict.data.scoring.ScoringCalculator.AccuracyType.EXACT -> "Exact (3 Pts)"
                                                    com.example.footballpredict.data.scoring.ScoringCalculator.AccuracyType.MARGIN -> "Margin (2 Pts)"
                                                    com.example.footballpredict.data.scoring.ScoringCalculator.AccuracyType.OUTCOME -> "Outcome (1 Pt)"
                                                    com.example.footballpredict.data.scoring.ScoringCalculator.AccuracyType.MISS -> "Miss (0 Pts)"
                                                    null -> "Pending"
                                                }

                                                Surface(
                                                    color = badgeColor,
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text("$home $hScore - $aScore $away", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = textColor)
                                                        Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = textColor)
                                                    }
                                                }
                                            }
                                        } else {
                                            Text("No breakdown available.", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 1. Scan QR Dialog (4th Attached Picture)
    if (showScanDialog) {
        AlertDialog(
            onDismissRequest = { showScanDialog = false },
            modifier = Modifier.fillMaxWidth(0.95f),
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Scan Live Results", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Point camera at Admin's Results & Leaderboard QR", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                    }
                    TextButton(onClick = { showScanDialog = false }) { Text("✕") }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .background(Color.Black, shape = RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        StandingsQrScanner(
                            onQrScanned = { raw ->
                                viewModel.processScannedAdminResultsQr(raw)
                                showScanDialog = false
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                galleryQrLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Gallery", fontSize = 11.sp)
                        }
                        Button(
                            onClick = {
                                showScanDialog = false
                                filePickerLauncher.launch(arrayOf("application/json", "*/*"))
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFC107), contentColor = Color.Black)
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Open File", fontSize = 11.sp)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clipText = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                            if (!clipText.isNullOrBlank()) {
                                viewModel.processScannedAdminResultsQr(clipText)
                                showScanDialog = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Paste Sync Payload", fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showScanDialog = false }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // 2. Match Scores Dialog (3rd Attached Picture - SCORES button)
    if (showScoresDialog) {
        val fixturesList = fixturesForStandings
        val resultMap = remember(fixturesList) {
            mutableStateOf(
                fixturesList.associate { it.fixtureId to ((it.homeScore ?: 0) to (it.awayScore ?: 0)) }.toMutableMap()
            )
        }
        val statusMap = remember(fixturesList) {
            mutableStateOf(
                fixturesList.associate { it.fixtureId to (it.homeScore != null) }.toMutableMap()
            )
        }

        AlertDialog(
            onDismissRequest = { showScoresDialog = false },
            modifier = Modifier.fillMaxWidth(0.95f),
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Enter Match Scores", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Enter match scores (${statusMap.value.values.count { it }}/${fixturesList.size} Full-Time)", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                    }
                    TextButton(onClick = { showScoresDialog = false }) { Text("✕") }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(440.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val newStatus = statusMap.value.toMutableMap()
                                fixturesList.forEach { newStatus[it.fixtureId] = true }
                                statusMap.value = newStatus
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(4.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Mark All Full-Time", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                val newStatus = statusMap.value.toMutableMap()
                                fixturesList.forEach { newStatus[it.fixtureId] = false }
                                statusMap.value = newStatus
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(4.dp)
                        ) {
                            Text("Reset All to Pending", fontSize = 11.sp)
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "Standings calculate only for finished (Full-Time) matches. Pending fixtures are not scored as 0-0.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    fixturesList.forEach { fixture ->
                        val fId = fixture.fixtureId
                        val isFullTime = statusMap.value[fId] == true
                        val (hS, aS) = resultMap.value[fId] ?: (0 to 0)
                        var hScore by remember(hS) { mutableStateOf(hS) }
                        var aScore by remember(aS) { mutableStateOf(aS) }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("SAT 5:00 PM", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.outline)
                                    Surface(
                                        color = if (isFullTime) Color(0xFF00C853) else MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.clickable {
                                            statusMap.value = statusMap.value.toMutableMap().apply { put(fId, !isFullTime) }
                                        }
                                    ) {
                                        Text(
                                            text = if (isFullTime) "FULL-TIME" else "PENDING",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isFullTime) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                        TeamLogo(teamName = fixture.homeTeamName, modifier = Modifier.size(24.dp))
                                        Text(fixture.homeTeamName, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text("VS", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(horizontal = 4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                        Text(fixture.awayTeamName, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
                                        TeamLogo(teamName = fixture.awayTeamName, modifier = Modifier.size(24.dp))
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ScoreStepperSmall(value = hScore, onValueChange = {
                                        hScore = it
                                        resultMap.value = resultMap.value.toMutableMap().apply { put(fId, hScore to aScore) }
                                    })
                                    Text(" : ", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    ScoreStepperSmall(value = aScore, onValueChange = {
                                        aScore = it
                                        resultMap.value = resultMap.value.toMutableMap().apply { put(fId, hScore to aScore) }
                                    })
                                }

                                // Quick preset pills
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    listOf("1 - 0", "2 - 0", "2 - 1", "3 - 1", "3 - 0", "1 - 1").forEach { preset ->
                                        OutlinedButton(
                                            onClick = {
                                                val parts = preset.split("-")
                                                hScore = parts[0].trim().toInt()
                                                aScore = parts[1].trim().toInt()
                                                resultMap.value = resultMap.value.toMutableMap().apply { put(fId, hScore to aScore) }
                                                statusMap.value = statusMap.value.toMutableMap().apply { put(fId, true) }
                                            },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(preset, fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showScoresDialog = false
                        viewModel.saveMatchScoresAndCalculateStandingsLocally(resultMap.value, statusMap.value)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Calculate Standings", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
fun ScoreStepperSmall(
    value: Int,
    onValueChange: (Int) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        IconButton(onClick = { if (value > 0) onValueChange(value - 1) }, modifier = Modifier.size(28.dp)) {
            Text("-", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        Text(text = value.toString(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        IconButton(onClick = { onValueChange(value + 1) }, modifier = Modifier.size(28.dp)) {
            Text("+", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

@Composable
fun StandingsQrScanner(
    onQrScanned: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> hasCameraPermission = granted }
    )

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            launcher.launch(Manifest.permission.CAMERA)
        }
    }

    if (hasCameraPermission) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = CameraPreview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }

                    val barcodeScanner = BarcodeScanning.getClient()
                    val executor = Executors.newSingleThreadExecutor()

                    @SuppressLint("UnsafeOptInUsageError")
                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build().also { analysis ->
                            analysis.setAnalyzer(executor) { imageProxy ->
                                val mediaImage = imageProxy.image
                                val rotation = imageProxy.imageInfo.rotationDegrees
                                if (mediaImage != null) {
                                    val image = InputImage.fromMediaImage(mediaImage, rotation)
                                    barcodeScanner.process(image)
                                        .addOnSuccessListener { barcodes ->
                                            for (barcode in barcodes) {
                                                barcode.rawValue?.let { raw ->
                                                    onQrScanned(raw)
                                                }
                                            }
                                        }
                                        .addOnCompleteListener {
                                            imageProxy.close()
                                        }
                                } else {
                                    imageProxy.close()
                                }
                            }
                        }

                    try {
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageAnalysis
                        )
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }, ContextCompat.getMainExecutor(ctx))

                previewView
            },
            modifier = Modifier.fillMaxSize()
        )
    } else {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("Camera Permission Required", color = Color.White)
        }
    }
}

fun calculate1224Ranks(list: List<LeaderboardEntity>): List<Pair<Int, LeaderboardEntity>> {
    val result = mutableListOf<Pair<Int, LeaderboardEntity>>()
    var currentRank = 1
    list.forEachIndexed { index, item ->
        if (index > 0) {
            val prev = list[index - 1]
            if (item.points == prev.points && item.exactScores == prev.exactScores && item.marginScores == prev.marginScores && item.outcomeScores == prev.outcomeScores) {
                result.add(result.last().first to item)
            } else {
                currentRank = index + 1
                result.add(currentRank to item)
            }
        } else {
            result.add(1 to item)
        }
    }
    return result
}
