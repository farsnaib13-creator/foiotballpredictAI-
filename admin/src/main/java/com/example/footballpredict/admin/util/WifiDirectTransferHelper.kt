package com.example.footballpredict.admin.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pDeviceList
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

data class TransferResult(
    val success: Boolean,
    val message: String
)

data class DiscoveredWifiPeer(
    val serviceName: String,
    val hostAddress: String,
    val port: Int,
    val source: String
)

data class WifiDirectDevicePeer(
    val deviceName: String,
    val deviceAddress: String,
    val statusLabel: String,
    val isGroupOwner: Boolean = false
)

object WifiDirectTransferHelper {

    const val DEFAULT_PORT = 8888
    const val SERVICE_TYPE = "_unbeaten._tcp."

    fun getLocalIpAddress(): String {
        return try {
            val candidates = mutableListOf<Pair<Int, String>>()
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces != null && interfaces.hasMoreElements()) {
                val intf = interfaces.nextElement()
                if (!intf.isUp || intf.isLoopback) continue
                val name = intf.name.lowercase()
                val addrs = intf.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val host = addr.hostAddress ?: continue
                        val priority = when {
                            name.contains("p2p") || host.startsWith("192.168.49.") -> 0
                            name.contains("wlan") || name.contains("ap") -> 1
                            else -> 2
                        }
                        candidates.add(priority to host)
                    }
                }
            }
            candidates.minByOrNull { it.first }?.second ?: "192.168.49.1"
        } catch (e: Exception) {
            e.printStackTrace()
            "192.168.49.1"
        }
    }

    suspend fun startServer(
        port: Int = DEFAULT_PORT,
        isAccepting: () -> Boolean = { true },
        onServerStarted: (Int) -> Unit = {},
        onDataReceived: (String) -> Unit
    ) {
        coroutineScope {
            val serverSocket = try {
                withContext(Dispatchers.IO) {
                    ServerSocket().apply {
                        reuseAddress = true
                        bind(InetSocketAddress(port))
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                return@coroutineScope
            }

            onServerStarted(serverSocket.localPort)
            val watcher = launch {
                try {
                    awaitCancellation()
                } finally {
                    runCatching { serverSocket.close() }
                }
            }

            try {
                withContext(Dispatchers.IO) {
                    while (isActive && !serverSocket.isClosed) {
                        val socket = try {
                            serverSocket.accept()
                        } catch (e: Exception) {
                            if (!isActive || serverSocket.isClosed) break
                            throw e
                        }
                        try {
                            socket.soTimeout = 10000
                            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                            val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                            val line = reader.readLine()
                            if (!line.isNullOrBlank()) {
                                if (isAccepting()) {
                                    onDataReceived(line)
                                    writer.write("SUCCESS\n")
                                } else {
                                    writer.write("LOCKED\n")
                                }
                                writer.flush()
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        } finally {
                            runCatching { socket.close() }
                        }
                    }
                }
            } catch (e: Exception) {
                if (isActive) {
                    e.printStackTrace()
                }
            } finally {
                watcher.cancel()
                runCatching { serverSocket.close() }
            }
        }
    }

    suspend fun sendDataToIp(ip: String, port: Int = DEFAULT_PORT, jsonData: String): Boolean {
        return sendDataToIpWithStatus(ip, port, jsonData).success
    }

    suspend fun sendDataToIpWithStatus(
        ip: String,
        port: Int = DEFAULT_PORT,
        jsonData: String
    ): TransferResult {
        val cleanIp = ip.trim()
        if (cleanIp.isEmpty()) {
            return TransferResult(false, "Please enter a valid receiver IP address.")
        }
        return withContext(Dispatchers.IO) {
            var socket: Socket? = null
            try {
                socket = Socket()
                socket.connect(InetSocketAddress(cleanIp, port), 5000)
                socket.soTimeout = 5000

                val singleLinePayload = jsonData.replace("\r", "").replace("\n", "")
                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                writer.write(singleLinePayload)
                writer.write("\n")
                writer.flush()

                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val response = runCatching { reader.readLine() }.getOrNull()
                when (response?.trim()) {
                    "LOCKED" -> TransferResult(false, "Receiver has locked incoming transfers.")
                    "SUCCESS", null -> TransferResult(true, "Sent via Wi-Fi Direct to $cleanIp:$port")
                    else -> TransferResult(true, "Transfer delivered ($response)")
                }
            } catch (e: Exception) {
                e.printStackTrace()
                TransferResult(false, "Connection failed to $cleanIp:$port — ${e.localizedMessage ?: "unreachable"}")
            } finally {
                runCatching { socket?.close() }
            }
        }
    }

    fun registerNsdService(
        context: Context,
        serviceName: String,
        port: Int = DEFAULT_PORT
    ): () -> Unit {
        val nsdManager = runCatching {
            context.getSystemService(Context.NSD_SERVICE) as? NsdManager
        }.getOrNull() ?: return {}

        val serviceInfo = NsdServiceInfo().apply {
            this.serviceName = serviceName
            this.serviceType = SERVICE_TYPE
            this.port = port
        }

        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {}
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
        }

        runCatching {
            nsdManager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        }

        return {
            runCatching { nsdManager.unregisterService(listener) }
        }
    }

    fun discoverNsdPeers(context: Context): Flow<List<DiscoveredWifiPeer>> = callbackFlow {
        val nsdManager = runCatching {
            context.getSystemService(Context.NSD_SERVICE) as? NsdManager
        }.getOrNull()

        if (nsdManager == null) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }

        val peers = linkedMapOf<String, DiscoveredWifiPeer>()

        val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                trySend(peers.values.toList())
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}

            override fun onServiceFound(service: NsdServiceInfo) {
                if (!service.serviceType.contains("_unbeaten")) return
                runCatching {
                    @Suppress("DEPRECATION")
                    nsdManager.resolveService(service, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                        override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                            @Suppress("DEPRECATION")
                            val host = serviceInfo.host?.hostAddress ?: return
                            val peer = DiscoveredWifiPeer(
                                serviceName = serviceInfo.serviceName,
                                hostAddress = host,
                                port = serviceInfo.port,
                                source = "Wi-Fi NSD"
                            )
                            peers[serviceInfo.serviceName] = peer
                            trySend(peers.values.toList())
                        }
                    })
                }
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                peers.remove(service.serviceName)
                trySend(peers.values.toList())
            }
        }

        runCatching {
            nsdManager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
        }.onFailure {
            trySend(emptyList())
        }

        awaitClose {
            runCatching { nsdManager.stopServiceDiscovery(discoveryListener) }
        }
    }

    fun hasWifiDirectPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_WIFI_STATE) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun startWifiDirectDiscovery(
        context: Context,
        onPeersUpdated: (List<WifiDirectDevicePeer>) -> Unit,
        onGroupOwnerIp: (String) -> Unit,
        onStatus: (String) -> Unit
    ): () -> Unit {
        val manager = runCatching {
            context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
        }.getOrNull()
        val channel = manager?.let { runCatching { it.initialize(context, Looper.getMainLooper(), null) }.getOrNull() }

        if (manager == null || channel == null) {
            onStatus("Wi-Fi Direct hardware unavailable; use NSD or enter IP directly.")
            return {}
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                        if (hasWifiDirectPermission(context)) {
                            runCatching {
                                manager.requestPeers(channel) { peerList: WifiP2pDeviceList? ->
                                    val devices = peerList?.deviceList?.map { dev ->
                                        WifiDirectDevicePeer(
                                            deviceName = dev.deviceName.ifBlank { dev.deviceAddress },
                                            deviceAddress = dev.deviceAddress,
                                            statusLabel = p2pStatusLabel(dev.status),
                                            isGroupOwner = dev.isGroupOwner
                                        )
                                    } ?: emptyList()
                                    onPeersUpdated(devices)
                                }
                            }
                        }
                    }
                    WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                        runCatching {
                            manager.requestConnectionInfo(channel) { info ->
                                val host = info?.groupOwnerAddress?.hostAddress
                                if (!host.isNullOrBlank()) {
                                    onGroupOwnerIp(host)
                                    onStatus(
                                        if (info.isGroupOwner) "Wi-Fi Direct Group Owner ($host)"
                                        else "Connected to Wi-Fi Direct Host ($host)"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        }

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(receiver, filter)
            }
        }

        if (hasWifiDirectPermission(context)) {
            runCatching {
                manager.discoverPeers(channel, object : WifiP2pManager.ActionListener {
                    override fun onSuccess() {
                        onStatus("Scanning Wi-Fi Direct peers & local network...")
                    }
                    override fun onFailure(reason: Int) {
                        onStatus("Wi-Fi Direct P2P scan code $reason — local IP / hotspot transfer ready.")
                    }
                })
            }
        } else {
            onStatus("Grant Nearby Wi-Fi Devices permission for P2P scan, or use local IP directly.")
        }

        return {
            runCatching { context.unregisterReceiver(receiver) }
            runCatching { manager.stopPeerDiscovery(channel, null) }
        }
    }

    @SuppressLint("MissingPermission")
    fun connectToWifiDirectPeer(
        context: Context,
        deviceAddress: String,
        onStatus: (String) -> Unit
    ) {
        val manager = runCatching {
            context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
        }.getOrNull()
        val channel = manager?.let { runCatching { it.initialize(context, Looper.getMainLooper(), null) }.getOrNull() }
        if (manager == null || channel == null || !hasWifiDirectPermission(context)) {
            onStatus("Unable to initiate Wi-Fi Direct pairing on this device.")
            return
        }
        val config = WifiP2pConfig().apply {
            this.deviceAddress = deviceAddress
        }
        runCatching {
            manager.connect(channel, config, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    onStatus("Wi-Fi Direct pairing requested...")
                }
                override fun onFailure(reason: Int) {
                    onStatus("Wi-Fi Direct connect failed ($reason). Try direct IP on same Wi-Fi/Hotspot.")
                }
            })
        }
    }

    private fun p2pStatusLabel(status: Int): String = when (status) {
        WifiP2pDevice.CONNECTED -> "Connected"
        WifiP2pDevice.INVITED -> "Invited"
        WifiP2pDevice.FAILED -> "Failed"
        WifiP2pDevice.AVAILABLE -> "Available"
        WifiP2pDevice.UNAVAILABLE -> "Unavailable"
        else -> "Nearby"
    }
}
