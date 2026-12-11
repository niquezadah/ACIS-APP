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
internal fun CatalogList(
    technicians: Boolean,
    state: CatalogState,
    vm: CatalogViewModel,
    onTechnicians: (() -> Unit)? = null,
    edit: (String) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("Activos") }
    val title = if (technicians) "Técnicos" else "Locales"
    val entries = if (technicians) state.catalog.technicians.map {
        CatalogRow(
            it.id,
            it.name,
            it.email,
            it.active
        )
    }
    else state.catalog.sites.map {
        CatalogRow(
            it.id,
            it.name,
            "${it.client} · ${it.address}",
            it.active
        )
    }
    val visible = entries.filter {
        (filter == "Todos" || it.active) && (it.name + " " + it.detail).contains(
            query,
            true
        )
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 20.dp, bottom = 28.dp)
    ) {
        item {
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }
        if (onTechnicians != null) item {
            OutlinedButton(onClick = onTechnicians, shape = ControlShape) { Text("Administrar técnicos") }
        }
        if (state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (state.readError != null) item { CatalogReadError(state.readError, vm::refresh) }
        item {
            Button(
                onClick = {
                    vm.clearErrors()
                    edit("new")
                },
                enabled = state.loaded && !state.busy && state.readError == null,
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (technicians) "+ Registrar técnico" else "+ Registrar local") }
        }
        item {
            Field("Buscar", query) { query = it }
            Choice(
                "Mostrar",
                listOf("Activos", "Todos"),
                filter
            ) { filter = it }
        }
        if (state.loaded && state.readError == null && visible.isEmpty()) item {
            Text(if (entries.isEmpty()) "Aún no hay registros. Agrega el primero para poder crear órdenes." else "No encontramos registros con esta búsqueda o filtro.")
        }
        items(visible, key = { it.id }) { row ->
            Card(
                onClick = {
                    vm.clearErrors()
                    edit(row.id)
                },
                enabled = !state.busy,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        row.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(row.detail)
                    Text(
                        if (row.active) "Activo · Toca para editar" else "Inactivo · Toca para editar",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

private data class CatalogRow(
    val id: String,
    val name: String,
    val detail: String,
    val active: Boolean
)
