package cl.acis.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cl.acis.app.model.*
import cl.acis.app.viewmodel.*
import cl.acis.app.ui.components.Choice
import cl.acis.app.ui.components.ControlShape
import cl.acis.app.ui.components.Field
import cl.acis.app.ui.components.Page

import cl.acis.app.ui.components.CatalogReadError

@Composable
internal fun CatalogForm(
    technicians: Boolean,
    id: String,
    state: CatalogState,
    vm: CatalogViewModel,
    done: () -> Unit
) {
    val technician = state.catalog.technicians.find { it.id == id }
    val site = state.catalog.sites.find { it.id == id }
    if (id != "new" && (if (technicians) technician == null else site == null)) {
        Text("Registro no disponible", Modifier.padding(20.dp))
        return
    }
    var name by rememberSaveable(
        id,
        technicians
    ) { mutableStateOf(if (technicians) technician?.name.orEmpty() else site?.name.orEmpty()) }
    var email by rememberSaveable(id, technicians) { mutableStateOf(technician?.email.orEmpty()) }
    var address by rememberSaveable(id, technicians) { mutableStateOf(site?.address.orEmpty()) }
    var client by rememberSaveable(id, technicians) { mutableStateOf(site?.client.orEmpty()) }
    var active by rememberSaveable(
        id,
        technicians
    ) { mutableStateOf(if (technicians) technician?.active ?: true else site?.active ?: true) }
    val title = if (technicians) "técnico" else "local"
    Page(
        if (id == "new") "Registrar $title" else "Editar $title",
        "Los registros inactivos conservan su historial y no aparecen en nuevas órdenes."
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Field(
                if (technicians) "Nombre del técnico" else "Nombre del local",
                name,
                state.errors["name"],
                enabled = !state.busy
            ) { name = it }
            if (technicians) Field(
                "Correo electrónico",
                email,
                state.errors["email"],
                enabled = !state.busy
            ) { email = it }
            else {
                Field(
                    "Cliente o empresa",
                    client,
                    state.errors["client"],
                    enabled = !state.busy
                ) { client = it }
                Field(
                    "Dirección",
                    address,
                    state.errors["address"],
                    enabled = !state.busy
                ) { address = it }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Registro activo")
                    Text(
                        "Disponible para nuevas órdenes",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(
                    checked = active, onCheckedChange = { active = it }, enabled = !state.busy,
                    modifier = Modifier.semantics { contentDescription = "Registro activo" })
            }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Button(
                shape = ControlShape,
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val recordId = if (id == "new") "" else id
                    if (technicians) vm.saveTechnician(
                        Technician(recordId, name, email, active),
                        done
                    )
                    else vm.saveSite(Site(recordId, name, address, client, active), done)
                }) { Text("Guardar registro") }
        }
    }
}
