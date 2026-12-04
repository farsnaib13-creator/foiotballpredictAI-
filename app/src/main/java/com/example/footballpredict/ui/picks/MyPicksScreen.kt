package com.example.footballpredict.ui.picks

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview as CameraPreview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.footballpredict.ui.transfer.WifiDirectReceiveDialog
import com.example.footballpredict.ui.transfer.WifiDirectSendPanel
import com.example.footballpredict.util.AllPicksPdfGenerator
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.util.concurrent.Executors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyPicksScreen(
    viewModel: MyPicksViewModel
) {
    val context = LocalContext.current
    val activeMatchweek by viewModel.activeMatchweek.collectAsState()
    val participantPredictions by viewModel.participantPredictions.collectAsState()
    val currentUsername by viewModel.currentUsername.collectAsState()
    val scanMessage by viewModel.scanMessage.collectAsState()
    val animatedQrBitmaps by viewModel.animatedQrBitmaps.collectAsState()
    val singleQrBitmap by viewModel.singleQrBitmap.collectAsState()
    val allPicksPayloadJson by viewModel.allPicksPayloadJson.collectAsState()
    val isAdminLocked by viewModel.isAdminLocked.collectAsState()
    val adminLockedAt by viewModel.adminLockedAt.collectAsState()

    val localDeviceId = remember { viewModel.localDeviceId }
    var searchQuery by remember { mutableStateOf("") }

    val sortedParticipantPredictions = remember(participantPredictions, localDeviceId, searchQuery) {
        participantPredictions
            .filter { item ->
                searchQuery.isBlank() ||
                    item.username.contains(searchQuery, ignoreCase = true) ||
                    item.predictionsJson.contains(searchQuery, ignoreCase = true)
            }
            .sortedWith(
                compareByDescending<com.example.footballpredict.data.db.ParticipantPredictionEntity> {
                    it.deviceId == localDeviceId
                }.thenBy { it.username }
            )
    }

    val duplicateBaseNames = remember(participantPredictions) {
        participantPredictions
            .groupingBy { it.username.substringBefore(" (").trim().lowercase() }
            .eachCount()
            .filter { it.value > 1 }
            .keys
    }

    var showScannerDialog by remember { mutableStateOf(false) }
    var showReceiveOptionsDialog by remember { mutableStateOf(false) }
    var showTransferModal by remember { mutableStateOf(false) }
    var showWifiReceiveDialog by remember { mutableStateOf(false) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            viewModel.importPicksFromJsonUri(context, it)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(scanMessage) {
        scanMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearScanMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "All picks • GW $activeMatchweek",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (isAdminLocked) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "🔒 ADMIN LOCKED",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // EXPORT Button (Yellow/Gold) - Exports real A4 PDF
                        Button(
                            onClick = {
                                val pdfUri = AllPicksPdfGenerator.generateAllPicksPdf(context, activeMatchweek, participantPredictions)
                                if (pdfUri != null) {
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/pdf"
                                        putExtra(Intent.EXTRA_STREAM, pdfUri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share All Picks PDF"))
                                } else {
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("No predictions to export to PDF.")
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFC107), contentColor = Color.Black)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("EXPORT", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                        }

                        // SHARE Button (Yellow/Gold) - opens PredictionTransferModal
                        Button(
                            onClick = {
                                viewModel.generateAllPicksQrData()
                                showTransferModal = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("mypicks_share_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFC107), contentColor = Color.Black)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("SHARE", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                        }

                        // RECEIVE Button (Blue/Primary) - opens choice dialog
                        Button(
                            onClick = { showReceiveOptionsDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("mypicks_receive_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White)
                        ) {
                            Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("RECEIVE", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search username or team in All Picks...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search Picks") },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear Search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mypicks_search_input")
            )

            Text(
                text = "SAVED PREDICTIONS (${sortedParticipantPredictions.size} / ${participantPredictions.size} PLAYERS)",
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.sp
            )

            if (sortedParticipantPredictions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (searchQuery.isNotBlank()) "No predictions match '$searchQuery'." else "No saved predictions yet.\nMake predictions in the Matches tab and lock them!",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(sortedParticipantPredictions, key = { it.id }) { item ->
                        val initials = remember(item.username) {
                            item.username.take(2).uppercase()
                        }
                        val isThisDevice = remember(item.deviceId, localDeviceId) {
                            item.deviceId == localDeviceId
                        }
                        val isDupName = remember(item.username, duplicateBaseNames) {
                            item.username.substringBefore(" (").trim().lowercase() in duplicateBaseNames
                        }

                        val parsedPredictions = remember(item.predictionsJson) {
                            val list = mutableListOf<Pair<String, String>>()
                            try {
                                val arr = JSONArray(item.predictionsJson)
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
                            colors = CardDefaults.cardColors(
                                containerColor = if (isThisDevice) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface
                            ),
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
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            color = if (isThisDevice) Color(0xFFFFC107) else MaterialTheme.colorScheme.primaryContainer,
                                            shape = CircleShape,
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = initials,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = if (isThisDevice) Color.Black else MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "@${item.username}",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.padding(top = 2.dp)
                                            ) {
                                                if (isThisDevice) {
                                                    Surface(
                                                        color = Color(0xFFFFC107),
                                                        shape = RoundedCornerShape(6.dp)
                                                    ) {
                                                        Text(
                                                            text = "THIS DEVICE",
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 9.sp,
                                                            color = Color.Black,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                Surface(
                                                    color = when {
                                                        isAdminLocked -> MaterialTheme.colorScheme.errorContainer
                                                        item.isSharedToAdmin -> Color(0xFF0284C7)
                                                        else -> Color(0xFF00C853)
                                                    },
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = when {
                                                            isAdminLocked -> "ADMIN LOCKED"
                                                            item.isSharedToAdmin -> "SHARED • LOCKED"
                                                            else -> "UNSHARED"
                                                        },
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 9.sp,
                                                        color = if (isAdminLocked) MaterialTheme.colorScheme.onErrorContainer else Color.White,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                                if (isDupName) {
                                                    Surface(
                                                        color = Color(0xFFF59E0B),
                                                        shape = RoundedCornerShape(6.dp)
                                                    ) {
                                                        Text(
                                                            text = "ID: ${item.deviceId.takeLast(4).uppercase()}",
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 9.sp,
                                                            color = Color.Black,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (!isAdminLocked && !item.isSharedToAdmin) {
                                        IconButton(
                                            onClick = { viewModel.deletePrediction(item.id) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("mypicks_delete_button_${item.id}")
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                                        }
                                    } else {
                                        Icon(
                                            Icons.Default.Lock,
                                            contentDescription = "Locked",
                                            tint = MaterialTheme.colorScheme.outline,
                                            modifier = Modifier.padding(horizontal = 12.dp).size(18.dp)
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
                }
            }
        }
    }

    if (showReceiveOptionsDialog) {
        AlertDialog(
            onDismissRequest = { showReceiveOptionsDialog = false },
            title = { Text("Receive Predictions & Sync Data", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Select how you want to receive and import prediction data:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Button(
                        onClick = {
                            showReceiveOptionsDialog = false
                            showScannerDialog = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Scan QR Code (Camera)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            showReceiveOptionsDialog = false
                            filePickerLauncher.launch(arrayOf("application/json", "*/*"))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import .fnc Prediction File", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            showReceiveOptionsDialog = false
                            showWifiReceiveDialog = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("mypicks_receive_wifi_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7), contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.Wifi, contentDescription = "Receive via Wi-Fi Direct", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Receive via Wi-Fi Direct", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReceiveOptionsDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showWifiReceiveDialog) {
        WifiDirectReceiveDialog(
            title = "Receive Picks via Wi-Fi Direct",
            subtitle = "Keep this screen open while the sender transmits picks or Admin sync.",
            serviceLabel = "Unbeaten-AllPicks",
            onDismiss = { showWifiReceiveDialog = false },
            onDataReceived = { raw ->
                viewModel.processAdminSyncQr(raw)
                showWifiReceiveDialog = false
            }
        )
    }

    if (showTransferModal) {
        PredictionTransferModal(
            username = "DevicePicks_GW$activeMatchweek",
            animatedBitmaps = animatedQrBitmaps,
            singleBitmap = singleQrBitmap,
            payloadJson = allPicksPayloadJson ?: viewModel.buildAllPicksJsonString(),
            onDismiss = { showTransferModal = false },
            onMarkSharedAndDone = {
                viewModel.markDevicePredictionsSharedToAdmin()
                showTransferModal = false
            },
            onWifiTransferSuccess = {
                viewModel.markDevicePredictionsSharedToAdmin()
            },
            onShareFile = {
                val uri = viewModel.exportAllPicksFileUri(context)
                uri?.let {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_STREAM, it)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share Predictions FNC File"))
                }
            },
            onCopyData = {
                val payload = allPicksPayloadJson ?: viewModel.buildAllPicksJsonString()
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = ClipData.newPlainText("All Picks Data", payload)
                clipboard.setPrimaryClip(clip)
                viewModel.markDevicePredictionsSharedToAdmin()
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Copied predictions payload & marked shared to Admin.")
                }
            }
        )
    }

    if (showScannerDialog) {
        AlertDialog(
            onDismissRequest = { showScannerDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Scan Admin Sync QR", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    TextButton(onClick = {
                        showScannerDialog = false
                        filePickerLauncher.launch(arrayOf("application/json", "*/*"))
                    }) {
                        Text("Import File")
                    }
                }
            },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .background(Color.Black, shape = RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidCameraScannerView(
                        onQrScanned = { raw ->
                            viewModel.processAdminSyncQr(raw)
                            showScannerDialog = false
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showScannerDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun PredictionTransferModal(
    username: String,
    animatedBitmaps: List<Bitmap>,
    singleBitmap: Bitmap?,
    payloadJson: String? = null,
    onDismiss: () -> Unit,
    onMarkSharedAndDone: () -> Unit = onDismiss,
    onWifiTransferSuccess: () -> Unit = {},
    onShareFile: () -> Unit,
    onCopyData: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) }
    var currentFrameIndex by remember { mutableStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }

    LaunchedEffect(isPlaying, animatedBitmaps, selectedTab) {
        if (selectedTab == 0 && isPlaying && animatedBitmaps.size > 1) {
            while (true) {
                delay(1200L)
                currentFrameIndex = (currentFrameIndex + 1) % animatedBitmaps.size
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Wifi, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (username.startsWith("@")) username else "@$username",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color.White
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (selectedTab == 3) "Send directly to peer or Admin via Wi-Fi Direct" else "Receiver scans this QR to take data",
                    fontSize = 11.sp,
                    color = Color.Gray,
                    textAlign = TextAlign.Center
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F172A), RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    FilterChip(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        label = { Text("Anim (${animatedBitmaps.size})", fontSize = 10.sp) }
                    )
                    FilterChip(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        label = { Text("Single", fontSize = 10.sp) }
                    )
                    FilterChip(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        label = { Text("File", fontSize = 10.sp) }
                    )
                    FilterChip(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        modifier = Modifier.testTag("mypicks_wifi_tab"),
                        label = { Text("Wi-Fi", fontSize = 10.sp) }
                    )
                }

                if (selectedTab == 3) {
                    WifiDirectSendPanel(
                        payloadJson = payloadJson,
                        transferLabel = "Device Picks to Admin",
                        onTransferSuccess = { onWifiTransferSuccess() }
                    )
                } else {
                    if (selectedTab == 0) {
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(modifier = Modifier.size(8.dp).background(Color(0xFF00C853), RoundedCornerShape(50)))
                                Text(
                                    text = "Frame ${(currentFrameIndex % maxOf(1, animatedBitmaps.size)) + 1} of ${animatedBitmaps.size} • Ultra-Fast Scan",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFCBD5E1)
                                )
                            }
                        }
                    }

                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.size(240.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize().padding(12.dp)
                        ) {
                            val displayBmp = when (selectedTab) {
                                0 -> if (animatedBitmaps.isNotEmpty()) animatedBitmaps[currentFrameIndex % animatedBitmaps.size] else singleBitmap
                                1 -> singleBitmap
                                else -> singleBitmap
                            }

                            displayBmp?.let {
                                Image(
                                    bitmap = it.asImageBitmap(),
                                    contentDescription = "QR Code",
                                    modifier = Modifier.fillMaxSize()
                                )
                            } ?: Text("Generating...", color = Color.Black)
                        }
                    }

                    if (selectedTab == 0 && animatedBitmaps.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { currentFrameIndex = (currentFrameIndex - 1 + animatedBitmaps.size) % animatedBitmaps.size }) {
                                Icon(Icons.Default.FastRewind, contentDescription = "Prev Frame", tint = Color.White)
                            }
                            IconButton(
                                onClick = { isPlaying = !isPlaying },
                                modifier = Modifier
                                    .background(Color(0xFF38BDF8), RoundedCornerShape(50))
                                    .size(42.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = Color.Black
                                )
                            }
                            IconButton(onClick = { currentFrameIndex = (currentFrameIndex + 1) % animatedBitmaps.size }) {
                                Icon(Icons.Default.FastForward, contentDescription = "Next Frame", tint = Color.White)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = Color(0xFF334155),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "⏱ 1.2s",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF38BDF8),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(
                            text = "Predictors just point their camera at this screen — the scanner captures frames automatically in seconds!",
                            fontSize = 10.sp,
                            color = Color.Gray,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onCopyData,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.CopyAll, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy Data", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = onShareFile,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share File", fontSize = 11.sp)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Close", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Button(
                        onClick = onMarkSharedAndDone,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("mypicks_mark_shared_done"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853), contentColor = Color.White)
                    ) {
                        Text("Shared & Done", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        },
        containerColor = Color(0xFF1E293B)
    )
}

@Composable
fun AndroidCameraScannerView(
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
                                if (mediaImage != null) {
                                    val image = InputImage.fromMediaImage(
                                        mediaImage,
                                        imageProxy.imageInfo.rotationDegrees
                                    )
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
                }, ContextCompat.getMainExecutor(context))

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
