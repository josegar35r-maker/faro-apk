package com.faroapp.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.faroapp.R
import com.faroapp.databinding.FragmentReportBinding
import com.faroapp.protocol.FaroPacket
import com.faroapp.protocol.PacketType
import com.faroapp.mesh.MeshManager
import com.faroapp.crypto.FaroKeyStoreImpl
import com.faroapp.crypto.PacketSerializer
import com.faroapp.crypto.PacketSigner
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * ReportFragment: Allows user to emit their status via Faro mesh.
 *
 * Features:
 * - 4 status type chips: A SALVO, HERIDO, ATRAPADO, BUSQUEDA
 * - Name field (pre-filled with user's alias)
 * - Zone field (pre-filled with last known zone)
 * - Note field (optional, max 20 bytes)
 * - Emit button → creates FaroPacket → confirmation dialog
 */
class ReportFragment : Fragment() {

    private var _binding: FragmentReportBinding? = null
    private val binding get() = _binding!!

    // Injected dependencies
    private var meshManager: MeshManager? = null
    private var userAlias: String = "Usuario"
    private var lastZone: String = "Desconocida"
    private var keyStore: FaroKeyStoreImpl? = null

    private var selectedStatus: PacketType? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReportBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        if (keyStore == null) {
            keyStore = FaroKeyStoreImpl(requireContext())
        }

        // Get meshManager from the application singleton (set by FaroMeshService on startup)
        if (meshManager == null) {
            meshManager = (requireContext().applicationContext as? com.faroapp.FaroApp)?.meshManager
        }

        // Pre-fill fields
        binding.nameInput.setText(userAlias)
        binding.zoneInput.setText(lastZone)

        // Setup status chips
        binding.chipSafe.setOnClickListener {
            selectedStatus = PacketType.A_SALVO
            updateChipSelection()
        }
        binding.chipInjured.setOnClickListener {
            selectedStatus = PacketType.HERIDO
            updateChipSelection()
        }
        binding.chipTrapped.setOnClickListener {
            selectedStatus = PacketType.ATRAPADO
            updateChipSelection()
        }
        binding.chipSearch.setOnClickListener {
            selectedStatus = PacketType.BUSQUEDA
            updateChipSelection()
        }

        // Setup emit button
        binding.emitButton.setOnClickListener {
            handleEmit()
        }
    }

    private fun updateChipSelection() {
        binding.chipSafe.isChecked = selectedStatus == PacketType.A_SALVO
        binding.chipInjured.isChecked = selectedStatus == PacketType.HERIDO
        binding.chipTrapped.isChecked = selectedStatus == PacketType.ATRAPADO
        binding.chipSearch.isChecked = selectedStatus == PacketType.BUSQUEDA
    }

    private fun handleEmit() {
        if (selectedStatus == null) {
            Toast.makeText(context, "Por favor selecciona un estado", Toast.LENGTH_SHORT).show()
            return
        }

        val name = binding.nameInput.text.toString().trim()
        val zone = binding.zoneInput.text.toString().trim()

        if (name.isEmpty() || zone.isEmpty()) {
            Toast.makeText(context, "Nombre y zona son requeridos", Toast.LENGTH_SHORT).show()
            return
        }

        val note = binding.noteInput.text.toString().trim()

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                // Get public key from keystore
                val publicKey = keyStore?.getPublicKey() ?: ByteArray(32)

                // Create the FaroPacket with placeholder signature and hash
                val packet = FaroPacket(
                    type = selectedStatus!!,
                    timestamp = System.currentTimeMillis(),
                    ttl = 15,
                    name = name,
                    zone = zone,
                    note = note,
                    publicKey = publicKey,
                    signature = ByteArray(64),
                    hash = ByteArray(32)
                )

                // Serialize the packet to 200 bytes (this creates the structure we'll sign)
                val serializedPacket = PacketSerializer.serialize(packet)

                // Sign the first 104 bytes
                val payloadToSign = serializedPacket.sliceArray(0 until 104)
                val signature = keyStore?.sign(payloadToSign) ?: ByteArray(64)

                // Calculate hash of first 104 bytes
                val hash = MessageDigest.getInstance("SHA-256").digest(payloadToSign)

                // Update the signature and hash in the serialized packet
                signature.copyInto(serializedPacket, 104)
                hash.copyInto(serializedPacket, 168)

                // Emit to mesh network
                val manager = meshManager
                    ?: (requireContext().applicationContext as? com.faroapp.FaroApp)?.meshManager
                if (manager == null) {
                    Toast.makeText(context, "Red no iniciada aún, intenta en un momento", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                manager.emit(serializedPacket)

                showConfirmation()
            } catch (e: Exception) {
                Toast.makeText(context, "Error al emitir: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showConfirmation() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.confirmation_title))
            .setMessage(getString(R.string.confirmation_message))
            .setPositiveButton("OK") { dialog, _ ->
                dialog.dismiss()
                // Clear form
                binding.nameInput.setText("")
                binding.zoneInput.setText("")
                binding.noteInput.setText("")
                selectedStatus = null
                updateChipSelection()
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    // Dependency injection
    fun setMeshManager(manager: MeshManager) {
        meshManager = manager
    }

    fun setUserAlias(alias: String) {
        userAlias = alias
    }

    fun setLastZone(zone: String) {
        lastZone = zone
    }
}
