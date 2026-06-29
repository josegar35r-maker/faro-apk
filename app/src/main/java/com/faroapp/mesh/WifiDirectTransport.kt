package com.faroapp.mesh

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList

class WifiDirectTransport(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onPacketReceived: (ByteArray) -> Unit
) {
    companion object {
        private const val TAG = "WifiDirectTransport"
        private const val PORT = 40404
        private const val PACKET_SIZE = 200
        private const val CONNECTION_TIMEOUT_MS = 5000
        private const val DISCOVERY_INTERVAL_MS = 5000L
    }

    private val wifiP2pManager: WifiP2pManager? =
        context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var p2pChannel: WifiP2pManager.Channel? = null
    private val connectedPeers = CopyOnWriteArrayList<String>()
    private var discoveryRunning = false
    private var serverRunning = false
    private var receiverRegistered = false
    private var p2pEnabled = false

    // ── BroadcastReceiver for WiFi-Direct events ─────────────────────────────

    private val p2pReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                    p2pEnabled = state == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                    Log.d(TAG, "WiFi-Direct state: enabled=$p2pEnabled")
                }

                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    val ch = p2pChannel ?: return
                    try {
                        wifiP2pManager?.requestPeers(ch) { peerList ->
                            Log.d(TAG, "P2P peers available: ${peerList.deviceList.size}")
                            peerList.deviceList.forEach { device ->
                                connectToPeer(device.deviceAddress)
                            }
                        }
                    } catch (e: SecurityException) {
                        Log.w(TAG, "requestPeers permission denied")
                    }
                }

                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    val ch = p2pChannel ?: return
                    // Use requestConnectionInfo instead of the deprecated NetworkInfo parcelable
                    wifiP2pManager?.requestConnectionInfo(ch) { info ->
                        if (info?.groupFormed == true) {
                            if (!info.isGroupOwner) {
                                // We're a client — GO IP is known and we can send packets to it
                                val goIp = info.groupOwnerAddress?.hostAddress
                                if (goIp != null && !connectedPeers.contains(goIp)) {
                                    connectedPeers.add(goIp)
                                    Log.d(TAG, "P2P group formed — group owner at $goIp")
                                }
                            } else {
                                Log.d(TAG, "P2P group formed — we are the group owner")
                                // Client IPs are learned from incoming TCP connections in handleClient()
                            }
                        } else {
                            connectedPeers.clear()
                            Log.d(TAG, "P2P not connected — peer list cleared")
                        }
                    }
                }
            }
        }
    }

    // ── Public API ────────────────────────────────────────────────────────────

    fun initialize() {
        if (wifiP2pManager == null) {
            Log.w(TAG, "WiFi-Direct not available on this device")
            return
        }

        p2pChannel = wifiP2pManager.initialize(context, Looper.getMainLooper(), null)
        if (p2pChannel == null) {
            Log.w(TAG, "Failed to initialize WiFi-Direct channel")
            return
        }

        registerReceiver()
        startServer()
        startDiscovery()
    }

    fun broadcastPacket(packet: ByteArray) {
        if (connectedPeers.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            for (peerAddress in connectedPeers) {
                try {
                    sendPacketToPeer(peerAddress, packet)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to send to $peerAddress: ${e.message}")
                }
            }
        }
    }

    fun shutdown() {
        discoveryRunning = false
        serverRunning = false
        unregisterReceiver()
    }

    // ── Private: BroadcastReceiver lifecycle ──────────────────────────────────

    private fun registerReceiver() {
        if (receiverRegistered) return
        val intentFilter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(p2pReceiver, intentFilter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(p2pReceiver, intentFilter)
            }
            receiverRegistered = true
            Log.d(TAG, "P2P BroadcastReceiver registered")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register P2P receiver: ${e.message}")
        }
    }

    private fun unregisterReceiver() {
        if (!receiverRegistered) return
        try {
            context.unregisterReceiver(p2pReceiver)
            receiverRegistered = false
            Log.d(TAG, "P2P BroadcastReceiver unregistered")
        } catch (e: Exception) {
            Log.w(TAG, "Error unregistering P2P receiver: ${e.message}")
        }
    }

    // ── Private: peer connection ──────────────────────────────────────────────

    private fun connectToPeer(deviceAddress: String) {
        val ch = p2pChannel ?: return
        val config = WifiP2pConfig().apply { this.deviceAddress = deviceAddress }
        mainHandler.post {
            try {
                wifiP2pManager?.connect(ch, config, object : WifiP2pManager.ActionListener {
                    override fun onSuccess() {
                        Log.d(TAG, "P2P connect initiated to $deviceAddress")
                    }
                    override fun onFailure(reason: Int) {
                        Log.w(TAG, "P2P connect failed to $deviceAddress: reason=$reason")
                    }
                })
            } catch (e: SecurityException) {
                Log.w(TAG, "P2P connect permission denied")
            }
        }
    }

    // ── Private: TCP server (receives packets from peers) ─────────────────────

    private fun startServer() {
        serverRunning = true
        scope.launch(Dispatchers.IO) {
            var serverSocket: ServerSocket? = null
            try {
                serverSocket = ServerSocket(PORT)
                serverSocket.soTimeout = 1000
                Log.d(TAG, "WiFi-Direct server listening on port $PORT")

                while (serverRunning) {
                    try {
                        val socket = serverSocket.accept()
                        socket.soTimeout = CONNECTION_TIMEOUT_MS
                        scope.launch(Dispatchers.IO) { handleClient(socket) }
                    } catch (e: SocketTimeoutException) {
                        if (!serverRunning) break
                    } catch (e: Exception) {
                        if (serverRunning) Log.w(TAG, "Accept error: ${e.message}")
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "WiFi-Direct server error: ${e.message}")
            } finally {
                try { serverSocket?.close() } catch (e: Exception) {}
            }
        }
    }

    private suspend fun handleClient(socket: Socket) {
        // Learn the client's IP so the GO can send packets back to them
        val clientIp = (socket.remoteSocketAddress as? InetSocketAddress)?.address?.hostAddress
        if (clientIp != null && !connectedPeers.contains(clientIp)) {
            connectedPeers.add(clientIp)
            Log.d(TAG, "P2P client connected from $clientIp")
        }

        var input: DataInputStream? = null
        try {
            input = DataInputStream(socket.inputStream)
            while (serverRunning) {
                try {
                    val length = input.readInt()
                    if (length != PACKET_SIZE) {
                        Log.w(TAG, "Invalid packet length: $length")
                        break
                    }
                    val packet = ByteArray(PACKET_SIZE)
                    input.readFully(packet)
                    onPacketReceived(packet)
                } catch (e: SocketTimeoutException) {
                    break
                } catch (e: java.io.EOFException) {
                    break
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error handling client $clientIp: ${e.message}")
        } finally {
            try { input?.close() } catch (e: Exception) {}
            try { socket.close() } catch (e: Exception) {}
        }
    }

    // ── Private: TCP client (sends packets to known peers) ────────────────────

    suspend fun sendPacketToPeer(peerAddress: String, packet: ByteArray) {
        withContext(Dispatchers.IO) {
            if (packet.size != PACKET_SIZE) return@withContext
            try {
                val socket = Socket()
                socket.soTimeout = CONNECTION_TIMEOUT_MS
                try {
                    socket.connect(InetSocketAddress(peerAddress, PORT), CONNECTION_TIMEOUT_MS)
                } catch (e: SocketTimeoutException) {
                    socket.close(); return@withContext
                }
                val output = DataOutputStream(socket.outputStream)
                val lenBuf = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN)
                lenBuf.putInt(PACKET_SIZE)
                output.write(lenBuf.array())
                output.write(packet)
                output.flush()
                socket.close()
                Log.d(TAG, "Packet sent to $peerAddress")
            } catch (e: Exception) {
                Log.w(TAG, "Error sending packet to $peerAddress: ${e.message}")
            }
        }
    }

    // ── Private: peer discovery loop ─────────────────────────────────────────

    private fun startDiscovery() {
        val ch = p2pChannel ?: return
        discoveryRunning = true
        scope.launch(Dispatchers.IO) {
            while (discoveryRunning) {
                try {
                    withContext(Dispatchers.Main) {
                        try {
                            wifiP2pManager?.discoverPeers(ch, object : WifiP2pManager.ActionListener {
                                override fun onSuccess() {
                                    Log.d(TAG, "P2P discovery initiated")
                                }
                                override fun onFailure(reason: Int) {
                                    Log.w(TAG, "P2P discovery failed: reason=$reason")
                                }
                            })
                        } catch (e: SecurityException) {
                            Log.w(TAG, "WiFi-Direct permissions not granted")
                        }
                    }
                    delay(DISCOVERY_INTERVAL_MS)
                } catch (e: Exception) {
                    Log.w(TAG, "Discovery loop error: ${e.message}")
                }
            }
        }
    }

    fun updatePeerList(peers: List<String>) {
        connectedPeers.clear()
        connectedPeers.addAll(peers)
    }
}
