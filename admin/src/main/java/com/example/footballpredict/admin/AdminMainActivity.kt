package com.example.footballpredict.admin

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.footballpredict.admin.api.PremierLeagueApiRepository
import com.example.footballpredict.admin.db.AdminMatchResultEntity
import com.example.footballpredict.admin.db.AdminPredictionEntity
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
    val isMatchweekLocked by viewModel.isMatchweekLocked.collectAsState()
    val lockedAtTimestamp by viewModel.lockedAtTimestamp.collectAsState()
    val isAllPicksShared by viewModel.isAllPicksShared.collectAsState()
    val hasFallbackPasscode by viewModel.hasFallbackPasscode.collectAsState()

    val latestReceivingLocked by rememberUpdatedState(isMatchweekLocked)
    var selectedTab by remember { mutableStateOf(0) } // 0: Fixtures, 1: Results, 2: Standings, 3: Predict, 4: Preds
    var showAdminScanner by remember { mutableStateOf(false) }
    var wifiStatusText by remember { mutableStateOf("Listening on port ${WifiDirectTransferHelper.DEFAULT_PORT}") }
    val localIp = remember { WifiDirectTransferHelper.getLocalIpAddress() }

    // Lock confirmation & device credential / passcode verification state
    var showLockConfirmDialog by remember { mutableStateOf(false) }
    var showFallbackPasswordDialog by remember { mutableStateOf(false) }
    var pendingAfterLockAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    // Share All Predictions state
    var animatedAllPicksQrBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var wifiAllPicksPayload by remember { mutableStateOf<String?>(null) }

    val deviceCredentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.lockMatchweekPermanently()
            val after = pendingAfterLockAction
            pendingAfterLockAction = null
            after?.invoke()
        } else {
            pendingAfterLockAction = null
        }
    }

    fun startLockFlow(onLockedSuccess: (() -> Unit)? = null) {
        pendingAfterLockAction = onLockedSuccess
        showLockConfirmDialog = true
    }

    LaunchedEffect(Unit) {
        val unregisterNsd = WifiDirectTransferHelper.registerNsdService(context, "Unbeaten-Admin")
        try {
            WifiDirectTransferHelper.startServer(
                port = WifiDirectTransferHelper.DEFAULT_PORT,
                isAccepting = { !latestReceivingLocked },
                onServerStarted = { actualPort ->
                    wifiStatusText = "Wi-Fi Direct Receiver Ready ($localIp:$actualPort)"
                },
                onDataReceived = { rawPayload ->
                    wifiStatusText = "Received participant picks via Wi-Fi Direct!"
                    viewModel.processScannedQrCode(rawPayload, isLocked = latestReceivingLocked)
                }
            )
        } finally {
            unregisterNsd()
        }
    }

    val adminFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            if (!isMatchweekLocked) {
                viewModel.importPredictionsFromJsonUri(context, it)
            }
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
                selectedTab = 4 // Jump to Preds tab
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        icon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        label = { Text("Place Admin Prediction") },
                        selected = selectedTab == 3,
                        onClick = {
                            selectedTab = 3
                            coroutineScope.launch { drawerState.close() }
                        }
                    )

                    NavigationDrawerItem(
                        icon = { Icon(Icons.Default.Star, contentDescription = null) },
                        label = { Text("Received Predictions (${allPredictions.size})") },
                        selected = selectedTab == 4,
                        onClick = {
                            selectedTab = 4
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
                        label = { Text("Fixtures", maxLines = 1, fontSize = 10.sp) },
                        selected = selectedTab == 0,
                        colors = navColors,
                        onClick = { selectedTab = 0 }
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.EmojiEvents, contentDescription = null) },
                        label = { Text("Results", maxLines = 1, fontSize = 10.sp) },
                        selected = selectedTab == 1,
                        colors = navColors,
                        onClick = { selectedTab = 1 }
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                        label = { Text("Standings", maxLines = 1, fontSize = 10.sp) },
                        selected = selectedTab == 2,
                        colors = navColors,
                        onClick = { selectedTab = 2 }
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        label = { Text("Predict", maxLines = 1, fontSize = 10.sp) },
                        selected = selectedTab == 3,
                        colors = navColors,
                        onClick = { selectedTab = 3 }
                    )
                    NavigationBarItem(
                        icon = { Icon(Icons.Default.Star, contentDescription = null) },
                        label = { Text("Preds (${allPredictions.size})", maxLines = 1, fontSize = 10.sp) },
                        selected = selectedTab == 4,
                        colors = navColors,
                        onClick = { selectedTab = 4 }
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
                if (isMatchweekLocked) {
                    val formattedTime = remember(lockedAtTimestamp) {
                        val ts = lockedAtTimestamp ?: System.currentTimeMillis()
                        SimpleDateFormat("MMM dd, yyyy • HH:mm:ss", Locale.getDefault()).format(Date(ts))
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_top_lock_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = "Locked",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column {
                                    Text(
                                        text = "🔒 MW $selectedMatchweek PERMANENTLY LOCKED",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Text(
                                        text = "Locked at: $formattedTime",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f)
                                    )
                                }
                            }
                            if (isAllPicksShared) {
                                Surface(
                                    color = MaterialTheme.colorScheme.error,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "SHARED",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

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
                        AdminSelfPredictTab(
                            viewModel = viewModel,
                            selectedMatchweek = selectedMatchweek,
                            isMatchweekLocked = isMatchweekLocked,
                            lockedAtTimestamp = lockedAtTimestamp
                        )
                    }
                    4 -> {
                        val duplicateCount = remember(allPredictions) {
                            allPredictions.count { it.isDuplicateUsername }
                        }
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
                                    if (!isMatchweekLocked) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "🔓 Receiving Predictions Open",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = "Ready to receive participant picks via QR, File, or Wi-Fi Direct.",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Button(
                                                onClick = { startLockFlow() },
                                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("admin_lock_matchweek_button")
                                            ) {
                                                Icon(Icons.Default.Lock, contentDescription = "Lock Matchweek", modifier = Modifier.size(16.dp), tint = Color.White)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Lock Week", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color.White)
                                            }
                                        }
                                    } else {
                                        val lockedStr = remember(lockedAtTimestamp) {
                                            SimpleDateFormat("MMM dd, yyyy • HH:mm:ss", Locale.getDefault())
                                                .format(Date(lockedAtTimestamp ?: System.currentTimeMillis()))
                                        }
                                        Surface(
                                            color = MaterialTheme.colorScheme.errorContainer,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_locked_status_card")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "🔒 Matchweek $selectedMatchweek Permanently Locked",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                                Text(
                                                    text = "Locked at: $lockedStr\nCannot be unlocked. Finish all matches and use 'Clear Matchweek & Post New' in Fixtures to open next week.",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f)
                                                )
                                            }
                                        }
                                    }

                                    // Share All Predictions (QR, File, Wi-Fi Direct) — locks both Admin & recipients
                                    if (allPredictions.isNotEmpty()) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                        Text(
                                            text = "Share All Predictions (Locks Admin & Recipients)",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    val doShareQr = {
                                                        coroutineScope.launch {
                                                            val bitmaps = viewModel.generateAllPredictionsAnimatedQrBitmaps()
                                                            if (bitmaps.isNotEmpty()) {
                                                                animatedAllPicksQrBitmaps = bitmaps
                                                            }
                                                        }
                                                    }
                                                    if (!isMatchweekLocked) startLockFlow { doShareQr() } else doShareQr()
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("admin_share_all_qr_button"),
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853)),
                                                contentPadding = PaddingValues(horizontal = 6.dp)
                                            ) {
                                                Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White)
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text("QR", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color.White, maxLines = 1)
                                            }

                                            Button(
                                                onClick = {
                                                    val doShareFile = {
                                                        coroutineScope.launch {
                                                            val uri = viewModel.generateAllPredictionsExportFile(context)
                                                            uri?.let {
                                                                val intent = Intent(Intent.ACTION_SEND).apply {
                                                                    type = "application/json"
                                                                    putExtra(Intent.EXTRA_STREAM, it)
                                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                                }
                                                                context.startActivity(Intent.createChooser(intent, "Share All Predictions (.fnc)"))
                                                            }
                                                        }
                                                    }
                                                    if (!isMatchweekLocked) startLockFlow { doShareFile() } else doShareFile()
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("admin_share_all_file_button"),
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                                contentPadding = PaddingValues(horizontal = 6.dp)
                                            ) {
                                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White)
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text(".FNC", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color.White, maxLines = 1)
                                            }

                                            Button(
                                                onClick = {
                                                    val doShareWifi = {
                                                        coroutineScope.launch {
                                                            val payload = viewModel.generateAllPredictionsExportPayloadJson()
                                                            if (payload != null) {
                                                                wifiAllPicksPayload = payload
                                                            }
                                                        }
                                                    }
                                                    if (!isMatchweekLocked) startLockFlow { doShareWifi() } else doShareWifi()
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("admin_share_all_wifi_button"),
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                                contentPadding = PaddingValues(horizontal = 6.dp)
                                            ) {
                                                Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White)
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text("Wi-Fi", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color.White, maxLines = 1)
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { if (!isMatchweekLocked) showAdminScanner = true },
                                            enabled = !isMatchweekLocked,
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Scan QR", fontSize = 11.sp)
                                        }

                                        Button(
                                            onClick = { if (!isMatchweekLocked) adminFilePicker.launch(arrayOf("application/json", "*/*")) },
                                            enabled = !isMatchweekLocked,
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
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
                                            Icon(Icons.Default.Wifi, contentDescription = "Wi-Fi Direct Receiver", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                            Column {
                                                Text(
                                                    text = if (isMatchweekLocked) "Wi-Fi Direct Receiver Paused (Locked)" else wifiStatusText,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = "Admin IP: $localIp:${WifiDirectTransferHelper.DEFAULT_PORT}",
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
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
                                if (duplicateCount > 0) {
                                    Surface(
                                        color = Color(0xFFF59E0B),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "⚠ $duplicateCount Duplicate(s)",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            if (allPredictions.isEmpty()) {
                                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text("No predictions received yet.\nUse Scan QR, Import File, Wi-Fi Direct, or the Predict tab!", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

    if (showLockConfirmDialog) {
        AlertDialog(
            onDismissRequest = {
                showLockConfirmDialog = false
                pendingAfterLockAction = null
            },
            modifier = Modifier.testTag("admin_lock_confirm_dialog"),
            title = { Text("Lock Matchweek $selectedMatchweek Predictions?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Do you want to lock predictions for Matchweek $selectedMatchweek?\n\n" +
                        "Once locked, you CANNOT unlock it. Neither participants nor Admin can add or change predictions until all matches finish and a new matchweek is posted.",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLockConfirmDialog = false
                        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                        if (keyguardManager?.isDeviceSecure == true) {
                            @Suppress("DEPRECATION")
                            val credentialIntent = keyguardManager.createConfirmDeviceCredentialIntent(
                                "Admin Lock Verification",
                                "Enter your device password/PIN to lock Matchweek $selectedMatchweek predictions permanently."
                            )
                            if (credentialIntent != null) {
                                deviceCredentialLauncher.launch(credentialIntent)
                            } else {
                                showFallbackPasswordDialog = true
                            }
                        } else {
                            showFallbackPasswordDialog = true
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("admin_lock_confirm_yes")
                ) {
                    Text("Yes, Lock Predictions", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showLockConfirmDialog = false
                        pendingAfterLockAction = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showFallbackPasswordDialog) {
        var passwordInput by remember { mutableStateOf("") }
        var confirmInput by remember { mutableStateOf("") }
        var passwordError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = {
                showFallbackPasswordDialog = false
                pendingAfterLockAction = null
            },
            modifier = Modifier.testTag("admin_lock_password_dialog"),
            title = {
                Text(
                    text = if (hasFallbackPasscode) "Enter Device / Admin Password" else "Set Device / Admin Lock Password",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (hasFallbackPasscode) {
                            "Enter your Admin lock password to permanently lock Matchweek $selectedMatchweek predictions."
                        } else {
                            "No OS screen lock detected on this device. Create a password (min 4 characters) to permanently lock Matchweek $selectedMatchweek."
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = {
                            passwordInput = it
                            passwordError = null
                        },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_password_input")
                    )
                    if (!hasFallbackPasscode) {
                        OutlinedTextField(
                            value = confirmInput,
                            onValueChange = {
                                confirmInput = it
                                passwordError = null
                            },
                            label = { Text("Confirm Password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_password_confirm_input")
                        )
                    }
                    passwordError?.let { err ->
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("admin_password_error")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (hasFallbackPasscode) {
                            val ok = viewModel.verifyFallbackPasscodeAndLock(passwordInput)
                            if (ok) {
                                showFallbackPasswordDialog = false
                                val after = pendingAfterLockAction
                                pendingAfterLockAction = null
                                after?.invoke()
                            } else {
                                passwordError = "Incorrect password. Please try again."
                            }
                        } else {
                            if (passwordInput.trim().length < 4) {
                                passwordError = "Password must be at least 4 characters."
                            } else if (passwordInput != confirmInput) {
                                passwordError = "Passwords do not match."
                            } else {
                                val err = viewModel.setFallbackPasscodeAndLock(passwordInput)
                                if (err != null) {
                                    passwordError = err
                                } else {
                                    showFallbackPasswordDialog = false
                                    val after = pendingAfterLockAction
                                    pendingAfterLockAction = null
                                    after?.invoke()
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("admin_password_verify_button")
                ) {
                    Text("Verify & Lock", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showFallbackPasswordDialog = false
                        pendingAfterLockAction = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (animatedAllPicksQrBitmaps.isNotEmpty()) {
        var frameIdx by remember { mutableStateOf(0) }
        LaunchedEffect(animatedAllPicksQrBitmaps) {
            if (animatedAllPicksQrBitmaps.size > 1) {
                while (true) {
                    delay(1200L)
                    frameIdx = (frameIdx + 1) % animatedAllPicksQrBitmaps.size
                }
            }
        }
        AlertDialog(
            onDismissRequest = { animatedAllPicksQrBitmaps = emptyList() },
            title = { Text("All Predictions Animated QR (GW $selectedMatchweek)", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Users scanning this QR receive all ${allPredictions.size} predictions and are locked until next matchweek.",
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center
                    )
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.size(240.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(8.dp)) {
                            Image(
                                bitmap = animatedAllPicksQrBitmaps[frameIdx % animatedAllPicksQrBitmaps.size].asImageBitmap(),
                                contentDescription = "All Predictions QR Frame",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Text("Frame ${(frameIdx % animatedAllPicksQrBitmaps.size) + 1} of ${animatedAllPicksQrBitmaps.size}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            },
            confirmButton = {
                Button(onClick = { animatedAllPicksQrBitmaps = emptyList() }) {
                    Text("Done")
                }
            }
        )
    }

    wifiAllPicksPayload?.let { payload ->
        com.example.footballpredict.admin.util.AdminWifiDirectSendDialog(
            title = "Share All Predictions via Wi-Fi Direct",
            subtitle = "Send all ${allPredictions.size} GW $selectedMatchweek predictions directly to participants and lock editing.",
            payloadJson = payload,
            onDismiss = { wifiAllPicksPayload = null },
            onSentSuccess = { msg ->
                coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
            }
        )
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
                            if (!isMatchweekLocked) {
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
    val predictionRows: List<Triple<String, String, ScoringCalculator.AccuracyType?>>,
    val isDuplicateUsername: Boolean = false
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
    var wifiStandingsPayload by remember { mutableStateOf<String?>(null) }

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
                        ScoringCalculator.getAccuracyType(
                            predHome = pHome,
                            predAway = pAway,
                            actualHome = actual.homeScore,
                            actualAway = actual.awayScore,
                            isCanceled = actual.isCanceled
                        )
                    } else {
                        null
                    }

                    val pts = if (actual != null) {
                        ScoringCalculator.calculatePoints(
                            predHome = pHome,
                            predAway = pAway,
                            actualHome = actual.homeScore,
                            actualAway = actual.awayScore,
                            isCanceled = actual.isCanceled
                        )
                    } else {
                        0
                    }
                    userPoints += pts
                    if (actual != null && !actual.isCanceled) {
                        when (pts) {
                            3 -> exacts++
                            2 -> margins++
                            1 -> outcomes++
                        }
                    }

                    val label = when (accuracyType) {
                        ScoringCalculator.AccuracyType.EXACT -> "Exact (3 Pts)"
                        ScoringCalculator.AccuracyType.MARGIN -> "Margin (2 Pts)"
                        ScoringCalculator.AccuracyType.OUTCOME -> "Outcome (1 Pt)"
                        ScoringCalculator.AccuracyType.MISS -> "Miss (0 Pts)"
                        ScoringCalculator.AccuracyType.CANCELED -> "Canceled (0 Pts)"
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
                        predictionRows = predRows,
                        isDuplicateUsername = pred.isDuplicateUsername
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

                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            coroutineScope.launch {
                                val payload = viewModel.generateGameweekSyncJsonPayload(requirePrizes = false)?.toString()
                                if (payload != null) {
                                    wifiStandingsPayload = payload
                                } else {
                                    snackbarHostState.showSnackbar("Unable to prepare standings payload.")
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("admin_share_standings_wifi_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                    ) {
                        Icon(Icons.Default.Wifi, contentDescription = "Share Standings via Wi-Fi Direct", modifier = Modifier.size(16.dp), tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share Standings via Wi-Fi Direct", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, color = Color.White)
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
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = item.username,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 15.sp,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                if (item.isDuplicateUsername) {
                                                    Surface(
                                                        color = Color(0xFFF59E0B),
                                                        shape = RoundedCornerShape(4.dp)
                                                    ) {
                                                        Text(
                                                            text = "DUP • ${item.deviceId.takeLast(4).uppercase()}",
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color.White,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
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
                                                ScoringCalculator.AccuracyType.CANCELED -> Color(0xFFF59E0B) // Amber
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

    wifiStandingsPayload?.let { payload ->
        com.example.footballpredict.admin.util.AdminWifiDirectSendDialog(
            title = "Send Standings via Wi-Fi Direct",
            subtitle = "Send GW $selectedMatchweek results, canceled matches, and leaderboard directly to participant devices.",
            payloadJson = payload,
            onDismiss = { wifiStandingsPayload = null },
            onSentSuccess = { msg ->
                coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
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
    val fixturesList by viewModel.publishedFixtures.collectAsState()
    val isMatchweekLocked by viewModel.isMatchweekLocked.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var unfinishedWarningText by remember { mutableStateOf<String?>(null) }
    var animatedFixturesBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var wifiFixturesPayload by remember { mutableStateOf<String?>(null) }

    val hasPredictions = remember(allPredictions, selectedMatchweek) {
        allPredictions.any { it.matchweek == selectedMatchweek }
    }
    val allFinished = remember(fixturesList, matchResults) {
        if (fixturesList.isEmpty()) true
        else {
            val resultIds = matchResults.map { it.fixtureId }.toSet()
            fixturesList.indices.all { idx ->
                val fId = (fixturesList[idx]["id"] as? Int) ?: (selectedMatchweek * 100 + idx + 1)
                resultIds.contains(fId)
            }
        }
    }
    val isFixturesLocked = isMatchweekLocked || (hasPredictions && !allFinished)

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
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Text(
                            text = "🔒 Fixtures Locked for GW $selectedMatchweek. Finish all matches in Results and tap 'Clear Matchweek & Post New' below to publish the next matchweek.",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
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
                        text = "(${fixturesList.size} Matches • Saved to DB)",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (fixturesList.isNotEmpty() && (hasPredictions || isMatchweekLocked) && !allFinished) {
                                val resolvedIds = matchResults.map { it.fixtureId }.toSet()
                                val pendingCount = fixturesList.indices.count { idx ->
                                    val fId = (fixturesList[idx]["id"] as? Int) ?: (selectedMatchweek * 100 + idx + 1)
                                    !resolvedIds.contains(fId)
                                }
                                unfinishedWarningText = "You cannot clear Matchweek $selectedMatchweek yet because $pendingCount of ${fixturesList.size} match(es) are not finished.\n\nGo to the Results tab to enter final scores or mark canceled matches first."
                            } else {
                                showClearConfirmDialog = true
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("admin_clear_matchweek_button")
                    ) {
                        Icon(Icons.Default.ClearAll, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear & New", fontSize = 11.sp, maxLines = 1)
                    }

                    Button(
                        onClick = {
                            if (isFixturesLocked) {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Matchweek $selectedMatchweek is locked! Finish matches & use 'Clear & New' first.")
                                }
                            } else {
                                showAddDialog = true
                            }
                        },
                        enabled = !isFixturesLocked,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("admin_add_match_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Match", fontSize = 12.sp, maxLines = 1)
                    }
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
                            text = "Tap 'Add Match' above to publish persisted fixtures for Matchweek $selectedMatchweek. They automatically appear in Results and Predict!",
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
                    itemsIndexed(fixturesList, key = { idx, f -> (f["id"] as? Int) ?: idx }) { index, fixture ->
                        val fixtureId = (fixture["id"] as? Int) ?: (selectedMatchweek * 100 + index + 1)
                        var homeName by remember(fixtureId, fixture["homeTeamName"]) { mutableStateOf(fixture["homeTeamName"].toString()) }
                        var awayName by remember(fixtureId, fixture["awayTeamName"]) { mutableStateOf(fixture["awayTeamName"].toString()) }
                        var matchTime by remember(fixtureId, fixture["date"], fixture["time"]) { mutableStateOf("${fixture["date"]} • ${fixture["time"]}") }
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
                                                val d = it.split("•").getOrNull(0)?.trim() ?: "27 Nov 2026"
                                                val t = it.split("•").getOrNull(1)?.trim() ?: "15:00"
                                                viewModel.updateMatchFixture(fixtureId, date = d, time = t)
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
                                                    viewModel.updateMatchFixture(fixtureId, homeTeamName = team)
                                                }
                                            },
                                            onCustomTeamEntered = { team ->
                                                if (!isFixturesLocked) {
                                                    homeName = team
                                                    viewModel.updateMatchFixture(fixtureId, homeTeamName = team)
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
                                                    viewModel.updateMatchFixture(fixtureId, awayTeamName = team)
                                                }
                                            },
                                            onCustomTeamEntered = { team ->
                                                if (!isFixturesLocked) {
                                                    awayName = team
                                                    viewModel.updateMatchFixture(fixtureId, awayTeamName = team)
                                                }
                                            }
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            if (isFixturesLocked) {
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar("Cannot delete fixtures while Matchweek $selectedMatchweek is locked!")
                                                }
                                            } else {
                                                viewModel.deleteMatchFixture(fixtureId)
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

                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        wifiFixturesPayload = viewModel.generateGameweekFixturesJsonPayload(fixturesList).toString()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_share_fixtures_wifi_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Icon(Icons.Default.Wifi, contentDescription = "Share Matches via Wi-Fi Direct", modifier = Modifier.size(18.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Share Matches via Wi-Fi Direct", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                }
            }
        }
    }

    unfinishedWarningText?.let { warning ->
        AlertDialog(
            onDismissRequest = { unfinishedWarningText = null },
            title = { Text("Matches Not Finished Yet", fontWeight = FontWeight.Bold) },
            text = { Text(warning, fontSize = 13.sp) },
            confirmButton = {
                Button(onClick = { unfinishedWarningText = null }) {
                    Text("OK")
                }
            }
        )
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            modifier = Modifier.testTag("admin_clear_matchweek_confirm_dialog"),
            title = { Text("Clear Matchweek & Post New?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This will archive Matchweek $selectedMatchweek results/standings, clear its active fixtures, and start fresh on Matchweek ${selectedMatchweek + 1} (unlocking predictions for the new week).\n\nProceed?",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirmDialog = false
                        viewModel.clearMatchweekAndStartNew { ok, msg ->
                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    },
                    modifier = Modifier.testTag("admin_clear_matchweek_confirm_yes")
                ) {
                    Text("Yes, Start GW ${selectedMatchweek + 1}", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    wifiFixturesPayload?.let { payload ->
        com.example.footballpredict.admin.util.AdminWifiDirectSendDialog(
            title = "Send Matches via Wi-Fi Direct",
            subtitle = "Push Gameweek $selectedMatchweek fixtures directly to a participant device.",
            payloadJson = payload,
            onDismiss = { wifiFixturesPayload = null },
            onSentSuccess = { msg ->
                coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
            }
        )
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
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable, true),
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
                        viewModel.addMatchFixture(
                            league = newLeague,
                            homeTeamName = newHome,
                            awayTeamName = newAway,
                            date = newDate.split("•").getOrNull(0)?.trim() ?: "21 Nov 2026",
                            time = newDate.split("•").getOrNull(1)?.trim() ?: "15:00"
                        )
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
                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true),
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

    var setScoresMap by remember(currentMatchResults, publishedFixtures) {
        mutableStateOf(
            publishedFixtures.mapIndexed { index, f ->
                val fixtureId = (f["id"] as? Int) ?: (selectedMatchweek * 100 + index + 1)
                val res = resultMap[fixtureId]
                fixtureId to (res != null && !res.isCanceled)
            }.toMap()
        )
    }

    var canceledMap by remember(currentMatchResults, publishedFixtures) {
        mutableStateOf(
            publishedFixtures.mapIndexed { index, f ->
                val fixtureId = (f["id"] as? Int) ?: (selectedMatchweek * 100 + index + 1)
                val res = resultMap[fixtureId]
                fixtureId to (res?.isCanceled == true)
            }.toMap()
        )
    }

    val completedCount = publishedFixtures.indices.count { index ->
        val fixtureId = (publishedFixtures[index]["id"] as? Int) ?: (selectedMatchweek * 100 + index + 1)
        setScoresMap[fixtureId] == true || canceledMap[fixtureId] == true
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
                    text = "Enter match scores ($completedCount/${publishedFixtures.size} Resolved)",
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
                            val existing = scoreState[fixtureId]
                            val hVal = existing?.first?.takeIf { !it.isNullOrBlank() } ?: "0"
                            val aVal = existing?.second?.takeIf { !it.isNullOrBlank() } ?: "0"
                            fixtureId to (hVal to aVal)
                        }.toMap()
                        val updatedSet = publishedFixtures.mapIndexed { index, f ->
                            val fixtureId = (f["id"] as? Int) ?: (selectedMatchweek * 100 + index + 1)
                            fixtureId to true
                        }.toMap()
                        val updatedCanceled = publishedFixtures.mapIndexed { index, f ->
                            val fixtureId = (f["id"] as? Int) ?: (selectedMatchweek * 100 + index + 1)
                            fixtureId to false
                        }.toMap()
                        scoreState = updatedScores
                        setScoresMap = updatedSet
                        canceledMap = updatedCanceled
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
                    val hScore = hScoreStr?.toIntOrNull() ?: 0
                    val aScore = aScoreStr?.toIntOrNull() ?: 0
                    val isCanceled = canceledMap[fixtureId] ?: false
                    val isSet = (setScoresMap[fixtureId] ?: false) && !isCanceled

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
                                    color = when {
                                        isCanceled -> Color(0xFFF59E0B)
                                        isSet -> Color(0xFF00C853)
                                        else -> MaterialTheme.colorScheme.primaryContainer
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = when {
                                            isCanceled -> "MATCH CANCELED (0 PTS)"
                                            isSet -> "SCORE SET ($hScore - $aScore)"
                                            else -> "FULL-TIME"
                                        },
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isCanceled || isSet) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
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
                                        enabled = !isSet && !isCanceled,
                                        onValueChange = { newH ->
                                            if (!isSet && !isCanceled) {
                                                scoreState = scoreState.toMutableMap().apply {
                                                    put(fixtureId, newH.toString() to aScore.toString())
                                                }
                                            }
                                        }
                                    )
                                    Text(":", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
                                    ScoreEntryStepper(
                                        value = aScore,
                                        enabled = !isSet && !isCanceled,
                                        onValueChange = { newA ->
                                            if (!isSet && !isCanceled) {
                                                scoreState = scoreState.toMutableMap().apply {
                                                    put(fixtureId, hScore.toString() to newA.toString())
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

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!isSet) {
                                    Button(
                                        onClick = {
                                            canceledMap = canceledMap.toMutableMap().apply { put(fixtureId, false) }
                                            scoreState = scoreState.toMutableMap().apply {
                                                put(fixtureId, hScore.toString() to aScore.toString())
                                            }
                                            setScoresMap = setScoresMap.toMutableMap().apply {
                                                put(fixtureId, true)
                                            }
                                        },
                                        enabled = !isCanceled,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_set_score_button_$fixtureId"),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Set Score", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White, maxLines = 1)
                                    }
                                } else {
                                    Button(
                                        onClick = {
                                            setScoresMap = setScoresMap.toMutableMap().apply {
                                                put(fixtureId, false)
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_edit_score_button_$fixtureId"),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Edit Score", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        val nextCanceled = !isCanceled
                                        canceledMap = canceledMap.toMutableMap().apply { put(fixtureId, nextCanceled) }
                                        if (nextCanceled) {
                                            setScoresMap = setScoresMap.toMutableMap().apply { put(fixtureId, false) }
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_match_canceled_button_$fixtureId"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (isCanceled) Color(0xFFF59E0B) else Color.Transparent,
                                        contentColor = if (isCanceled) Color.White else Color(0xFFF59E0B)
                                    )
                                ) {
                                    Icon(Icons.Default.Block, contentDescription = "Match Canceled", modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (isCanceled) "Canceled ✓" else "Match Canceled",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = {
                    val resultsToSave = publishedFixtures.mapIndexedNotNull { index, match ->
                        val fixtureId = (match["id"] as? Int) ?: (selectedMatchweek * 100 + index + 1)
                        val isCanceled = canceledMap[fixtureId] ?: false
                        val isSet = setScoresMap[fixtureId] ?: false
                        val (hStr, aStr) = scoreState[fixtureId] ?: (null to null)
                        if (!isCanceled && !isSet && hStr.isNullOrBlank() && aStr.isNullOrBlank()) {
                            null
                        } else {
                            val h = if (isCanceled) 0 else (hStr?.toIntOrNull() ?: 0)
                            val a = if (isCanceled) 0 else (aStr?.toIntOrNull() ?: 0)
                            AdminMatchResultEntity(
                                fixtureId = fixtureId,
                                matchweek = selectedMatchweek,
                                homeScore = h,
                                awayScore = a,
                                isCanceled = isCanceled
                            )
                        }
                    }
                    viewModel.saveResultsAndCalculateStandings(resultsToSave) {
                        onDoneCalculated()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("admin_calculate_standings_button"),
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
    enabled: Boolean = true,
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
            enabled = enabled && value > 0,
            modifier = Modifier.size(32.dp)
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
            enabled = enabled,
            modifier = Modifier.size(32.dp)
        ) {
            Text("+", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
fun AdminSelfPredictTab(
    viewModel: AdminViewModel,
    selectedMatchweek: Int,
    isMatchweekLocked: Boolean,
    lockedAtTimestamp: Long?
) {
    val publishedFixtures by viewModel.publishedFixtures.collectAsState()
    var username by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var successMsg by remember { mutableStateOf<String?>(null) }
    var scoreMap by remember(selectedMatchweek, publishedFixtures) {
        mutableStateOf(
            publishedFixtures.mapIndexed { idx, f ->
                val fId = (f["id"] as? Int) ?: (selectedMatchweek * 100 + idx + 1)
                fId to (0 to 0)
            }.toMap()
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text(
                text = "Place Admin Prediction (GW $selectedMatchweek)",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Submit predictions with a unique username directly from Admin Console.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (isMatchweekLocked) {
            val formattedTime = remember(lockedAtTimestamp) {
                SimpleDateFormat("MMM dd, yyyy • HH:mm:ss", Locale.getDefault())
                    .format(Date(lockedAtTimestamp ?: System.currentTimeMillis()))
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_predict_locked_banner"),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                    Text(
                        text = "Predictions locked since $formattedTime. Neither Admin nor users can place or edit predictions until matches finish and a new matchweek is posted.",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        OutlinedTextField(
            value = username,
            onValueChange = {
                username = it
                errorMsg = null
                successMsg = null
            },
            enabled = !isMatchweekLocked,
            label = { Text("Unique Participant Username") },
            placeholder = { Text("Enter username (e.g. CoachSam)") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_predict_username_input"),
            shape = RoundedCornerShape(12.dp)
        )

        errorMsg?.let { err ->
            Text(
                text = err,
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("admin_predict_error")
            )
        }
        successMsg?.let { msg ->
            Text(
                text = msg,
                color = Color(0xFF00C853),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (publishedFixtures.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No fixtures posted for Matchweek $selectedMatchweek yet.\nAdd matches in the Fixtures tab first.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(publishedFixtures) { idx, match ->
                    val fId = (match["id"] as? Int) ?: (selectedMatchweek * 100 + idx + 1)
                    val home = (match["homeTeamName"] as? String) ?: "Home"
                    val away = (match["awayTeamName"] as? String) ?: "Away"
                    val league = (match["league"] as? String) ?: "Premier League"
                    val current = scoreMap[fId] ?: (0 to 0)

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f)
                            ) {
                                TeamLogo(teamName = home, league = league, modifier = Modifier.size(34.dp))
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(home, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ScoreEntryStepper(
                                    value = current.first,
                                    enabled = !isMatchweekLocked,
                                    onValueChange = { newH ->
                                        scoreMap = scoreMap.toMutableMap().apply { put(fId, newH to current.second) }
                                    }
                                )
                                Text(":", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                ScoreEntryStepper(
                                    value = current.second,
                                    enabled = !isMatchweekLocked,
                                    onValueChange = { newA ->
                                        scoreMap = scoreMap.toMutableMap().apply { put(fId, current.first to newA) }
                                    }
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f)
                            ) {
                                TeamLogo(teamName = away, league = league, modifier = Modifier.size(34.dp))
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(away, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    viewModel.placeAdminPrediction(username, scoreMap) { ok, msg ->
                        if (ok) {
                            username = ""
                            errorMsg = null
                            successMsg = msg
                        } else {
                            successMsg = null
                            errorMsg = msg
                        }
                    }
                },
                enabled = !isMatchweekLocked,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("admin_predict_submit_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Place & Save Prediction", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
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
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_prediction_card_${pred.id}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = if (pred.isDuplicateUsername) Color(0xFFF59E0B) else MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                initials,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (pred.isDuplicateUsername) Color.White else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "@${pred.username}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Device ID: ${pred.deviceId.takeLast(6).uppercase()}",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (pred.isDuplicateUsername) {
                        Surface(
                            color = Color(0xFFF59E0B),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = "Duplicate Username", modifier = Modifier.size(11.dp), tint = Color.White)
                                Text(
                                    text = "DUPLICATE",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    color = Color.White
                                )
                            }
                        }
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
