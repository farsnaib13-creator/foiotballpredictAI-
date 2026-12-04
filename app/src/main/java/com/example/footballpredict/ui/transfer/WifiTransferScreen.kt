package com.example.footballpredict.ui.transfer

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.footballpredict.util.DiscoveredWifiPeer
import com.example.footballpredict.util.WifiDirectDevicePeer
import com.example.footballpredict.util.WifiDirectTransferHelper
import kotlinx.coroutines.launch

@Composable
fun WifiTransferScreen(
    onDataReceived: (String) -> Unit
) {
    val context = LocalContext.current
    var serverStatus by remember { mutableStateOf("Listening on port ${WifiDirectTransferHelper.DEFAULT_PORT}...") }
    val localIp = remember { WifiDirectTransferHelper.getLocalIpAddress() }

    LaunchedEffect(Unit) {
        val unregisterNsd = WifiDirectTransferHelper.registerNsdService(context, "Unbeaten-User")
        try {
            WifiDirectTransferHelper.startServer(WifiDirectTransferHelper.DEFAULT_PORT) { rawData ->
                serverStatus = "Received prediction stream successfully!"
                onDataReceived(rawData)
            }
        } finally {
            unregisterNsd()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(20.dp))
        Icon(Icons.Default.Wifi, contentDescription = "Wi-Fi Direct", tint = Color(0xFF38BDF8), modifier = Modifier.size(56.dp))
        Text("Wi-Fi Direct & Local Stream", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Color.White)
        Text("Transfer predictions instantly across devices on the same Wi-Fi Direct group or hotspot.", fontSize = 12.sp, color = Color.Gray, textAlign = TextAlign.Center)

        Spacer(modifier = Modifier.height(10.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Local Receiver Info", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF38BDF8))
                Text("Your IP Address: $localIp:${WifiDirectTransferHelper.DEFAULT_PORT}", fontSize = 13.sp, color = Color.White)
                Text("Status: $serverStatus", fontSize = 11.sp, color = Color(0xFF00C853))
            }
        }
    }
}

