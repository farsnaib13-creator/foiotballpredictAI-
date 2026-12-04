package com.example.footballpredict.admin.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

object WifiDirectTransferHelper {

    fun getLocalIpAddress(): String {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val intf = interfaces.nextElement()
                val addrs = intf.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (!addr.isLoopbackAddress && addr is java.net.Inet4Address) {
                        return addr.hostAddress ?: "192.168.1.100"
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return "192.168.1.100"
    }

    suspend fun startServer(port: Int = 8888, onDataReceived: (String) -> Unit) {
        withContext(Dispatchers.IO) {
            try {
                val serverSocket = ServerSocket(port)
                while (true) {
                    val socket = serverSocket.accept()
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                    val line = reader.readLine()
                    if (line != null) {
                        onDataReceived(line)
                        val writer = PrintWriter(socket.getOutputStream(), true)
                        writer.println("SUCCESS")
                    }
                    socket.close()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    suspend fun sendDataToIp(ip: String, port: Int = 8888, jsonData: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val socket = Socket(ip, port)
                val writer = PrintWriter(socket.getOutputStream(), true)
                writer.println(jsonData)
                socket.close()
                true
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
        }
    }
}
