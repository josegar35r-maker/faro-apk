package com.faroapp.ui

import android.os.BatteryManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.faroapp.databinding.FragmentSosBinding

/**
 * SosFragment: Battery-optimized SOS beacon mode.
 *
 * Features:
 * - Large red pulsing beacon (SosBeaconView)
 * - Battery percentage and status bar
 * - Technical information: emits every 90s, 200 bytes, Ed25519 signed
 * - Graceful handling of low battery scenarios
 */
class SosFragment : Fragment() {

    private var _binding: FragmentSosBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSosBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Update battery info
        updateBatteryInfo()

        // Setup technical info
        binding.techInfoText.text = buildTechInfo()
    }

    private fun updateBatteryInfo() {
        val context = requireContext()
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager

        if (batteryManager != null) {
            val percentage = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            val maxCharge = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER)

            val batteryPercent = if (maxCharge > 0) {
                (percentage.toLong() * 100 / maxCharge).toInt()
            } else {
                0
            }

            binding.batteryProgress.progress = batteryPercent
            binding.batteryPercent.text = "$batteryPercent%"
        } else {
            // Fallback: use BroadcastReceiver
            val intentFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val batteryStatus = context.registerReceiver(null, intentFilter)

            if (batteryStatus != null) {
                val level = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                val percentage = (level * 100 / scale.toFloat()).toInt()

                binding.batteryProgress.progress = percentage
                binding.batteryPercent.text = "$percentage%"
            }
        }
    }

    private fun buildTechInfo(): String {
        return buildString {
            append("Baliza SOS\n")
            append("━━━━━━━━━━━\n")
            append("Intervalo: 90s\n")
            append("Tamaño: 200 bytes\n")
            append("Firma: Ed25519\n")
            append("Transporte: BLE + WiFi-Direct\n")
            append("Cifrado: Sin dependencias\n")
            append("TTL: 15 saltos\n")
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
