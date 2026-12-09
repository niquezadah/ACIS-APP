package cl.acis.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cl.acis.app.ui.components.ReportButton
import cl.acis.app.model.Stage
import cl.acis.app.model.ordersByPriority
import cl.acis.app.viewmodel.OrderListViewModel
import cl.acis.app.viewmodel.OrderListState
import cl.acis.app.ui.components.Choice
import cl.acis.app.ui.components.ControlShape
import cl.acis.app.ui.components.Field

@Composable
internal fun OrderList(
    s: OrderListState,
    vm: OrderListViewModel,
    syncStatus: String,
    resolution: @Composable () -> Unit,
    account: () -> Unit,
    onOpen: (Long) -> Unit,
    onNew: () -> Unit,
    onCatalog: (String) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("Todas") }
    val visible = ordersByPriority(s.orders).filter {
        (filter == "Todas" || if (filter == "Cerradas") it.stage == Stage.CLOSED else it.stage != Stage.CLOSED) && (it.site + it.equipment + it.technician + it.id).contains(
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
                "Órdenes de trabajo",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        s.role,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(syncStatus, style = MaterialTheme.typography.bodySmall)
                    resolution()
                    TextButton(onClick = account) { Text(if (s.role == "Administrador") "Administrar cuentas" else "Mi cuenta") }
                }
            }
        }
        item {
            if (s.completeOrderList) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "${s.orders.count { it.stage != Stage.CLOSED }} pendientes",
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${s.orders.count { it.stage == Stage.CLOSED }} cerradas",
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else Text(if (s.busy) "Leyendo órdenes…" else "${s.orders.size} órdenes disponibles · listado incompleto")
        }
        if (s.orderReadError != null || s.unreadableOrderIds.isNotEmpty()) item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Column(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    s.orderReadError?.let { Text(it) }
                    if (s.unreadableOrderIds.isNotEmpty()) {
                        Text("No se pudieron interpretar ${s.unreadableOrderIds.size} órdenes. Sus registros permanecen guardados en este teléfono.")
                        Text(
                            "Órdenes afectadas: " + s.unreadableOrderIds.take(10)
                                .joinToString { "OT " + it.toString().padStart(4, '0') } +
                                    if (s.unreadableOrderIds.size > 10) "…" else ""
                        )
                    }
                    TextButton(shape = ControlShape, onClick = vm::retry, enabled = !s.busy) {
                        Text(
                            "Reintentar lectura"
                        )
                    }
                }
            }
        }
        if (s.role == "Jefatura") item { ReportButton(s.orders) }
        if (s.role == "Jefatura") item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { onCatalog("technicians") },
                    shape = ControlShape,
                    modifier = Modifier.weight(1f)
                ) { Text("Técnicos") }
                OutlinedButton(
                    onClick = { onCatalog("sites") },
                    shape = ControlShape,
                    modifier = Modifier.weight(1f)
                ) { Text("Locales") }
            }
        }
        item {
            if (s.role == "Jefatura") Button(
                shape = ControlShape,
                onClick = onNew,
                modifier = Modifier.fillMaxWidth()
            ) { Text("+ Crear orden") }
        }
        item {
            Field("Buscar órdenes", query, onChange = { query = it })
            Choice(
                "Mostrar",
                listOf("Todas", "Pendientes", "Cerradas"),
                filter
            ) { filter = it }
        }
        if (visible.isEmpty() && s.completeOrderList) item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        if (s.emptyDatabase) "Comencemos con la primera visita" else "No encontramos órdenes",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(if (s.emptyDatabase) "En el perfil Jefatura puedes crear una orden para un local y asignar un técnico." else "Prueba otra búsqueda o cambia el filtro.")
                    TextButton(
                        shape = ControlShape,
                        onClick = vm::retry,
                        enabled = !s.busy
                    ) { Text("Actualizar") }
                }
            }
        }
        items(visible, key = { it.id }) { o ->
            Card(
                onClick = { onOpen(o.id) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "OT · ${o.id.toString().padStart(4, '0')}",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Badge(o.stage.label)
                    }
                    Text(
                        o.site,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(o.equipment)
                    Text(
                        o.address,
                        style = MaterialTheme.typography.bodySmall
                    )
                    HorizontalDivider()
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            o.priority,
                            color = priorityColor(o.priority),
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text("· ${o.technician}", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun Badge(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text,
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun priorityColor(priority: String): Color {
    val colors = MaterialTheme.colorScheme
    return when (priority) {
        "Alta" -> colors.primary
        "Urgente" -> colors.error
        else -> colors.tertiary
    }
}
