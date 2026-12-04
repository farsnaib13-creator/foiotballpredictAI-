package com.example.footballpredict.admin.util

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun AdminWifiDirectSendDialog(
    title: String,
    subtitle: String,
    payloadJson: String,
    onDismiss: () -> Unit,
    onSentSuccess: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val localIp = remember { WifiDirectTransferHelper.getLocalIpAddress() }
    var targetIp by remember { mutableStateOf("192.168.49.1") }
    var isSending by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Tap a discovered participant device or enter their Receiver IP.") }
    var sendSuccess by remember { mutableStateOf(false) }
    var p2pPeers by remember { mutableStateOf<List<WifiDirectDevicePeer>>(emptyList()) }
    var scanTrigger by remember { mutableStateOf(0) }

    val nsdPeers by WifiDirectTransferHelper.discoverNsdPeers(context).collectAsState(initial = emptyList())

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) scanTrigger++
        else statusText = "Nearby Wi-Fi permission declined — direct IP transfer still works."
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Wifi, contentDescription = "Wi-Fi Direct", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Admin IP: $localIp", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(
                            statusText,
                            fontSize = 11.sp,
                            color = if (sendSuccess) Color(0xFF00C853) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = targetIp,
                    onValueChange = { targetIp = it },
                    label = { Text("Participant Receiver IP") },
                    placeholder = { Text("192.168.49.x") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_wifi_target_ip_input"),
                    shape = RoundedCornerShape(12.dp)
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
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_wifi_scan_peers_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Scan Peers", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan Nearby Devices (Wi-Fi Direct / NSD)", fontSize = 11.sp)
                }

                if (nsdPeers.isNotEmpty() || p2pPeers.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Discovered Devices:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        nsdPeers.forEach { peer ->
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(8.dp),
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
                                    Text(peer.serviceName, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text(peer.hostAddress, fontSize = 11.sp)
                                }
                            }
                        }
                        p2pPeers.forEach { p2p ->
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(8.dp),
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
                                    Text(p2p.deviceName, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text(p2p.statusLabel, fontSize = 10.sp)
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
                    isSending = true
                    sendSuccess = false
                    coroutineScope.launch {
                        val res = WifiDirectTransferHelper.sendDataToIpWithStatus(
                            ip = targetIp,
                            port = WifiDirectTransferHelper.DEFAULT_PORT,
                            jsonData = payloadJson
                        )
                        isSending = false
                        sendSuccess = res.success
                        statusText = res.message
                        if (res.success) {
                            onSentSuccess(res.message)
                        }
                    }
                },
                enabled = !isSending,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("admin_wifi_send_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (isSending) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sending...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Default.Send, contentDescription = "Send via Wi-Fi Direct", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Send via Wi-Fi Direct", fontWeight = FontWeight.Bold)
                }
            }
        }
    )
}
