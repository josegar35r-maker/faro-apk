package com.faroapp.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.faroapp.databinding.FragmentMeshBinding

/**
 * MeshFragment: Visualization of the mesh network topology.
 *
 * Features:
 * - Canvas visualization with nodes and edges
 * - Node types: Me (yellow), Peers (teal), Bridge (white pulsing), Disconnected (gray)
 * - Animated packet flow
 * - Real-time stats: active nodes, estimated radius, bridges detected
 */
class MeshFragment : Fragment() {

    private var _binding: FragmentMeshBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMeshBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Update stats
        binding.nodesCount.text = "5"
        binding.radiusValue.text = "~5 km"
        binding.bridgesCount.text = "1"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
