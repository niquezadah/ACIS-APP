package cl.acis.app.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*

@Composable
internal fun ResolveConflict(id: Long, busy: Boolean, onBackup: (Long, Uri) -> Unit) {
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            if (uri != null) onBackup(id, uri)
        }
    Text("Puedes guardar tu avance y sus fotos en un ZIP y recuperar la versión del servidor.")
    OutlinedButton(
        enabled = !busy,
        onClick = { launcher.launch("avance-OT-" + id + ".zip") }) { Text("Guardar copia y actualizar OT") }
}
