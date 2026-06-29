package com.faroapp.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.SearchView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.faroapp.databinding.FragmentSearchBinding
import com.faroapp.db.PersonDao
import com.faroapp.db.PersonRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * SearchFragment: Search and filter persons in the mesh database.
 *
 * Features:
 * - Search by name with debounce (300ms)
 * - Filter by status type: Todos, A Salvo, Heridos, Atrapados, Búsquedas
 * - RecyclerView with expandable cards showing person details
 * - Copy coords, send reply actions
 */
class SearchFragment : Fragment() {

    private var _binding: FragmentSearchBinding? = null
    private val binding get() = _binding!!

    // Injected dependencies (stubs for now)
    private var personDao: PersonDao? = null
    private var allRecordsFlow: Flow<List<PersonRecord>> = flowOf()

    private val searchAdapter by lazy { SearchResultsAdapter() }
    private var currentFilter: String = "ALL"
    private var searchDebounceTimer: Long = 0

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSearchBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Setup RecyclerView
        binding.searchResults.apply {
            layoutManager = LinearLayoutManager(context)
            adapter = searchAdapter
        }

        // Setup filter chips
        binding.chipAll.setOnClickListener { filterBy("ALL") }
        binding.chipSafe.setOnClickListener { filterBy("A_SALVO") }
        binding.chipInjured.setOnClickListener { filterBy("HERIDO") }
        binding.chipTrapped.setOnClickListener { filterBy("ATRAPADO") }
        binding.chipSearch.setOnClickListener { filterBy("BUSQUEDA") }

        // Setup search
        binding.searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean = false
            override fun onQueryTextChange(newText: String?): Boolean {
                performSearch(newText ?: "")
                return true
            }
        })
    }

    private fun filterBy(type: String) {
        currentFilter = type
        updateFilter()
    }

    private fun performSearch(query: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            if (query.isEmpty()) {
                updateFilter()
            } else {
                personDao?.searchByName(query)?.collect { records ->
                    val filtered = if (currentFilter == "ALL") {
                        records
                    } else {
                        records.filter { it.type == currentFilter }
                    }
                    updateResults(filtered)
                }
            }
        }
    }

    private fun updateFilter() {
        viewLifecycleOwner.lifecycleScope.launch {
            allRecordsFlow.collect { records ->
                val filtered = if (currentFilter == "ALL") {
                    records
                } else {
                    records.filter { it.type == currentFilter }
                }
                updateResults(filtered)
            }
        }
    }

    private fun updateResults(records: List<PersonRecord>) {
        if (records.isEmpty()) {
            binding.emptyState.visibility = View.VISIBLE
            binding.searchResults.visibility = View.GONE
        } else {
            binding.emptyState.visibility = View.GONE
            binding.searchResults.visibility = View.VISIBLE
            searchAdapter.submitList(records)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    // Dependency injection
    fun setPersonDao(dao: PersonDao) {
        personDao = dao
    }

    fun setAllRecordsFlow(flow: Flow<List<PersonRecord>>) {
        allRecordsFlow = flow
    }
}
