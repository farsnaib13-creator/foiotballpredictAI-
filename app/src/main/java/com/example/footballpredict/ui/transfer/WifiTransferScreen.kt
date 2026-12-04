package com.example.footballpredict.ui.transfer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.footballpredict.util.WifiDirectTransferHelper
import kotlinx.coroutines.launch

@Composable
fun WifiTransferScreen(
    onDataReceived: (String) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var targetIp by remember { mutableStateOf("192.168.1.200") }
    var serverStatus by remember { mutableStateOf("Listening on port 8888...") }
    val localIp = remember { WifiDirectTransferHelper.getLocalIpAddress() }

    LaunchedEffect(Unit) {
        coroutineScope.launch {
            WifiDirectTransferHelper.startServer(8888) { rawData ->
                serverStatus = "Received prediction stream successfully!"
                onDataReceived(rawData)
            }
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
        Icon(Icons.Default.Wifi, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(56.dp))
        Text("Wi-Fi Direct & Local Stream", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Color.White)
        Text("Transfer predictions instantly across devices on the same local network.", fontSize = 12.sp, color = Color.Gray, textAlign = TextAlign.Center)

        Spacer(modifier = Modifier.height(10.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("📡 Local Receiver Info", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF38BDF8))
                Text("Your IP Address: $localIp", fontSize = 13.sp, color = Color.White)
                Text("Status: $serverStatus", fontSize = 11.sp, color = Color(0xFF00C853))
            }
        }
    }
}
