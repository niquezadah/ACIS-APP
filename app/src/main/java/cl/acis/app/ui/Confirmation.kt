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
import cl.acis.app.viewmodel.AcisViewModel
import cl.acis.app.viewmodel.UiState

@Composable internal fun Confirmation(s:UiState,vm:AcisViewModel,done:()->Unit) {
 val o=s.draft
 var accepted by rememberSaveable(o.id) {mutableStateOf(false)}
 Page("Conformidad del cliente","Revisa el trabajo realizado antes de confirmar.") {
 Info("Local",o.site);Info("Trabajo",o.work);if(o.location.isNotBlank()) CoordinateInfo("Ubicación registrada",o.location);Photos(o.evidencePhotos)
 Field("Nombre de quien confirma",o.customer,s.errors["customer"]) {vm.change(o.copy(customer=it))}
 Field("Observaciones (opcional)",o.feedback,multiline=true) {vm.change(o.copy(feedback=it))}
 Row(verticalAlignment=Alignment.CenterVertically) {Checkbox(checked=accepted,onCheckedChange={accepted=it});Text("Confirmo mi conformidad con el trabajo",Modifier.weight(1f))}
 s.errors["accepted"]?.let {Text(it,color=MaterialTheme.colorScheme.error)}
 Button(shape=ControlShape,onClick={vm.registerConfirmation(o.id,accepted) {done()}},enabled=!s.busy,modifier=Modifier.fillMaxWidth()) {Text("Registrar conformidad")}
 }
}
