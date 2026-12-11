package cl.acis.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import cl.acis.app.model.Order
import cl.acis.app.model.Stage
import cl.acis.app.model.ordersByPriority
import cl.acis.app.viewmodel.OrderListViewModel
import cl.acis.app.viewmodel.OrderListState
import cl.acis.app.ui.components.ControlShape
import cl.acis.app.ui.components.Field
import cl.acis.app.ui.components.OrderPanel

@Composable
internal fun OrderList(
    s: OrderListState,
    vm: OrderListViewModel,
    syncStatus: String,
    resolution: @Composable () -> Unit,
    onOpen: (Long) -> Unit,
    onNew: () -> Unit,
    history: Boolean = false
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("Todas") }
    val technician = s.role == "Técnico"
    val manager = s.role == "Jefatura"
    val title = when {
        history -> "Historial de visitas"
        technician -> "Agenda de visitas"
        s.role == "Cliente" -> "Órdenes de mi local"
        else -> "Órdenes de trabajo"
    }
    val scope = ordersByPriority(s.orders).filter {
        !technician || (it.stage == Stage.DONE || it.stage == Stage.CLOSED) == history
    }
    val filters = when {
        history -> listOf("Todas", "En revisión", "Cerradas")
        technician -> listOf("Todas", "En atención", "Por iniciar")
        manager || s.role == "Administrador" -> listOf("Todas", "Abiertas", "Por aprobar", "Cerradas")
        else -> listOf("Todas", "En curso", "Por confirmar", "Cerradas")
    }
    val visible = scope.filter { order ->
        matchesFilter(order, filter) &&
            "${order.site} ${order.equipment} ${order.technician} OT ${order.id.toString().padStart(4, '0')}"
                .contains(query.trim(), ignoreCase = true)
    }
    val featured = if (technician && !history && query.isBlank()) {
        visible.firstOrNull { it.correctionReason != null }
            ?: visible.firstOrNull { it.stage == Stage.ACTIVE }
            ?: visible.minByOrNull { it.scheduled }
    } else null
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
        if (manager) item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(shape = ControlShape, onClick = onNew) { Text("Nueva orden") }
                ReportButton(s.orders)
            }
        }
        item {
            Text(syncStatus, style = MaterialTheme.typography.bodySmall)
            resolution()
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
        item {
            Field("Buscar órdenes", query, onChange = { query = it })
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                filters.forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = { filter = option },
                        label = { Text("$option · ${scope.count { matchesFilter(it, option) }}") },
                        shape = ControlShape
                    )
                }
            }
        }
        if (featured != null) item {
            OrderPanel(highlighted = true) {
                Text(
                    when {
                        featured.correctionReason != null -> "Corrección pendiente"
                        featured.stage == Stage.ACTIVE -> "Visita en curso"
                        else -> "Próxima visita"
                    },
                    style = MaterialTheme.typography.titleSmall
                )
                OrderSummary(featured)
                Button(shape = ControlShape, onClick = { onOpen(featured.id) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (featured.stage == Stage.ACTIVE) "Continuar visita" else "Ver orden")
                }
            }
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
                        "Sin órdenes en esta vista",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (query.isNotBlank() || filter != "Todas") Text("Prueba otra búsqueda o cambia el filtro.")
                    TextButton(
                        shape = ControlShape,
                        onClick = vm::retry,
                        enabled = !s.busy
                    ) { Text("Actualizar") }
                }
            }
        }
        items(visible.filterNot { it.id == featured?.id }, key = { it.id }) { o ->
            OutlinedCard(
                onClick = { onOpen(o.id) },
                colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OrderSummary(o)
                }
            }
        }
    }
}

@Composable
private fun OrderSummary(order: Order) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("OT ${order.id.toString().padStart(4, '0')}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        OrderBadge(order)
    }
    Text(order.site, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    Text("${order.equipment} · ${order.scheduled}", style = MaterialTheme.typography.bodyMedium)
    Text(order.address, style = MaterialTheme.typography.bodySmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(order.priority, color = priorityColor(order.priority), style = MaterialTheme.typography.labelLarge)
        Text(order.technician, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun OrderBadge(order: Order) {
    val colors = MaterialTheme.colorScheme
    val (container, textColor) = when {
        order.correctionReason != null -> colors.errorContainer to colors.onErrorContainer
        order.stage == Stage.ACTIVE -> colors.primaryContainer to colors.onPrimaryContainer
        else -> colors.secondaryContainer to colors.onSecondaryContainer
    }
    Surface(
        color = container,
        contentColor = textColor,
        shape = ControlShape
    ) {
        Text(
            order.statusLabel,
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium
        )
    }
}

private fun matchesFilter(order: Order, filter: String): Boolean = when (filter) {
    "Cerradas" -> order.stage == Stage.CLOSED
    "Por aprobar" -> order.stage == Stage.DONE && order.customerConfirmed
    "Abiertas", "En curso" -> order.stage != Stage.CLOSED
    "En atención" -> order.stage == Stage.ACTIVE
    "Por iniciar" -> order.stage == Stage.ASSIGNED || order.stage == Stage.ACCEPTED
    "Por confirmar" -> order.stage == Stage.DONE && !order.customerConfirmed
    "En revisión" -> order.stage == Stage.DONE
    else -> true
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
