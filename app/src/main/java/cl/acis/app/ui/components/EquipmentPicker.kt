package cl.acis.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.acis.app.viewmodel.EquipmentState
import cl.acis.app.viewmodel.EquipmentViewModel
import java.text.DateFormat
import java.util.Date

@Composable
internal fun EquipmentPicker(
    vm: EquipmentViewModel,
    site: String?,
    name: String,
    error: String?,
    enabled: Boolean,
    choose: (String, String) -> Unit
) {
    val loaded by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(site) { vm.selectSite(site) }
    if (site == null) {
        Text("Selecciona el local para ver sus equipos.")
        return
    }

    val state = loaded.takeIf { it.siteId == site } ?: EquipmentState()
    val active = state.active
    val selected = active.firstOrNull { it.name == name }
    val ready = enabled && state.siteId == site && !state.saving
    CatalogSelector(
        label = "Equipo",
        selectedId = selected?.id ?: name.takeIf { it.isNotBlank() && (state.loading || state.loadError != null) },
        selectedName = name,
        entries = active.map { it.id to it.name },
        error = error,
        enabled = ready,
        placeholder = "Selecciona o registra un equipo",
        actionLabel = "Registrar equipo del local",
        onAction = vm::openForm
    ) { id -> vm.choose(site, id, choose) }
    if (selected != null) {
        val lastService = if (selected.lastService > 0)
            DateFormat.getDateInstance().format(Date(selected.lastService)) else "Sin registrar"
        Text("${selected.location} · Última mantención: $lastService")
    }
    if (state.loading) {
        Text("Cargando equipos del local…", style = MaterialTheme.typography.bodySmall)
    } else if (active.isEmpty() && state.loadError == null && !state.editing) {
        Text("Abre Equipo para registrar el primero.", style = MaterialTheme.typography.bodySmall)
    }
    state.loadError?.let {
        Text(it, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = vm::refresh, enabled = ready) { Text("Reintentar carga de equipos") }
    }
    if (state.editing) {
        Field("Identificación del equipo", state.name, enabled = ready, onChange = vm::setName)
        Field("Dónde está instalado", state.location, enabled = ready, onChange = vm::setLocation)
        state.saveError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = ready && state.canSave, onClick = { vm.save(site, choose) }) {
                Text(if (state.saving) "Guardando…" else "Guardar equipo")
            }
            TextButton(onClick = vm::closeForm, enabled = !state.saving) { Text("Cancelar") }
        }
    }
}
