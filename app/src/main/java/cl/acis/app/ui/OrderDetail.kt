package cl.acis.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cl.acis.app.R
import cl.acis.app.model.Order
import cl.acis.app.model.Stage
import cl.acis.app.model.serviceDeadline
import cl.acis.app.viewmodel.OrderDetailViewModel
import cl.acis.app.viewmodel.ForecastViewModel
import cl.acis.app.viewmodel.OrderHistoryViewModel
import cl.acis.app.viewmodel.OrderListState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import cl.acis.app.ui.components.ActionIcon
import cl.acis.app.ui.components.ControlShape
import cl.acis.app.ui.components.CoordinateInfo
import cl.acis.app.ui.components.Info
import cl.acis.app.ui.components.OrderHistory
import cl.acis.app.ui.components.Page
import cl.acis.app.ui.components.Photos
import cl.acis.app.ui.components.WeatherNotice

internal enum class DetailAction { EDIT, VISIT, CONFIRM }

@Composable
internal fun OrderDetail(
    o: Order,
    s: OrderListState,
    vm: OrderDetailViewModel,
    history: OrderHistoryViewModel,
    forecast: ForecastViewModel,
    onDeleted: () -> Unit,
    open: (DetailAction) -> Unit
) {
    var confirmDelete by rememberSaveable(o.id) { mutableStateOf(false) }
    if (confirmDelete && s.role == "Jefatura") AlertDialog(
        shape = RoundedCornerShape(12.dp),
        onDismissRequest = { if (!s.busy) confirmDelete = false },
        icon = {
            Icon(
                androidx.compose.ui.res.painterResource(R.drawable.ic_delete_order),
                null,
                modifier = Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text("¿Eliminar esta orden?") },
        text = { Text("OT ${o.id} · ${o.site}\nSe eliminarán la orden y sus fotografías del servidor. Esta acción no se puede deshacer.") },
        confirmButton = {
            TextButton(
                enabled = !s.busy,
                onClick = { vm.deleteOrder(o.id, onDeleted) },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) { Text("Eliminar orden") }
        },
        dismissButton = {
            TextButton(enabled = !s.busy, onClick = { confirmDelete = false }) {
                Text(
                    "Cancelar"
                )
            }
        }
    )
    Page("OT ${o.id.toString().padStart(4, '0')}", o.site) {
        OrderTimeline(o.stage)
        OrderHistory(history, o.id, o.serverRevision)
        Info("Visita programada", o.scheduled)
        if (o.created > 0) Info("Plazo de atención", serviceDeadline(o, System.currentTimeMillis()))
        if (s.role == "Técnico" || s.role == "Jefatura") WeatherNotice(o, forecast)
        Info("Equipo", o.equipment)
        Info("Dirección", o.address)
        Info(
            "Asignación",
            "${o.technician} · ${o.priority} · ${o.type}"
        )
        Info("Motivo", o.problem)
        HorizontalDivider()
        Info("Llegada", time(o.arrival))
        Info("Salida", time(o.departure))
        if (o.departure > 0) Info(
            "Tiempo de atención",
            "${(o.departure - o.arrival) / 60000} minutos"
        )
        if (o.location.isNotBlank()) CoordinateInfo("Ubicación registrada", o.location)
        if (o.diagnosis.isNotBlank()) Info("Diagnóstico", o.diagnosis)
        if (o.work.isNotBlank()) Info("Trabajo realizado", o.work)
        if (o.materials.isNotBlank()) Info("Materiales", o.materials)
        Photos(o.evidencePhotos)
        if (o.customer.isNotBlank()) {
            Info("Conformidad registrada por", o.customer)
            Info("Observaciones", o.feedback)
        }
        if (s.role == "Técnico") when (o.stage) {
            Stage.ASSIGNED -> Button(
                shape = ControlShape,
                onClick = { vm.advance(o, Stage.ACCEPTED) },
                enabled = !s.busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Aceptar orden") }

            Stage.ACCEPTED -> Button(
                shape = ControlShape,
                onClick = { vm.advance(o, Stage.ACTIVE) },
                enabled = !s.busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Registrar llegada e iniciar") }

            Stage.ACTIVE -> Button(
                shape = ControlShape,
                onClick = { open(DetailAction.VISIT) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Registrar intervención") }

            else -> Unit
        }
        if (s.role == "Jefatura" && o.stage == Stage.ASSIGNED) OutlinedButton(
            onClick = { open(DetailAction.EDIT) },
            shape = ControlShape
        ) { Text("Editar o reagendar orden") }
        if (s.role == "Jefatura") Button(
            shape = ControlShape,
            enabled = !s.busy,
            onClick = { confirmDelete = true },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer
            )
        ) {
            ActionIcon(R.drawable.ic_delete_order)
            Text("Eliminar orden")
        }
        if (o.stage == Stage.DONE) {
            if (o.customerConfirmed) {
                Text("Pendiente de aprobación de Jefatura")
                if (s.role == "Jefatura") Button(
                    shape = ControlShape,
                    onClick = { vm.approveAndClose(o.id) },
                    enabled = !s.busy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Aprobar y cerrar") }
            } else if (s.role == "Cliente") {
                Button(
                    shape = ControlShape,
                    onClick = { open(DetailAction.CONFIRM) },
                    enabled = !s.busy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Revisar y confirmar trabajo") }
            }
        }
    }
}

private fun time(value: Long) = if (value == 0L) "Sin registrar" else SimpleDateFormat(
    "dd/MM/yyyy · HH:mm",
    Locale.forLanguageTag("es-CL")
).format(Date(value))
