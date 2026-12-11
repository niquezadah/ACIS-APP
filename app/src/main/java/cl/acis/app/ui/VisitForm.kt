package cl.acis.app.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import cl.acis.app.R
import cl.acis.app.model.Rules
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.acis.app.model.Order
import cl.acis.app.viewmodel.VisitViewModel
import cl.acis.app.ui.components.ActionIcon
import cl.acis.app.ui.components.ControlShape
import cl.acis.app.ui.components.CoordinateInfo
import cl.acis.app.ui.components.CorrectionNotice
import cl.acis.app.ui.components.Field
import cl.acis.app.ui.components.Page
import cl.acis.app.ui.components.OrderPanel
import cl.acis.app.ui.components.Photos

@Composable
internal fun VisitForm(o: Order, busy: Boolean, vm: VisitViewModel, done: () -> Unit) {
    val errors by vm.errors.collectAsStateWithLifecycle()
    var pending by rememberSaveable { mutableStateOf("") }
    val locating by vm.locationInProgress.collectAsStateWithLifecycle()
    DisposableEffect(o.id) { onDispose(vm::cancelLocation) }
    val permissions =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
            if (granted.values.any { it }) vm.locate() else vm.notify("Sin permiso de ubicación. Puedes continuar registrando la visita.")
        }
    val camera =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            if (success && pending.isNotBlank()) vm.addPhoto(pending) else {
                vm.discardCapture(pending)
                vm.notify("Captura cancelada; el formulario se conserva.")
            }
            pending = ""
        }
    val gallery = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
        vm::importPhotos
    )
    Page(if (o.correctionReason == null) "Registrar intervención" else "Corregir intervención", "OT ${o.id} · ${o.site}") {
        o.correctionReason?.let { CorrectionNotice(it) }
        OrderPanel {
            Field(
                "Diagnóstico",
                o.diagnosis,
                errors["diagnosis"],
                true
            ) { vm.change(o.copy(diagnosis = it)) }
            Field("Trabajo realizado", o.work, errors["work"], true) { vm.change(o.copy(work = it)) }
            Field(
                "Materiales (opcional)",
                o.materials,
                multiline = true
            ) { vm.change(o.copy(materials = it)) }
        }
        OrderPanel {
            Text("Evidencia fotográfica", style = MaterialTheme.typography.titleMedium)
            Photos(o.evidencePhotos, enabled = !busy, onRemove = vm::removePhoto)
            Button(
                shape = ControlShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                onClick = {
                    try {
                        val capture = vm.prepareCapture()
                        pending = capture.path
                        camera.launch(capture.uri)
                    } catch (e: Exception) {
                        vm.discardCapture(pending)
                        pending = ""
                        vm.notify("No se pudo abrir la cámara. Verifica que haya una aplicación de cámara disponible.")
                    }
                },
                enabled = !busy && o.evidencePhotos.size < Rules.MAX_PHOTOS,
                modifier = Modifier.fillMaxWidth()
            ) {
                ActionIcon(R.drawable.ic_camera)
                Text("Tomar fotografía")
            }
            Button(
                shape = ControlShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                onClick = {
                    try {
                        gallery.launch(arrayOf("image/*"))
                    } catch (e: Exception) {
                        vm.notify("No se pudo abrir el selector de fotografías.")
                    }
                },
                enabled = !busy && o.evidencePhotos.size < Rules.MAX_PHOTOS,
                modifier = Modifier.fillMaxWidth()
            ) {
                ActionIcon(R.drawable.ic_gallery)
                Text("Elegir del teléfono")
            }
            if (o.evidencePhotos.size >= Rules.MAX_PHOTOS) Text(
                "Llegaste al máximo de 10 fotos. Quita una para agregar otra.",
                style = MaterialTheme.typography.bodySmall
            )
            AnimatedVisibility(errors["photo"] != null) {
                Text(
                    errors["photo"].orEmpty(),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        OrderPanel {
            CoordinateInfo("Ubicación de la visita", o.location)
            OutlinedButton(
                shape = ControlShape,
                onClick = {
                    permissions.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                },
                enabled = !locating,
                modifier = Modifier.fillMaxWidth()
            ) {
                ActionIcon(R.drawable.ic_location)
                Text(if (locating) "Buscando ubicación…" else "Registrar ubicación actual")
            }
            AnimatedVisibility(locating) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        }
        Text(
            "Puedes guardar un avance y continuar más tarde, incluso sin internet.",
            style = MaterialTheme.typography.bodySmall
        )
        OutlinedButton(
            shape = ControlShape,
            onClick = { vm.saveDraft(done) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Guardar avance") }
        Button(
            shape = ControlShape,
            onClick = { vm.finish(done) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (o.correctionReason == null) "Finalizar y registrar salida" else "Reenviar para revisión") }
    }
}
