package cl.acis.app.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.acis.app.model.Order
import cl.acis.app.viewmodel.ConfirmationViewModel
import cl.acis.app.ui.components.ControlShape
import cl.acis.app.ui.components.CoordinateInfo
import cl.acis.app.ui.components.Field
import cl.acis.app.ui.components.Info
import cl.acis.app.ui.components.Page
import cl.acis.app.ui.components.OrderPanel
import cl.acis.app.ui.components.Photos

@Composable
internal fun Confirmation(o: Order, busy: Boolean, vm: ConfirmationViewModel, done: () -> Unit) {
    val errors by vm.errors.collectAsStateWithLifecycle()
    var accepted by rememberSaveable(o.id) { mutableStateOf(false) }
    Page("Conformidad del cliente", "Revisa el trabajo realizado antes de confirmar.") {
        OrderPanel {
            Info("Local", o.site)
            Info("Trabajo", o.work)
            if (o.location.isNotBlank()) CoordinateInfo(
                "Ubicación registrada",
                o.location
            )
            Photos(o.evidencePhotos)
        }
        OrderPanel {
            Field("Nombre de quien confirma", o.customer, errors["customer"]) {
                vm.change(
                    o.copy(
                        customer = it
                    )
                )
            }
            Field(
                "Observaciones (opcional)",
                o.feedback,
                multiline = true
            ) { vm.change(o.copy(feedback = it)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = accepted,
                    onCheckedChange = { accepted = it })
                Text(
                    "Confirmo mi conformidad con el trabajo",
                    Modifier.weight(1f)
                )
            }
            errors["accepted"]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        Button(
            shape = ControlShape,
            onClick = { vm.registerConfirmation(o.id, accepted, done) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Registrar conformidad") }
    }
}
