package com.faroapp.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.faroapp.databinding.ActivityOnboardingBinding

/**
 * OnboardingActivity: First-launch setup for user alias and zone.
 *
 * Shown only on first launch. Captures:
 * - User alias/nickname (max 20 bytes)
 * - Home zone/barrio (max 20 bytes)
 * - Displays 3 key benefits
 *
 * After completion, launches MainActivity and marks onboarding as done.
 */
class OnboardingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOnboardingBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.startButton.setOnClickListener {
            handleStart()
        }
    }

    private fun handleStart() {
        val alias = binding.aliasInput.text.toString().trim()
        val zone = binding.zoneInput.text.toString().trim()

        if (alias.isEmpty() || zone.isEmpty()) {
            // Show error
            return
        }

        // Save to SharedPreferences
        val prefs = getSharedPreferences("faro_prefs", Context.MODE_PRIVATE)
        prefs.edit().apply {
            putString("user_alias", alias)
            putString("user_zone", zone)
            putBoolean("onboarding_done", true)
        }.apply()

        // Launch MainActivity
        val intent = Intent(this, MainActivity::class.java)
        startActivity(intent)
        finish()
    }

    companion object {
        fun shouldShowOnboarding(context: Context): Boolean {
            val prefs = context.getSharedPreferences("faro_prefs", Context.MODE_PRIVATE)
            return !prefs.getBoolean("onboarding_done", false)
        }
    }
}
