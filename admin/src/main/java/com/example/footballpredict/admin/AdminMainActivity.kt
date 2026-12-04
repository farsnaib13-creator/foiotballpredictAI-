package com.example.footballpredict.admin

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview as CameraPreview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.footballpredict.admin.api.ApiMatch
import com.example.footballpredict.admin.api.PremierLeagueApiRepository
import com.example.footballpredict.admin.db.AdminMatchResultEntity
import com.example.footballpredict.admin.db.AdminPredictionEntity
import com.example.footballpredict.admin.db.AdminUserEntity
import com.example.footballpredict.admin.scoring.ScoringCalculator
import com.example.footballpredict.admin.util.PdfGenerator
import com.example.footballpredict.admin.util.WifiDirectTransferHelper
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

val AdminLightColorScheme = lightColorScheme(
    primary = Color(0xFF0284C7),
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0369A1),
    secondary = Color(0xFFE11D48),
    secondaryContainer = Color(0xFFFFE4E6),
    onSecondaryContainer = Color(0xFF9F1239),
    background = Color(0xFFF8FAFC),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurface = Color(0xFF0F172A),
    onSurfaceVariant = Color(0xFF334155),
    outline = Color(0xFF64748B)
)

val AdminDarkColorScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    primaryContainer = Color(0xFF0369A1),
    onPrimaryContainer = Color(0xFFF0F9FF),
    secondary = Color(0xFFF43F5E),
    secondaryContainer = Color(0xFF881337),
    onSecondaryContainer = Color(0xFFFFE4E6),
    background = Color(0xFF0F172A),
    surface = Color(0xFF1E293B),
    surfaceVariant = Color(0xFF334155),
    onSurface = Color(0xFFF8FAFC),
    onSurfaceVariant = Color(0xFFCBD5E1),
    outline = Color(0xFF94A3B8)
)

class AdminMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var isDarkTheme by remember { mutableStateOf(true) }

            MaterialTheme(
                colorScheme = if (isDarkTheme) AdminDarkColorScheme else AdminLightColorScheme
            ) {
                AdminAppContent(
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = { isDarkTheme = !isDarkTheme }
                )
            }
        }
    }
}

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
fun AdminAppContent(
    viewModel: AdminViewModel = viewModel(),
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val context = LocalContext.current
    val selectedMatchweek by viewModel.selectedMatchweek.collectAsState()
    val allPredictions by viewModel.allPredictions.collectAsState()
    val currentMatchResults by viewModel.currentMatchResults.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val resultsQrBitmap by viewModel.resultsQrBitmap.collectAsState()

    var selectedTab by remember { mutableStateOf(0) } // 0: Fixtures, 1: Results, 2: Standings, 3: Preds
    var isReceivingLocked by remember { mutableStateOf(false) }
    var showAdminScanner by remember { mutableStateOf(false) }
    val localIp = remember { WifiDirectTransferHelper.getLocalIpAddress() }

    val adminFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            viewModel.importPredictionsFromJsonUri(context, it)
        }
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            val result = snackbarHostState.showSnackbar(
                message = msg,
                actionLabel = if (msg.contains("predictions", ignoreCase = true) || msg.contains("saved", ignoreCase = true)) "View" else null
            )
            if (result == SnackbarResult.ActionPerformed) {
                selectedTab = 3 // Jump to Preds tab
            }
            viewModel.clearStatusMessage()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(300.dp)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Unbeaten Admin", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.primary)
                    HorizontalDivider()

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.SportsSoccer, contentDescription = null) },
                        label = { Text("Fixtures Publisher") },
                        selected = selectedTab == 0,
                        onClick = {
                            selectedTab = 0
                            coroutineScope.launch { drawerState.close() }
                        }
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.EmojiEvents, contentDescription = null) },
                        label = { Text("Results & Points") },
                        selected = selectedTab == 1,
                        onClick = {
                            selectedTab = 1
                            coroutineScope.launch { drawerState.close() }
                        }
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                        label = { Text("Standings") },
                        selected = selectedTab == 2,
                        onClick = {
                            selectedTab = 2
                            coroutineScope.launch { drawerState.close() }
                        }
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Star, contentDescription = null) },
                        label = { Text("Received Predictions (${allPredictions.size})") },
                        selected = selectedTab == 3,
                        onClick = {
                            selectedTab = 3
                            coroutineScope.launch { drawerState.close() }
                        }
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    HorizontalDivider()

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.fn_dev_logo),
                            contentDescription = "FN_coding Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                        )
                        Text(
                            text = "FN_coding",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                    tonalElevation = 4.dp,
                    shadowElevation = 4.dp
                ) {
                    TopAppBar(
                        title = { Text("Unbeaten Admin Console", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer) },
                        navigationIcon = {
                            IconButton(onClick = { coroutineScope.launch { drawerState.open() } }) {
                                Icon(Icons.Default.Menu, contentDescription = "Menu Drawer", tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        },
                        actions = {
                            IconButton(onClick = onToggleTheme) {
                                Icon(
                                    imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = "Toggle Theme",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent
                        )
                    )
                }
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp
                ) {
                    val navColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                    )

                    NavigationBarItem(
                        icon = { Icon(Icons.Default.SportsSoccer, contentDescription = null) },
                        label = { Text("Fixtures") },
                        selected = selectedTab == 0,
                        colors = navColors,
                        onClick = { selectedTab = 0 }
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.EmojiEvents, contentDescription = null) },
                        label = { Text("Results") },
                        selected = selectedTab == 1,
                        colors = navColors,
                        onClick = { selectedTab = 1 }
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                        label = { Text("Standings") },
                        selected = selectedTab == 2,
                        colors = navColors,
                        onClick = { selectedTab = 2 }
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.Star, contentDescription = null) },
                        label = { Text("Preds (${allPredictions.size})") },
                        selected = selectedTab == 3,
                        colors = navColors,
                        onClick = { selectedTab = 3 }
                    )
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    0 -> {
                        AdminFixturePublisherTab(
                            viewModel = viewModel,
                            selectedMatchweek = selectedMatchweek,
                            allPredictions = allPredictions,
                            matchResults = currentMatchResults
                        )
                    }
                    1 -> {
                        AdminMatchResultsTab(
                            viewModel = viewModel,
                            selectedMatchweek = selectedMatchweek,
                            currentMatchResults = currentMatchResults,
                            onDoneCalculated = { selectedTab = 2 }
                        )
                    }
                    2 -> {
                        AdminStandingsTab(
                            viewModel = viewModel,
                            selectedMatchweek = selectedMatchweek,
                            allPredictions = allPredictions,
                            currentMatchResults = currentMatchResults
                        )
                    }
                    3 -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = if (isReceivingLocked) "🔒 Receiving Predictions Locked" else "🔓 Receiving Predictions Open",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = if (isReceivingLocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = if (isReceivingLocked) "New incoming participant picks are blocked." else "Ready to receive participant picks via QR or Wi-Fi.",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = isReceivingLocked,
                                            onCheckedChange = { isReceivingLocked = it }
                                        )
                                    }

                                    if (isReceivingLocked) {
                                        Button(
                                            onClick = {
                                                coroutineScope.launch {
                                                    val uri = viewModel.generateMasterAccessReportFile(context)
                                                    uri?.let {
                                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                                            type = "application/json"
                                                            putExtra(Intent.EXTRA_STREAM, it)
                                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        }
                                                        context.startActivity(Intent.createChooser(intent, "Share Predictions Summary"))
                                                    }
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853))
                                        ) {
                                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Share Predictions Summary", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { if (!isReceivingLocked) showAdminScanner = true },
                                            enabled = !isReceivingLocked,
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Scan QR", fontSize = 11.sp)
                                        }

                                        Button(
                                            onClick = { if (!isReceivingLocked) adminFilePicker.launch(arrayOf("application/json", "*/*")) },
                                            enabled = !isReceivingLocked,
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                                        ) {
                                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Import File", fontSize = 11.sp)
                                        }
                                    }

                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                            Text("Wi-Fi Receiver IP: $localIp:8888", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Received Participant Predictions (${allPredictions.size})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                            }

                            if (allPredictions.isEmpty()) {
                                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text("No predictions received yet.\nUse Scan QR or Import File above to receive participant picks!", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(allPredictions) { pred ->
                                        AdminPredictionCard(pred = pred)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdminScanner) {
        AlertDialog(
            onDismissRequest = { showAdminScanner = false },
            title = { Text("Scan Participant Prediction QR", fontWeight = FontWeight.Bold) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .background(Color.Black, shape = RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    AdminQrScanner(
                        onQrCodeScanned = { raw ->
                            if (!isReceivingLocked) {
                                viewModel.processScannedQrCode(raw)
                                showAdminScanner = false
                            }
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAdminScanner = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    resultsQrBitmap?.let { bmp ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissResultsDialog() },
            title = { Text("MW $selectedMatchweek Sync & Standings QR", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Scan this QR code in the User App to sync published fixtures, match scores, and leaderboard updates!",
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Gameweek Sync QR Code",
                        modifier = Modifier
                            .size(240.dp)
                            .background(Color.White)
                            .padding(8.dp)
                    )
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.dismissResultsDialog() }) {
                    Text("Done")
                }
            }
        )
    }
}

data class LeaderboardRow(
    val username: String,
    val deviceId: String,
    val points: Int,
    val exact: Int,
    val margin: Int,
    val outcome: Int,
    val predictionRows: List<Triple<String, String, ScoringCalculator.AccuracyType?>>
)

@Composable
fun AdminStandingsTab(
    viewModel: AdminViewModel,
    selectedMatchweek: Int,
    allPredictions: List<AdminPredictionEntity>,
    currentMatchResults: List<AdminMatchResultEntity>
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val matchResultsMap = remember(currentMatchResults) { currentMatchResults.associateBy { it.fixtureId } }
    var expandedUserIndex by remember { mutableStateOf<Int?>(null) }

    val firstPrize by viewModel.firstPrize.collectAsState()
    val secondPrize by viewModel.secondPrize.collectAsState()
    val thirdPrize by viewModel.thirdPrize.collectAsState()

    var tempFirst by remember(firstPrize) { mutableStateOf(firstPrize) }
    var tempSecond by remember(secondPrize) { mutableStateOf(secondPrize) }
    var tempThird by remember(thirdPrize) { mutableStateOf(thirdPrize) }
    var showConfirmDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    val calculatedLeaderboard = remember(allPredictions, currentMatchResults) {
        val list = mutableListOf<LeaderboardRow>()
        allPredictions.forEach { pred ->
            try {
                val pArray = JSONArray(pred.predictionsJson)
                var userPoints = 0
                var exacts = 0
                var margins = 0
                var outcomes = 0
                val predRows = mutableListOf<Triple<String, String, ScoringCalculator.AccuracyType?>>()

                for (i in 0 until pArray.length()) {
                    val pObj = pArray.getJSONObject(i)
                    val fixtureId = pObj.optInt("fixtureId", pObj.optInt("id"))
                    val home = pObj.optString("home", "Home")
                    val away = pObj.optString("away", "Away")
                    val pHome = pObj.optInt("homeScore", pObj.optInt("hs"))
                    val pAway = pObj.optInt("awayScore", pObj.optInt("as"))

                    val actual = matchResultsMap[fixtureId]
                    val accuracyType = if (actual != null) {
                        ScoringCalculator.getAccuracyType(pHome, pAway, actual.homeScore, actual.awayScore)
                    } else {
                        null
                    }

                    val pts = if (actual != null) ScoringCalculator.calculatePoints(pHome, pAway, actual.homeScore, actual.awayScore) else 0
                    userPoints += pts
                    when (pts) {
                        3 -> exacts++
                        2 -> margins++
                        1 -> outcomes++
                    }

                    val label = when (accuracyType) {
                        ScoringCalculator.AccuracyType.EXACT -> "Exact (3 Pts)"
                        ScoringCalculator.AccuracyType.MARGIN -> "Margin (2 Pts)"
                        ScoringCalculator.AccuracyType.OUTCOME -> "Outcome (1 Pt)"
                        ScoringCalculator.AccuracyType.MISS -> "Miss (0 Pts)"
                        null -> "Pending"
                    }
                    predRows.add(Triple("$home  $pHome - $pAway  $away", label, accuracyType))
                }

                list.add(
                    LeaderboardRow(
                        username = pred.username,
                        deviceId = pred.deviceId,
                        points = userPoints,
                        exact = exacts,
                        margin = margins,
                        outcome = outcomes,
                        predictionRows = predRows
                    )
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        list.sortedWith(
            compareByDescending<LeaderboardRow> { it.points }
                .thenByDescending { it.exact }
                .thenByDescending { it.margin }
        )
    }

    val rankedLeaderboard = remember(calculatedLeaderboard) {
        calculate1224RanksForRows(calculatedLeaderboard)
    }

    val topThree = remember(rankedLeaderboard) {
        rankedLeaderboard.filter { entry -> entry.first <= 3 }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color.Transparent
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Prize Input Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("🏆 Enter Top Three Prizes (Nakfa / Nfk)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = tempFirst,
                            onValueChange = { tempFirst = it.filter { c -> c.isDigit() } },
                            label = { Text("1st Place Nfk") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 12.sp)
                        )
                        OutlinedTextField(
                            value = tempSecond,
                            onValueChange = { tempSecond = it.filter { c -> c.isDigit() } },
                            label = { Text("2nd Place Nfk") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 12.sp)
                        )
                        OutlinedTextField(
                            value = tempThird,
                            onValueChange = { tempThird = it.filter { c -> c.isDigit() } },
                            label = { Text("3rd Place Nfk") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 12.sp)
                        )
                    }
                    Button(
                        onClick = {
                            showConfirmDialog = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Save / Update Prizes", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Matchweek $selectedMatchweek Calculated Standings",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            coroutineScope.launch {
                                val uri = viewModel.generateGameweekSyncJsonFile(context)
                                if (uri != null) {
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/json"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share Standings & Results FNC File via Quick Share"))
                                } else {
                                    snackbarHostState.showSnackbar("Please enter the prize amounts for the top three contestants before sharing the standings!")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share Standings FNC", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, color = Color.White)
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            coroutineScope.launch {
                                val uri = PdfGenerator.generateStandingsPdf(context, selectedMatchweek, rankedLeaderboard, firstPrize, secondPrize, thirdPrize)
                                uri?.let {
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/pdf"
                                        putExtra(Intent.EXTRA_STREAM, it)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share Standings PDF"))
                                } ?: snackbarHostState.showSnackbar("Please enter the prize amounts for the top three contestants before exporting PDF!")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export Standings PDF", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, color = Color.White)
                    }
                }
            }

            if (calculatedLeaderboard.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No participant predictions received yet.\nPublish fixtures and receive predictions to calculate standings!",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (topThree.isNotEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("Matchday Podium", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    androidx.compose.foundation.lazy.LazyRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp)
                                    ) {
                                        items(topThree) { pair ->
                                            val rank = pair.first
                                            val row = pair.second
                                            val pool = when (rank) {
                                                1 -> firstPrize.toIntOrNull() ?: 0
                                                2 -> secondPrize.toIntOrNull() ?: 0
                                                3 -> thirdPrize.toIntOrNull() ?: 0
                                                else -> 0
                                            }
                                            val count = topThree.count { it.first == rank }
                                            val share = if (count > 0) pool / count else 0
                                            val badgeColor = when (rank) {
                                                1 -> Color(0xFFFFD700)
                                                2 -> Color(0xFFC0D0D0)
                                                3 -> Color(0xFFCD7F32)
                                                else -> Color.Gray
                                            }
                                            AdminPodiumItem(rank = rank, row = row, prize = "$share Nfk", badgeColor = badgeColor)
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }

                    itemsIndexed(rankedLeaderboard) { index, pair ->
                        val rank = pair.first
                        val item = pair.second
                        val isExpanded = expandedUserIndex == index

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    expandedUserIndex = if (isExpanded) null else index
                                },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (rank == 1) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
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
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "#$rank",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.width(36.dp)
                                        )
                                        Column {
                                            Text(
                                                text = item.username,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            val pool = when (rank) {
                                                1 -> firstPrize.toIntOrNull() ?: 0
                                                2 -> secondPrize.toIntOrNull() ?: 0
                                                3 -> thirdPrize.toIntOrNull() ?: 0
                                                else -> 0
                                            }
                                            val count = rankedLeaderboard.count { it.first == rank }
                                            val share = if (count > 0) pool / count else 0
                                            Text(
                                                text = if (share > 0) "EX: ${item.exact} • MG: ${item.margin} • Prize: $share Nfk" else "EX: ${item.exact} • MG: ${item.margin} • OT: ${item.outcome}",
                                                fontSize = 10.sp,
                                                color = if (share > 0) Color(0xFF00C853) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = if (share > 0) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primary,
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = "${item.points} Pts",
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = Color.White
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(4.dp))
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
                                        Text("Match Predictions & Color-Coded Accuracy:", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(modifier = Modifier.height(2.dp))

                                        item.predictionRows.forEach { triple ->
                                            val predText = triple.first
                                            val label = triple.second
                                            val accuracyType = triple.third
                                            val badgeColor = when (accuracyType) {
                                                ScoringCalculator.AccuracyType.EXACT -> Color(0xFF00C853) // Green
                                                ScoringCalculator.AccuracyType.MARGIN -> Color(0xFFA855F7) // Purple
                                                ScoringCalculator.AccuracyType.OUTCOME -> Color(0xFF38BDF8) // Sky Blue
                                                ScoringCalculator.AccuracyType.MISS -> Color(0xFFF43F5E) // Red
                                                null -> MaterialTheme.colorScheme.surfaceVariant
                                            }

                                            val textColor = when (accuracyType) {
                                                ScoringCalculator.AccuracyType.OUTCOME -> Color.Black
                                                null -> MaterialTheme.colorScheme.onSurfaceVariant
                                                else -> Color.White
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
                                                    Text(
                                                        text = predText,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        color = textColor
                                                    )
                                                    Text(
                                                        text = label,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = textColor
                                                    )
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
        }
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text("Confirm Prize Amounts", fontWeight = FontWeight.Bold) },
            text = {
                Text("Are you sure you want to enter the prizes for the top three contestants accordingly?\n\n🥇 1st Place: $tempFirst Nfk\n🥈 2nd Place: $tempSecond Nfk\n🥉 3rd Place: $tempThird Nfk", fontSize = 13.sp)
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setPrizes(tempFirst, tempSecond, tempThird)
                        showConfirmDialog = false
                    }
                ) {
                    Text("Yes, Save Prizes", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

fun calculate1224RanksForRows(list: List<LeaderboardRow>): List<Pair<Int, LeaderboardRow>> {
    val result = mutableListOf<Pair<Int, LeaderboardRow>>()
    var currentRank = 1
    list.forEachIndexed { index, item ->
        if (index > 0) {
            val prev = list[index - 1]
            if (item.points == prev.points && item.exact == prev.exact && item.margin == prev.margin && item.outcome == prev.outcome) {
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

@Composable
fun AdminPodiumItem(rank: Int, row: LeaderboardRow, prize: String, badgeColor: Color) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(95.dp)
    ) {
        Surface(
            color = badgeColor,
            shape = RoundedCornerShape(50),
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("#$rank", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.Black)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = row.username,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${row.points} Pts",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(
                text = prize,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminFixturePublisherTab(
    viewModel: AdminViewModel,
    selectedMatchweek: Int,
    allPredictions: List<AdminPredictionEntity>,
    matchResults: List<AdminMatchResultEntity>
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var fixturesList by remember { mutableStateOf<List<MutableMap<String, Any>>>(emptyList()) }
    var showAddDialog by remember { mutableStateOf(false) }
    var animatedFixturesBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }

    LaunchedEffect(fixturesList) {
        viewModel.updatePublishedFixtures(fixturesList)
    }

    val hasPredictions = remember(allPredictions, selectedMatchweek) {
        allPredictions.any { it.matchweek == selectedMatchweek }
    }
    val hasResults = remember(matchResults, selectedMatchweek) {
        matchResults.isNotEmpty()
    }
    val isFixturesLocked = hasPredictions && !hasResults

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color.Transparent
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isFixturesLocked) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Text(
                            text = "🔒 Fixtures Locked: Participant predictions have already been received for Matchweek $selectedMatchweek. Modifications are locked until results & standings are calculated.",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "GW $selectedMatchweek Fixtures",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "(${fixturesList.size} Matches)",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = {
                        if (isFixturesLocked) {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Cannot modify fixtures: Participant predictions have already been received for this Matchweek!")
                            }
                        } else {
                            showAddDialog = true
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Match", fontSize = 12.sp, maxLines = 1)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (fixturesList.isEmpty()) {
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.SportsSoccer, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No Matches Added Yet",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tap 'Add Match' above or import a match file to begin publishing fixtures for Matchweek $selectedMatchweek.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(fixturesList) { index, fixture ->
                        var homeName by remember(fixture["homeTeamName"]) { mutableStateOf(fixture["homeTeamName"].toString()) }
                        var awayName by remember(fixture["awayTeamName"]) { mutableStateOf(fixture["awayTeamName"].toString()) }
                        var matchTime by remember { mutableStateOf("${fixture["date"]} • ${fixture["time"]}") }
                        val itemLeague = (fixture["league"] as? String) ?: "Premier League"

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            color = if (isFixturesLocked) MaterialTheme.colorScheme.errorContainer else Color(0xFF00C853),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = if (isFixturesLocked) "LOCKED" else "OPEN",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isFixturesLocked) MaterialTheme.colorScheme.onErrorContainer else Color.White,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }

                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = itemLeague.uppercase(),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = matchTime,
                                        onValueChange = {
                                            if (!isFixturesLocked) {
                                                matchTime = it
                                                fixture["date"] = it.split("•").getOrNull(0)?.trim() ?: "27 Nov 2026"
                                                fixture["time"] = it.split("•").getOrNull(1)?.trim() ?: "15:00"
                                            }
                                        },
                                        enabled = !isFixturesLocked,
                                        modifier = Modifier.width(160.dp),
                                        singleLine = true,
                                        textStyle = TextStyle(fontSize = 11.sp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        TeamLogo(teamName = homeName, league = itemLeague, modifier = Modifier.size(38.dp))
                                        Spacer(modifier = Modifier.height(4.dp))
                                        TeamDropdownSelector(
                                            label = "Home",
                                            selectedTeam = homeName,
                                            selectedLeague = itemLeague,
                                            onTeamSelected = { team, _ ->
                                                if (!isFixturesLocked) {
                                                    homeName = team
                                                    fixture["homeTeamName"] = team
                                                    fixture["homeTeamShort"] = team.take(3).uppercase()
                                                }
                                            },
                                            onCustomTeamEntered = { team ->
                                                if (!isFixturesLocked) {
                                                    homeName = team
                                                    fixture["homeTeamName"] = team
                                                    fixture["homeTeamShort"] = team.take(3).uppercase()
                                                }
                                            }
                                        )
                                    }

                                    Text("VS", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))

                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        TeamLogo(teamName = awayName, league = itemLeague, modifier = Modifier.size(38.dp))
                                        Spacer(modifier = Modifier.height(4.dp))
                                        TeamDropdownSelector(
                                            label = "Away",
                                            selectedTeam = awayName,
                                            selectedLeague = itemLeague,
                                            onTeamSelected = { team, _ ->
                                                if (!isFixturesLocked) {
                                                    awayName = team
                                                    fixture["awayTeamName"] = team
                                                    fixture["awayTeamShort"] = team.take(3).uppercase()
                                                }
                                            },
                                            onCustomTeamEntered = { team ->
                                                if (!isFixturesLocked) {
                                                    awayName = team
                                                    fixture["awayTeamName"] = team
                                                    fixture["awayTeamShort"] = team.take(3).uppercase()
                                                }
                                            }
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            if (isFixturesLocked) {
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar("Cannot modify fixtures: Participant predictions have already been received for this Matchweek!")
                                                }
                                            } else {
                                                fixturesList = fixturesList.filterIndexed { i, _ -> i != index }
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = if (isFixturesLocked) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = {
                        val uri = viewModel.generateGameweekFixturesJsonFile(context, fixturesList)
                        uri?.let {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_STREAM, it)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share Matches FNC File via Quick Share"))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Share Matches FNC File", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                }

                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        animatedFixturesBitmaps = viewModel.generateGameweekFixturesAnimatedQrBitmaps(fixturesList)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                ) {
                    Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Generate Matches QR Code", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                }
            }
        }
    }

    if (animatedFixturesBitmaps.isNotEmpty()) {
        var currentFrameIndex by remember { mutableStateOf(0) }
        var isPlaying by remember { mutableStateOf(true) }

        LaunchedEffect(isPlaying, animatedFixturesBitmaps) {
            if (isPlaying && animatedFixturesBitmaps.size > 1) {
                while (true) {
                    delay(1200L)
                    currentFrameIndex = (currentFrameIndex + 1) % animatedFixturesBitmaps.size
                }
            }
        }

        AlertDialog(
            onDismissRequest = { animatedFixturesBitmaps = emptyList() },
            title = { Text("Gameweek $selectedMatchweek Fixtures Animated QR", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Scan these animated frames in the User App to load match fixtures!", fontSize = 11.sp, textAlign = TextAlign.Center)
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.size(240.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(8.dp)) {
                            Image(
                                bitmap = animatedFixturesBitmaps[currentFrameIndex % animatedFixturesBitmaps.size].asImageBitmap(),
                                contentDescription = "Fixtures QR Frame",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Text("Frame ${(currentFrameIndex % animatedFixturesBitmaps.size) + 1} of ${animatedFixturesBitmaps.size}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            },
            confirmButton = {
                Button(onClick = { animatedFixturesBitmaps = emptyList() }) {
                    Text("Done")
                }
            }
        )
    }

    if (showAddDialog) {
        var newLeague by remember { mutableStateOf("Premier League") }
        var leagueExpanded by remember { mutableStateOf(false) }
        val leagueOptions = listOf("Premier League", "Champions League", "UEFA Nations League", "La Liga", "Ligue 1", "Bundesliga", "Other")

        var newHome by remember { mutableStateOf("Arsenal") }
        var newAway by remember { mutableStateOf("Chelsea") }
        var newDate by remember { mutableStateOf("21 Nov 2026 • 15:00") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add New Match", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExposedDropdownMenuBox(
                        expanded = leagueExpanded,
                        onExpandedChange = { leagueExpanded = !leagueExpanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = newLeague,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Match Type / League") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = leagueExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true),
                            shape = RoundedCornerShape(12.dp)
                        )
                        ExposedDropdownMenu(
                            expanded = leagueExpanded,
                            onDismissRequest = { leagueExpanded = false }
                        ) {
                            leagueOptions.forEach { league ->
                                DropdownMenuItem(
                                    text = { Text(league, fontWeight = FontWeight.Bold) },
                                    onClick = {
                                        newLeague = league
                                        leagueExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    TeamDropdownSelector(
                        label = "Home Team",
                        selectedTeam = newHome,
                        selectedLeague = newLeague,
                        onTeamSelected = { t, _ -> newHome = t },
                        onCustomTeamEntered = { newHome = it }
                    )
                    TeamDropdownSelector(
                        label = "Away Team",
                        selectedTeam = newAway,
                        selectedLeague = newLeague,
                        onTeamSelected = { t, _ -> newAway = t },
                        onCustomTeamEntered = { newAway = it }
                    )
                    OutlinedTextField(
                        value = newDate,
                        onValueChange = { newDate = it },
                        label = { Text("Date & Time") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val newMatch = mutableMapOf<String, Any>(
                            "id" to (selectedMatchweek * 100 + fixturesList.size + 1),
                            "matchweek" to selectedMatchweek,
                            "homeTeamName" to newHome,
                            "homeTeamShort" to newHome.take(3).uppercase(),
                            "awayTeamName" to newAway,
                            "awayTeamShort" to newAway.take(3).uppercase(),
                            "kickoffTimestamp" to (System.currentTimeMillis() + 86400000L),
                            "date" to (newDate.split("•").getOrNull(0)?.trim() ?: "21 Nov 2026"),
                            "time" to (newDate.split("•").getOrNull(1)?.trim() ?: "15:00"),
                            "league" to newLeague
                        )
                        fixturesList = fixturesList + newMatch
                        showAddDialog = false
                    }
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamDropdownSelector(
    label: String,
    selectedTeam: String,
    selectedLeague: String,
    onTeamSelected: (String, String) -> Unit,
    onCustomTeamEntered: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val leagueMap = PremierLeagueApiRepository.leagueTeams
    val teams = leagueMap[selectedLeague] ?: leagueMap["Premier League"] ?: emptyList()

    if (selectedLeague == "Other") {
        OutlinedTextField(
            value = selectedTeam,
            onValueChange = { onCustomTeamEntered(it) },
            label = { Text(label) },
            modifier = Modifier.width(130.dp),
            singleLine = true,
            textStyle = TextStyle(fontSize = 11.sp)
        )
    } else {
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded },
            modifier = Modifier.width(130.dp)
        ) {
            OutlinedTextField(
                value = selectedTeam,
                onValueChange = {},
                readOnly = true,
                label = { Text(label) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true),
                textStyle = TextStyle(fontSize = 11.sp)
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                teams.forEach { team ->
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TeamLogo(teamName = team, league = selectedLeague, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(team, fontSize = 12.sp)
                            }
                        },
                        onClick = {
                            onTeamSelected(team, team)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun AdminMatchResultsTab(
    viewModel: AdminViewModel,
    selectedMatchweek: Int,
    currentMatchResults: List<AdminMatchResultEntity>,
    onDoneCalculated: () -> Unit
) {
    val publishedFixtures by viewModel.publishedFixtures.collectAsState()
    val resultMap = remember(currentMatchResults) {
        currentMatchResults.associateBy { it.fixtureId }
    }

    var scoreState by remember(currentMatchResults, publishedFixtures) {
        mutableStateOf(
            publishedFixtures.mapIndexed { index, f ->
                val fixtureId = (f["id"] as? Int) ?: (selectedMatchweek * 100 + index + 1)
                val res = resultMap[fixtureId]
                fixtureId to (res?.homeScore?.toString() to res?.awayScore?.toString())
            }.toMap()
        )
    }

    var setScoresMap by remember(publishedFixtures) {
        mutableStateOf(
            publishedFixtures.associate { f ->
                val fixtureId = (f["id"] as? Int) ?: (selectedMatchweek * 100 + publishedFixtures.indexOf(f) + 1)
                fixtureId to false
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Matchweek $selectedMatchweek Match Scores",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Enter match scores (${publishedFixtures.size}/${publishedFixtures.size} Full-Time)",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (publishedFixtures.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.clickable {
                        val updatedScores = publishedFixtures.mapIndexed { index, f ->
                            val fixtureId = (f["id"] as? Int) ?: (selectedMatchweek * 100 + index + 1)
                            fixtureId to ("2" to "1")
                        }.toMap()
                        val updatedSet = publishedFixtures.mapIndexed { index, f ->
                            val fixtureId = (f["id"] as? Int) ?: (selectedMatchweek * 100 + index + 1)
                            fixtureId to true
                        }.toMap()
                        scoreState = updatedScores
                        setScoresMap = updatedSet
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Mark All Full-Time", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (publishedFixtures.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(Icons.Default.SportsSoccer, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("No Fixtures Published Yet", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                    Text("Please add or import match fixtures in the Fixtures tab first before entering match results.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                itemsIndexed(publishedFixtures) { index, match ->
                    val fixtureId = (match["id"] as? Int) ?: (selectedMatchweek * 100 + index + 1)
                    val homeTeamName = (match["homeTeamName"] as? String) ?: "Home"
                    val awayTeamName = (match["awayTeamName"] as? String) ?: "Away"
                    val itemLeague = (match["league"] as? String) ?: "Premier League"
                    val dateStr = (match["date"] as? String) ?: "21 Nov 2026"
                    val timeStr = (match["time"] as? String) ?: "15:00"

                    val (hScoreStr, aScoreStr) = scoreState[fixtureId] ?: ("" to "")
                    var hScore by remember(hScoreStr) { mutableStateOf(hScoreStr?.toIntOrNull() ?: 0) }
                    var aScore by remember(aScoreStr) { mutableStateOf(aScoreStr?.toIntOrNull() ?: 0) }
                    val isSet = setScoresMap[fixtureId] ?: false

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = if (isSet) Color(0xFF00C853) else MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = if (isSet) "SCORE SET ($hScore - $aScore)" else "FULL-TIME",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }

                                Text(
                                    text = "$dateStr • $timeStr".uppercase(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    TeamLogo(teamName = homeTeamName, league = itemLeague, modifier = Modifier.size(38.dp))
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = homeTeamName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = homeTeamName.take(3).uppercase(),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                ) {
                                    ScoreEntryStepper(
                                        value = hScore,
                                        onValueChange = { newH ->
                                            if (!isSet) {
                                                hScore = newH
                                                scoreState = scoreState.toMutableMap().apply {
                                                    put(fixtureId, hScore.toString() to aScore.toString())
                                                }
                                            }
                                        }
                                    )
                                    Text(":", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
                                    ScoreEntryStepper(
                                        value = aScore,
                                        onValueChange = { newA ->
                                            if (!isSet) {
                                                aScore = newA
                                                scoreState = scoreState.toMutableMap().apply {
                                                    put(fixtureId, hScore.toString() to aScore.toString())
                                                }
                                            }
                                        }
                                    )
                                }

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    TeamLogo(teamName = awayTeamName, league = itemLeague, modifier = Modifier.size(38.dp))
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = awayTeamName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = awayTeamName.take(3).uppercase(),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            if (!isSet) {
                                Button(
                                    onClick = {
                                        setScoresMap = setScoresMap.toMutableMap().apply {
                                            put(fixtureId, true)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Set Score", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                                }
                            } else {
                                Button(
                                    onClick = {
                                        setScoresMap = setScoresMap.toMutableMap().apply {
                                            put(fixtureId, false)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Edit Score", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = {
                    val resultsToSave = publishedFixtures.mapIndexed { index, match ->
                        val fixtureId = (match["id"] as? Int) ?: (selectedMatchweek * 100 + index + 1)
                        val (hStr, aStr) = scoreState[fixtureId] ?: ("0" to "0")
                        val h = hStr?.toIntOrNull() ?: 0
                        val a = aStr?.toIntOrNull() ?: 0
                        AdminMatchResultEntity(fixtureId = fixtureId, matchweek = selectedMatchweek, homeScore = h, awayScore = a)
                    }
                    viewModel.saveResultsAndCalculateStandings(resultsToSave) {
                        onDoneCalculated()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853))
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(20.dp), tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Done & Calculate Standings", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
            }
        }
    }
}

@Composable
fun ScoreEntryStepper(
    value: Int,
    onValueChange: (Int) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(
                MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(2.dp)
    ) {
        IconButton(
            onClick = { if (value > 0) onValueChange(value - 1) },
            enabled = value > 0,
            modifier = Modifier.size(28.dp)
        ) {
            Text("-", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
        }
        Text(
            text = value.toString(),
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        IconButton(
            onClick = { onValueChange(value + 1) },
            modifier = Modifier.size(28.dp)
        ) {
            Text("+", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
fun AdminPredictionCard(pred: AdminPredictionEntity) {
    val initials = remember(pred.username) {
        pred.username.take(2).uppercase()
    }

    val parsedPredictions = remember(pred.predictionsJson) {
        val list = mutableListOf<Pair<String, String>>()
        try {
            val arr = JSONArray(pred.predictionsJson)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val home = obj.optString("home", "Home")
                val away = obj.optString("away", "Away")
                val hScore = obj.optInt("homeScore", 0)
                val aScore = obj.optInt("awayScore", 0)
                list.add("$home vs $away" to "$hScore - $aScore")
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        list
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(initials, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                    Text(
                        text = "@${pred.username}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "MW ${pred.matchweek}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                parsedPredictions.forEach { (match, score) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(match, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = score,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminQrScanner(
    onQrCodeScanned: (String) -> Unit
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .background(Color.Black, shape = RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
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

                        @SuppressLint("TrustAllX509TrustManager", "UnsafeOptInUsageError")
                        val imageAnalysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build().also { analysis ->
                                analysis.setAnalyzer(executor) { imageProxy ->
                                    val mediaImage = imageProxy.image
                                    if (mediaImage != null) {
                                        val image = InputImage.fromMediaImage(
                                            mediaImage,
                                            imageProxy.imageInfo.rotationDegrees
                                        )
                                        barcodeScanner.process(image)
                                            .addOnSuccessListener { barcodes ->
                                                for (barcode in barcodes) {
                                                    barcode.rawValue?.let { raw ->
                                                        onQrCodeScanned(raw)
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
                    }, ContextCompat.getMainExecutor(context))

                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("Camera Permission Required", color = Color.White)
        }
    }
}
