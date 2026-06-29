package com.faroapp.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.faroapp.databinding.FragmentHomeBinding
import com.faroapp.db.PersonRecord
import com.faroapp.mesh.MeshManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * HomeFragment: Main dashboard showing beacon animation, peer stats, and activity timeline.
 *
 * Features:
 * - Animated beacon (3 expanding/fading rings)
 * - Real-time peer count and reachable persons count
 * - Last sync timestamp to bridge
 * - Recent activity timeline (Flow-based updates)
 */
class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    // Injected dependencies (stubs for now)
    private var meshManager: MeshManager? = null
    private var recentActivityFlow: Flow<List<PersonRecord>> = flowOf()

    private val activityAdapter by lazy { ActivityTimelineAdapter() }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Setup RecyclerView for activity timeline
        binding.activityRecycler.apply {
            layoutManager = LinearLayoutManager(context)
            adapter = activityAdapter
        }

        // Beacon view is clickable for immediate emission
        binding.beaconView.setOnClickListener {
            // TODO: emit current packet
        }

        // Observe mesh stats
        observeStats()

        // Observe activity timeline
        observeActivity()
    }

    private fun observeStats() {
        viewLifecycleOwner.lifecycleScope.launch {
            // Update peer count
            meshManager?.let {
                binding.peersCountValue.text = it.getPeerCount().toString()
                binding.reachableCountValue.text = it.getReachableCount().toString()
            }

            // Update last sync (placeholder)
            val now = System.currentTimeMillis()
            val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
            binding.lastSyncValue.text = sdf.format(Date(now))
        }
    }

    private fun observeActivity() {
        viewLifecycleOwner.lifecycleScope.launch {
            recentActivityFlow.collect { records ->
                activityAdapter.submitList(records)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    // Dependency injection (called by integrator)
    fun setMeshManager(manager: MeshManager) {
        meshManager = manager
    }

    fun setActivityFlow(flow: Flow<List<PersonRecord>>) {
        recentActivityFlow = flow
    }
}
