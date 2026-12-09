package cl.acis.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import cl.acis.app.R
import cl.acis.app.model.Rules
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.acis.app.model.Order
import cl.acis.app.viewmodel.VisitViewModel
import java.io.File
import java.util.Locale
import cl.acis.app.ui.components.ActionIcon
import cl.acis.app.ui.components.ControlShape
import cl.acis.app.ui.components.CoordinateInfo
import cl.acis.app.ui.components.Field
import cl.acis.app.ui.components.Page
import cl.acis.app.ui.components.Photos

@Composable
internal fun VisitForm(o: Order, busy: Boolean, vm: VisitViewModel, done: () -> Unit) {
    val errors by vm.errors.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pending by rememberSaveable { mutableStateOf("") }
    var locating by remember { mutableStateOf(false) }
    val locationManager =
        remember { context.getSystemService(android.content.Context.LOCATION_SERVICE) as LocationManager }
    val handler = remember { Handler(Looper.getMainLooper()) }
    var listener by remember { mutableStateOf<LocationListener?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            listener?.let { locationManager.removeUpdates(it) }
            handler.removeCallbacksAndMessages(
                null
            )
        }
    }
    fun locate() {
        locating = true
        try {
            val provider =
                if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) && ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                ) LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER
            if (!locationManager.isProviderEnabled(provider)) {
                locating =
                    false
                vm.notify("Activa la ubicación del teléfono y vuelve a intentarlo.")
                return
            }
            val callback = object : LocationListener {
                override fun onLocationChanged(l: Location) {
                    locationManager.removeUpdates(this)
                    handler.removeCallbacksAndMessages(null)
                    locating =
                        false
                    vm.change(
                        vm.draft.value.copy(
                            location = String.format(
                                Locale.US,
                                "%.5f, %.5f · ±%.0f m",
                                l.latitude,
                                l.longitude,
                                l.accuracy
                            )
                        )
                    )
                }

                override fun onProviderEnabled(p: String) {}
                override fun onProviderDisabled(p: String) {}

                @Deprecated("Legacy")
                override fun onStatusChanged(p: String, status: Int, extras: Bundle?) {
                }
            }
            listener = callback
            locationManager.requestLocationUpdates(
                provider,
                0L,
                0f,
                callback,
                Looper.getMainLooper()
            )
            handler.postDelayed({
                locationManager.removeUpdates(callback)
                locating =
                    false
                vm.notify("No fue posible obtener la ubicación. Puedes guardar y reintentar después.")
            }, 20000)
        } catch (e: Exception) {
            locating = false
            vm.notify("No se pudo acceder a la ubicación.")
        }
    }

    val permissions =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
            if (granted.values.any { it }) locate() else vm.notify("Sin permiso de ubicación. Puedes continuar registrando la visita.")
        }
    val camera =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            if (success && pending.isNotBlank()) vm.addPhoto(pending) else {
                if (pending.isNotBlank()) File(pending).delete()
                vm.notify("Captura cancelada; el formulario se conserva.")
            }
            pending = ""
        }
    val gallery = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
        vm::importPhotos
    )
    Page("Intervención", "OT ${o.id} · ${o.site}") {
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
        Photos(o.evidencePhotos, enabled = !busy, onRemove = vm::removePhoto)
        Button(
            shape = ControlShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ),
            onClick = {
                try {
                    val dir = File(context.filesDir, "evidencias").apply { mkdirs() };
                    val f = File.createTempFile("ot_${o.id}_", ".jpg", dir)
                    pending =
                        f.absolutePath
                    camera.launch(
                        FileProvider.getUriForFile(
                            context,
                            context.packageName + ".files",
                            f
                        )
                    )
                } catch (e: Exception) {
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
        ) { Text("Finalizar y registrar salida") }
    }
}
