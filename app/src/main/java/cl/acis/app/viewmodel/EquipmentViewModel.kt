package cl.acis.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.acis.app.data.remote.Equipment
import cl.acis.app.data.remote.connectionMessage
import cl.acis.app.repository.EquipmentRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class EquipmentState(
    val siteId: String? = null,
    val rows: List<Equipment> = emptyList(),
    val editing: Boolean = false,
    val name: String = "",
    val location: String = "",
    val saving: Boolean = false,
    val loading: Boolean = true,
    val loadError: String? = null,
    val saveError: String? = null
) {
    val active get() = rows.filter { it.active }
    val canSave get() = !saving && name.isNotBlank() && location.isNotBlank()
}

internal class EquipmentViewModel(private val repository: EquipmentRepository) : ViewModel() {
    private val mutable = MutableStateFlow(EquipmentState())
    val state = mutable.asStateFlow()
    private var readJob: Job? = null
    private var saveJob: Job? = null

    fun selectSite(siteId: String?) {
        if (siteId == state.value.siteId) return
        readJob?.cancel()
        saveJob?.cancel()
        mutable.value = EquipmentState(siteId = siteId)
        refresh()
    }

    fun refresh() {
        val siteId = state.value.siteId ?: return
        readJob?.cancel()
        mutable.update { it.copy(loading = true, loadError = null) }
        readJob = viewModelScope.launch {
            try {
                val rows = repository.read(siteId)
                mutable.update { it.copy(rows = rows, loading = false) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                mutable.update { it.copy(loadError = connectionMessage(error), loading = false) }
            }
        }
    }

    fun openForm() = mutable.update { it.copy(editing = true) }
    fun closeForm() = mutable.update { it.copy(editing = false) }
    fun setName(name: String) = mutable.update { it.copy(name = name, saveError = null) }
    fun setLocation(location: String) = mutable.update { it.copy(location = location, saveError = null) }

    fun choose(siteId: String, id: String, onSelected: (String, String) -> Unit) {
        val current = state.value
        if (current.siteId != siteId || current.saving) return
        current.active.firstOrNull { it.id == id }?.let { onSelected(siteId, it.name) }
        closeForm()
    }

    fun save(siteId: String, onSelected: (String, String) -> Unit) {
        val input = state.value
        if (input.siteId != siteId || !input.canSave) return
        mutable.update { it.copy(saving = true, saveError = null) }
        saveJob = viewModelScope.launch {
            try {
                val equipment = repository.create(siteId, input.name.trim(), input.location.trim())
                readJob?.cancel()
                mutable.update {
                    it.copy(
                        rows = it.rows.filterNot { row -> row.id == equipment.id } + equipment,
                        editing = false,
                        name = "",
                        location = "",
                        saving = false
                    )
                }
                onSelected(siteId, equipment.name)
                refresh()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                mutable.update { it.copy(saveError = connectionMessage(error), saving = false) }
            }
        }
    }
}