@Composable
fun WifiDirectSendPanel(
    payloadJson: String?,
    transferLabel: String = "Prediction Data",
    defaultTargetIp: String = "192.168.49.1",
    onTransferSuccess: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val localIp = remember { WifiDirectTransferHelper.getLocalIpAddress() }
    var targetIp by remember(defaultTargetIp) { mutableStateOf(defaultTargetIp) }
    var isSending by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Enter Admin/Receiver IP or tap a discovered peer below.") }
    var transferSucceeded by remember { mutableStateOf(false) }
    var p2pPeers by remember { mutableStateOf<List<WifiDirectDevicePeer>>(emptyList()) }
    var scanTrigger by remember { mutableStateOf(0) }

    val nsdPeers by WifiDirectTransferHelper.discoverNsdPeers(context).collectAsState(initial = emptyList<DiscoveredWifiPeer>())

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            scanTrigger++
        } else {
            statusText = "Nearby Wi-Fi permission declined — you can still send directly via IP."
        }
    }

    DisposableEffect(scanTrigger) {
        val cleanup = WifiDirectTransferHelper.startWifiDirectDiscovery(
            context = context,
            onPeersUpdated = { p2pPeers = it },
            onGroupOwnerIp = { goIp -> targetIp = goIp },
            onStatus = { statusText = it }
        )
        onDispose { cleanup() }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = Color(0xFF0F172A),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Wi-Fi Direct Transfer • $transferLabel", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF38BDF8))
                Text("Your IP: $localIp", fontSize = 11.sp, color = Color(0xFFCBD5E1))
                Text(
                    statusText,
                    fontSize = 11.sp,
                    color = if (transferSucceeded) Color(0xFF00C853) else Color(0xFF94A3B8)
                )
            }
        }

        OutlinedTextField(
            value = targetIp,
            onValueChange = { targetIp = it },
            label = { Text("Receiver / Admin IP Address") },
            placeholder = { Text("192.168.49.1") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("wifi_target_ip_input"),
            shape = RoundedCornerShape(12.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SuggestionChip(
                onClick = { targetIp = "192.168.49.1" },
                label = { Text("P2P Host (.49.1)", fontSize = 10.sp) }
            )
            OutlinedButton(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !WifiDirectTransferHelper.hasWifiDirectPermission(context)
                    ) {
                        permissionLauncher.launch(Manifest.permission.NEARBY_WIFI_DEVICES)
                    } else {
                        scanTrigger++
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("wifi_scan_peers_button"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Scan Peers", modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Scan Peers", fontSize = 11.sp)
            }
        }

        if (nsdPeers.isNotEmpty() || p2pPeers.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Nearby Discovered Devices:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                nsdPeers.forEach { peer ->
                    Surface(
                        color = Color(0xFF334155),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                targetIp = peer.hostAddress
                                statusText = "Selected ${peer.serviceName} (${peer.hostAddress})"
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${peer.serviceName} (${peer.source})", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(peer.hostAddress, fontSize = 11.sp, color = Color(0xFF38BDF8))
                        }
                    }
                }
                p2pPeers.forEach { p2p ->
                    Surface(
                        color = Color(0xFF334155),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                WifiDirectTransferHelper.connectToWifiDirectPeer(context, p2p.deviceAddress) {
                                    statusText = it
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(p2p.deviceName, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(p2p.statusLabel, fontSize = 10.sp, color = Color(0xFFFFC107))
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                if (payloadJson.isNullOrBlank()) {
                    statusText = "No prediction payload ready to send yet."
                    return@Button
                }
                isSending = true
                transferSucceeded = false
                coroutineScope.launch {
                    val result = WifiDirectTransferHelper.sendDataToIpWithStatus(
                        ip = targetIp,
                        port = WifiDirectTransferHelper.DEFAULT_PORT,
                        jsonData = payloadJson
                    )
                    isSending = false
                    transferSucceeded = result.success
                    statusText = result.message
                    if (result.success) {
                        onTransferSuccess(result.message)
                    }
                }
            },
            enabled = !isSending,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("wifi_send_button"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7), contentColor = Color.White)
        ) {
            if (isSending) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sending...", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            } else {
                Icon(Icons.Default.Send, contentDescription = "Send via Wi-Fi Direct", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Send via Wi-Fi Direct", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun WifiDirectReceiveDialog(
    title: String = "Receive via Wi-Fi Direct",
    subtitle: String = "Keep this open while the sender transmits via Wi-Fi Direct.",
    serviceLabel: String = "Unbeaten-User",
    onDismiss: () -> Unit,
    onDataReceived: (String) -> Unit
) {
    val context = LocalContext.current
    val localIp = remember { WifiDirectTransferHelper.getLocalIpAddress() }
    var serverStatus by remember { mutableStateOf("Listening on $localIp:${WifiDirectTransferHelper.DEFAULT_PORT}...") }
    var receivedOk by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !WifiDirectTransferHelper.hasWifiDirectPermission(context)
        ) {
            permissionLauncher.launch(Manifest.permission.NEARBY_WIFI_DEVICES)
        }
        val unregisterNsd = WifiDirectTransferHelper.registerNsdService(context, serviceLabel)
        val stopP2p = WifiDirectTransferHelper.startWifiDirectDiscovery(
            context = context,
            onPeersUpdated = {},
            onGroupOwnerIp = { goIp ->
                serverStatus = "Wi-Fi Direct ready ($goIp) — Listening on port ${WifiDirectTransferHelper.DEFAULT_PORT}"
            },
            onStatus = {}
        )
        try {
            WifiDirectTransferHelper.startServer(WifiDirectTransferHelper.DEFAULT_PORT) { raw ->
                receivedOk = true
                serverStatus = "Data received successfully!"
                onDataReceived(raw)
            }
        } finally {
            stopP2p()
            unregisterNsd()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Wifi, contentDescription = "Wi-Fi Direct", tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Your Receiver IP Address", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "$localIp:${WifiDirectTransferHelper.DEFAULT_PORT}",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("wifi_receiver_ip_text")
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (receivedOk) {
                                Icon(Icons.Default.CheckCircle, contentDescription = "Received", tint = Color(0xFF00C853), modifier = Modifier.size(16.dp))
                            }
                            Text(
                                text = serverStatus,
                                fontSize = 11.sp,
                                color = if (receivedOk) Color(0xFF00C853) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("wifi_receive_done_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (receivedOk) "Done" else "Close", fontWeight = FontWeight.Bold)
            }
        }
    )
}
