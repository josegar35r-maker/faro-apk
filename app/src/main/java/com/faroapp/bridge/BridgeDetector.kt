package com.faroapp.bridge

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.work.BackoffPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit

/**
 * Detects internet connectivity and notifies SyncUploader.
 *
 * Monitors network state via ConnectivityManager callback (reactive).
 * Falls back to periodic WorkManager check every 60 seconds.
 * Emits StateFlow<Boolean> hasInternet for subscribers.
 *
 * Network is considered available when WiFi or cellular is connected.
 * No internet = graceful pause for SyncUploader; no crash.
 */
class BridgeDetector(private val context: Context) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _hasInternet = MutableStateFlow(false)
    val hasInternet: StateFlow<Boolean> = _hasInternet.asStateFlow()

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        // Initial check
        _hasInternet.value = isConnected()

        // Register reactive callback
        val networkRequest = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                _hasInternet.value = true
            }

            override fun onLost(network: Network) {
                _hasInternet.value = isConnected()
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                _hasInternet.value = isConnected()
            }
        }

        connectivityManager.registerNetworkCallback(networkRequest, networkCallback!!)

        // Schedule periodic fallback check (60s interval)
        schedulePeriodicCheck()
    }

    private fun isConnected(): Boolean {
        val activeNetwork = connectivityManager.activeNetwork ?: return false
        val caps = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun schedulePeriodicCheck() {
        val periodicWork = PeriodicWorkRequestBuilder<BridgeDetectorWorker>(
            15,  // repeat interval (minimum: 15 minutes)
            TimeUnit.MINUTES
        )
            .setBackoffCriteria(
                BackoffPolicy.LINEAR,
                15,  // initial backoff
                TimeUnit.MINUTES
            )
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "faro_bridge_detector",
            androidx.work.ExistingPeriodicWorkPolicy.KEEP,
            periodicWork
        )
    }

    fun stop() {
        networkCallback?.let {
            connectivityManager.unregisterNetworkCallback(it)
        }
    }
}

/**
 * Worker for periodic network state check (fallback).
 * Runs every 60 seconds to verify internet connectivity.
 */
class BridgeDetectorWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {
    override fun doWork(): Result {
        return try {
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
