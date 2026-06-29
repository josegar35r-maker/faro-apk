package com.faroapp.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.faroapp.FaroApp
import com.faroapp.R
import com.faroapp.battery.BatteryManager
import com.faroapp.bridge.BridgeDetector
import com.faroapp.bridge.SyncUploader
import com.faroapp.db.FaroDatabase
import com.faroapp.db.PersonRecord
import com.faroapp.mesh.BleTransport
import com.faroapp.mesh.MeshManagerImpl
import com.faroapp.mesh.PacketRouter
import com.faroapp.mesh.WifiDirectTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch

class FaroMeshService : LifecycleService() {
    companion object {
        private const val TAG = "FaroMeshService"
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "faro_mesh_channel"
    }

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var meshManager: MeshManagerImpl? = null
    private var packetRouter: PacketRouter? = null
    private var bridgeDetector: BridgeDetector? = null
    private var syncUploader: SyncUploader? = null
    private var batteryManager: BatteryManager? = null

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Service created")
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        Log.d(TAG, "Service started")

        try {
            initializeComponents()
            startForeground(NOTIFICATION_ID, createNotification())
            startPacketRouting()
            Log.d(TAG, "All components initialized successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Error starting service: ${e.message}", e)
            stopSelf()
        }

        return START_STICKY
    }

    private fun initializeComponents() {
        val context = this

        // Transports forward raw packets into meshManager (captured via field reference)
        val bleTransport = BleTransport(context, serviceScope) { packet ->
            serviceScope.launch { meshManager?.onPacketReceived(packet) }
        }
        bleTransport.initialize()

        val wifiDirectTransport = WifiDirectTransport(context, serviceScope) { packet ->
            serviceScope.launch { meshManager?.onPacketReceived(packet) }
        }
        wifiDirectTransport.initialize()

        meshManager = MeshManagerImpl(serviceScope, bleTransport, wifiDirectTransport)

        // Expose meshManager to UI so ReportFragment/SosFragment can emit packets
        (application as? FaroApp)?.meshManager = meshManager

        packetRouter = PacketRouter(
            scope = serviceScope,
            meshManager = meshManager!!,
            bleTransport = bleTransport,
            wifiDirectTransport = wifiDirectTransport
        )
        packetRouter!!.start()

        bridgeDetector = BridgeDetector(context)

        val database = FaroDatabase.getInstance(context)
        syncUploader = SyncUploader(database.personDao(), bridgeDetector!!, lifecycleScope)

        batteryManager = BatteryManager(context, bleTransport)
        batteryManager!!.start()
    }

    private fun startPacketRouting() {
        val database = FaroDatabase.getInstance(this)
        val personDao = database.personDao()

        serviceScope.launch {
            packetRouter!!.verifiedPackets.collect { faroPacket ->
                try {
                    val record = PersonRecord(
                        hash = faroPacket.hash.toHexString(),
                        type = faroPacket.type.name,
                        name = faroPacket.name,
                        zone = faroPacket.zone,
                        note = faroPacket.note,
                        timestamp = faroPacket.timestamp,
                        publicKey = faroPacket.publicKey.toHexString(),
                        hopCount = (15 - faroPacket.ttl).coerceAtLeast(0),
                        synced = false
                    )
                    personDao.insert(record)
                    Log.d(TAG, "Inserted person record: ${record.name} from ${record.zone}")
                } catch (e: Exception) {
                    Log.w(TAG, "Error inserting packet to DB: ${e.message}")
                }
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Faro Mesh Network",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Faro mesh networking service"
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Faro Network Active")
            .setContentText("Sharing location with local mesh...")
            .setSmallIcon(R.drawable.ic_home)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        Log.d(TAG, "Service destroyed")
        batteryManager?.stop()
        try {
            serviceScope.coroutineContext.cancelChildren()
        } catch (e: Exception) {
            Log.w(TAG, "Error shutting down service scope: ${e.message}")
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent): IBinder? = null

    private fun ByteArray.toHexString(): String {
        return this.joinToString("") { "%02x".format(it) }
    }
}
