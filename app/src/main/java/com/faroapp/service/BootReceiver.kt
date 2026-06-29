package com.faroapp.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log

/**
 * BootReceiver: Starts FaroMeshService when device boots.
 *
 * Triggered by: BOOT_COMPLETED system broadcast
 * Action: Starts FaroMeshService via Context.startForegroundService()
 */
class BootReceiver : BroadcastReceiver() {
    companion object {
        private const val TAG = "BootReceiver"
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED && context != null) {
            Log.d(TAG, "Boot completed, starting FaroMeshService")
            try {
                val serviceIntent = Intent(context, FaroMeshService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
                Log.d(TAG, "FaroMeshService started successfully")
            } catch (e: Exception) {
                Log.e(TAG, "Error starting FaroMeshService: ${e.message}", e)
            }
        }
    }
}
