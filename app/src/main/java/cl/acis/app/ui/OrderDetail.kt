package cl.acis.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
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
import cl.acis.app.ui.components.CorrectionNotice
import cl.acis.app.ui.components.CoordinateInfo
import cl.acis.app.ui.components.Info
import cl.acis.app.ui.components.Field
import cl.acis.app.ui.components.OrderHistory
import cl.acis.app.ui.components.OrderPanel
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
    var confirmReturn by rememberSaveable(o.id) { mutableStateOf(false) }
    var reason by rememberSaveable(o.id) { mutableStateOf("") }
    var returnError by rememberSaveable(o.id) { mutableStateOf<String?>(null) }
    if (confirmReturn && s.role == "Jefatura" && o.stage == Stage.DONE) AlertDialog(
        shape = MaterialTheme.shapes.large,
        onDismissRequest = { if (!s.busy) confirmReturn = false },
        title = { Text("Devolver para corregir") },
        text = {
            Field("¿Qué debe corregir el técnico?", reason, error = returnError, multiline = true, enabled = !s.busy) {
                reason = it.take(300)
                returnError = null
            }
        },
        confirmButton = {
            TextButton(enabled = !s.busy && reason.isNotBlank(), onClick = {
                vm.returnForCorrection(o, reason, onError = { returnError = it }) {
                    confirmReturn = false
                    reason = ""
                }
            }) { Text("Devolver orden") }
        },
        dismissButton = {
            TextButton(enabled = !s.busy, onClick = { confirmReturn = false }) { Text("Cancelar") }
        }
    )
    if (confirmDelete && s.role == "Jefatura") AlertDialog(
        shape = MaterialTheme.shapes.large,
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
    Page(o.site, "OT ${o.id.toString().padStart(4, '0')} · ${o.equipment}") {
        OrderPanel(highlighted = true) {
            if (o.correctionReason != null) CorrectionNotice(o.correctionReason)
            else Text(o.statusLabel, style = MaterialTheme.typography.titleMedium)
            when {
                s.role == "Técnico" && o.stage == Stage.ASSIGNED -> Button(
                    shape = ControlShape,
                    enabled = !s.busy,
                    onClick = { vm.advance(o, Stage.ACCEPTED) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Aceptar orden") }
                s.role == "Técnico" && o.stage == Stage.ACCEPTED -> Button(
                    shape = ControlShape,
                    enabled = !s.busy,
                    onClick = { vm.advance(o, Stage.ACTIVE) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Registrar llegada e iniciar") }
                s.role == "Técnico" && o.stage == Stage.ACTIVE -> Button(
                    shape = ControlShape,
                    enabled = !s.busy,
                    onClick = { open(DetailAction.VISIT) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (o.correctionReason == null) "Registrar intervención" else "Corregir intervención") }
                s.role == "Cliente" && o.stage == Stage.DONE && !o.customerConfirmed -> Button(
                    shape = ControlShape,
                    enabled = !s.busy,
                    onClick = { open(DetailAction.CONFIRM) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Revisar y confirmar trabajo") }
                s.role == "Jefatura" && o.stage == Stage.DONE && o.customerConfirmed -> Button(
                    shape = ControlShape,
                    enabled = !s.busy,
                    onClick = { vm.approveAndClose(o.id) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Aprobar y cerrar") }
                s.role == "Jefatura" && o.stage == Stage.ASSIGNED -> OutlinedButton(
                    onClick = { open(DetailAction.EDIT) },
                    enabled = !s.busy,
                    shape = ControlShape
                ) { Text("Editar o reagendar orden") }
            }
            if (s.role == "Jefatura" && o.stage == Stage.DONE) OutlinedButton(
                shape = ControlShape,
                onClick = {
                    returnError = null
                    confirmReturn = true
                },
                enabled = !s.busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Devolver para corregir") }
        }
        OrderPanel { OrderTimeline(o) }
        OrderPanel {
            Text("Datos de la visita", style = MaterialTheme.typography.titleMedium)
            Info("Visita programada", o.scheduled)
            if (o.created > 0) Info("Plazo de atención", serviceDeadline(o, System.currentTimeMillis()))
            if (s.role == "Técnico" || s.role == "Jefatura") WeatherNotice(o, forecast)
            Info("Equipo", o.equipment)
            Info("Dirección", o.address)
            Info("Asignación", "${o.technician} · ${o.priority} · ${o.type}")
            Info("Motivo", o.problem)
            HorizontalDivider()
            Info("Llegada", time(o.arrival))
            Info("Salida", time(o.departure))
            if (o.departure > 0) Info("Tiempo de atención", "${(o.departure - o.arrival) / 60000} minutos")
        }
        if (o.diagnosis.isNotBlank() || o.work.isNotBlank() || o.materials.isNotBlank() ||
            o.evidencePhotos.isNotEmpty() || o.location.isNotBlank() || o.customer.isNotBlank()
        ) OrderPanel {
            Text("Resumen de la visita", style = MaterialTheme.typography.titleMedium)
            if (o.location.isNotBlank()) CoordinateInfo("Ubicación registrada", o.location)
            if (o.diagnosis.isNotBlank()) Info("Diagnóstico", o.diagnosis)
            if (o.work.isNotBlank()) Info("Trabajo realizado", o.work)
            if (o.materials.isNotBlank()) Info("Materiales", o.materials)
            Photos(o.evidencePhotos)
            if (o.customer.isNotBlank()) {
                Info("Conformidad registrada por", o.customer)
                Info("Observaciones", o.feedback)
            }
        }
        OrderPanel { OrderHistory(history, o.id, o.serverRevision) }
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
    }
}

private fun time(value: Long) = if (value == 0L) "Sin registrar" else SimpleDateFormat(
    "dd/MM/yyyy · HH:mm",
    Locale.forLanguageTag("es-CL")
).format(Date(value))
