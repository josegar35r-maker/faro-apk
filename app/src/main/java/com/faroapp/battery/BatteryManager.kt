package com.faroapp.battery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.BatteryManager as OsBatteryManager
import android.util.Log
import com.faroapp.mesh.BleTransport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * BatteryManager: Monitors device battery level and triggers SOS mode.
 *
 * Behavior:
 * - setSosMode(true) when battery < 15% (critical)
 * - setSosMode(false) when battery > 30% (recovery)
 *
 * Operates continuously once started.
 */
class BatteryManager(
    private val context: Context,
    private val bleTransport: BleTransport
) {
    companion object {
        private const val TAG = "BatteryManager"
        private const val CRITICAL_THRESHOLD = 15
        private const val RECOVERY_THRESHOLD = 30
    }

    private val _batteryLevel = MutableStateFlow(100)
    val batteryLevel: StateFlow<Int> = _batteryLevel.asStateFlow()

    private val _sosActive = MutableStateFlow(false)
    val sosActive: StateFlow<Boolean> = _sosActive.asStateFlow()

    private var isSosActive = false
    // FAULT FIX M5: Track if receiver is registered to avoid double-unregister crash
    private var isReceiverRegistered = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                val level = intent?.getIntExtra(OsBatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = intent?.getIntExtra(OsBatteryManager.EXTRA_SCALE, 100) ?: 100

                val batteryPercent = if (level >= 0) (level * 100) / scale else 100
                _batteryLevel.value = batteryPercent

                updateSosMode(batteryPercent)
            }
        }
    }

    /**
     * Start monitoring battery level
     * FAULT FIX M5: Track registration to avoid double-register issues
     */
    fun start() {
        if (isReceiverRegistered) {
            Log.d(TAG, "Battery receiver already registered")
            return
        }

        Log.d(TAG, "Starting battery monitoring")
        try {
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(batteryReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(batteryReceiver, filter)
            }
            isReceiverRegistered = true
            Log.d(TAG, "Battery receiver registered")
        } catch (e: Exception) {
            Log.w(TAG, "Error registering battery receiver: ${e.message}")
        }
    }

    /**
     * Stop monitoring battery level
     * FAULT FIX M5: Check registration before unregistering
     */
    fun stop() {
        if (!isReceiverRegistered) {
            Log.d(TAG, "Battery receiver not registered")
            return
        }

        Log.d(TAG, "Stopping battery monitoring")
        try {
            context.unregisterReceiver(batteryReceiver)
            isReceiverRegistered = false
            setSosMode(false)
            Log.d(TAG, "Battery receiver unregistered")
        } catch (e: Exception) {
            Log.w(TAG, "Error unregistering battery receiver: ${e.message}")
            // Even on error, mark as unregistered to avoid retry
            isReceiverRegistered = false
        }
    }

    /**
     * Update SOS mode based on battery level
     *
     * Hysteresis thresholds:
     * - Activate SOS when battery < 15%
     * - Deactivate SOS when battery > 30%
     */
    private fun updateSosMode(level: Int) {
        val shouldActivate = level < CRITICAL_THRESHOLD
        val shouldDeactivate = level > RECOVERY_THRESHOLD

        if (shouldActivate && !isSosActive) {
            Log.w(TAG, "Battery critical ($level%), activating SOS mode")
            setSosMode(true)
        } else if (shouldDeactivate && isSosActive) {
            Log.d(TAG, "Battery recovered ($level%), deactivating SOS mode")
            setSosMode(false)
        }
    }

    /**
     * Set SOS mode on/off
     *
     * SOS mode (active=true):
     * - BLE advertising interval: 15 seconds (power-saving)
     * - WiFi-Direct: disabled (power-saving)
     *
     * Normal mode (active=false):
     * - BLE advertising interval: 1 second
     * - WiFi-Direct: enabled
     */
    private fun setSosMode(active: Boolean) {
        if (active == isSosActive) return

        try {
            isSosActive = active
            _sosActive.value = active
            bleTransport.setSosMode(active)
            Log.d(TAG, "SOS mode set to: $active")
        } catch (e: Exception) {
            Log.w(TAG, "Error setting SOS mode: ${e.message}")
        }
    }

    /**
     * Get current battery level percentage
     */
    fun getCurrentLevel(): Int = _batteryLevel.value

    /**
     * Check if SOS mode is currently active
     */
    fun isSosActive(): Boolean = isSosActive
}
