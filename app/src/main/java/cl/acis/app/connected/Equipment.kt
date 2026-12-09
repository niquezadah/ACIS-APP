package cl.acis.app.connected

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import cl.acis.app.data.remote.Equipment
import cl.acis.app.data.remote.FieldApi
import cl.acis.app.ui.*
import kotlinx.coroutines.*
import java.util.UUID
import java.text.DateFormat
import java.util.Date
import cl.acis.app.ui.components.Field

@Composable
fun EquipmentPicker(api: FieldApi, site: String?, name: String, error: String?, enabled: Boolean, choose: (String, String) -> Unit) {
    if (site == null) {
        Text("Selecciona el local para ver sus equipos.")
        return
    }
    key(site) {
        SiteEquipmentPicker(api, site, name, error, enabled, choose)
    }
}

@Composable
private fun SiteEquipmentPicker(api: FieldApi, site: String, name: String, error: String?, enabled: Boolean, choose: (String, String) -> Unit) {
    var rows by remember { mutableStateOf(emptyList<Equipment>()) }
    var editing by remember { mutableStateOf(false) }
    var label by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val currentChoose by rememberUpdatedState(choose)
    LaunchedEffect(reload) {
        loading = true
        loadError = null
        try {
            rows = api.equipment(site)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadError = problem(e)
        } finally {
            loading = false
        }
    }

    val active = rows.filter { it.active }
    val selected = active.firstOrNull { it.name == name }
    CatalogSelector(
        label = "Equipo",
        selectedId = selected?.id ?: name.takeIf { it.isNotBlank() && (loading || loadError != null) },
        selectedName = name,
        entries = active.map { it.id to it.name },
        error = error,
        enabled = enabled && !saving,
        placeholder = "Selecciona o registra un equipo",
        actionLabel = "Registrar equipo del local",
        onAction = { editing = true }
    ) { id ->
        active.firstOrNull { it.id == id }?.let { currentChoose(site, it.name) }
        editing = false
    }
    if (selected != null) {
        val lastService = if (selected.lastService > 0)
            DateFormat.getDateInstance().format(Date(selected.lastService)) else "Sin registrar"
        Text("${selected.location} · Última mantención: $lastService")
    }
    if (loading) {
        Text("Cargando equipos del local…", style = MaterialTheme.typography.bodySmall)
    } else if (active.isEmpty() && loadError == null && !editing) {
        Text("Abre Equipo para registrar el primero.", style = MaterialTheme.typography.bodySmall)
    }
    loadError?.let {
        Text(it, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = { reload++ }, enabled = enabled && !saving) { Text("Reintentar carga de equipos") }
    }
    if (editing) {
        Field("Identificación del equipo", label, enabled = enabled && !saving) { label = it; saveError = null }
        Field("Dónde está instalado", location, enabled = enabled && !saving) { location = it; saveError = null }
        saveError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = enabled && !saving && label.isNotBlank() && location.isNotBlank(), onClick = {
                saving = true
                saveError = null
                scope.launch {
                    try {
                        val equipment = Equipment(UUID.randomUUID().toString(), site, label.trim(), location.trim(), true, 0)
                        api.saveEquipment(equipment.id, equipment)
                        rows = rows + equipment
                        currentChoose(site, equipment.name)
                        editing = false
                        label = ""
                        location = ""
                        reload++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        saveError = problem(e)
                    } finally {
                        saving = false
                    }
                }
            }) { Text(if (saving) "Guardando…" else "Guardar equipo") }
            TextButton(onClick = { editing = false }, enabled = !saving) { Text("Cancelar") }
        }
    }
}
