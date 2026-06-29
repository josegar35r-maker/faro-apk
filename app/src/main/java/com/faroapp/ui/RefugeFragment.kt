package com.faroapp.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.faroapp.databinding.FragmentRefugeBinding

data class Refuge(
    val name: String,
    val zone: String,
    val distance: Double,
    val capacity: Int,
    val type: String // "refuge", "hospital", "water"
)

/**
 * RefugeFragment: Offline map and refuge listings.
 *
 * Features:
 * - Offline map visualization (Caracas, La Guaira, Yaracuy zones)
 * - Refuge list with distance and capacity
 * - Color-coded markers: Refugios (teal), Hospitales (red), Agua (amber)
 * - Current position marker (white)
 */
class RefugeFragment : Fragment() {

    private var _binding: FragmentRefugeBinding? = null
    private val binding get() = _binding!!

    private val refugeAdapter by lazy { RefugeAdapter() }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRefugeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Setup RecyclerView
        binding.refugeRecycler.apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            adapter = refugeAdapter
        }

        // Load mock refuges
        val refuges = listOf(
            Refuge("Refugio Metropolitano", "Caracas", 2.5, 150, "refuge"),
            Refuge("Hospital Clínico", "Caracas", 3.2, 0, "hospital"),
            Refuge("Centro de Agua", "La Guaira", 8.5, 0, "water"),
            Refuge("Refugio Yaracuy", "Yaracuy", 12.0, 200, "refuge")
        )

        refugeAdapter.submitList(refuges)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
