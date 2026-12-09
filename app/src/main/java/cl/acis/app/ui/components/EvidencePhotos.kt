package cl.acis.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import cl.acis.app.R
import cl.acis.app.model.Rules
import cl.acis.app.ui.loadEvidencePhoto

@Composable
private fun Photo(path: String) {
    val result by produceState<Pair<android.graphics.Bitmap?, Boolean>>(null to false, path) {
        value = null to false
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            loadEvidencePhoto(path)
        } to true
    }
    val bitmap = result.first
    Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
        if (bitmap != null) Image(
            bitmap.asImageBitmap(),
            "Evidencia del equipo",
            Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit
        )
        else if (path.isNotBlank() && result.second) Text(
            "No se pudo abrir la fotografía.",
            color = MaterialTheme.colorScheme.error
        )
    }
}

@Composable
internal fun Photos(
    paths: List<String>,
    enabled: Boolean = true,
    onRemove: ((String) -> Unit)? = null
) {
    if (paths.isEmpty() && onRemove == null) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Fotografías (${paths.size}/${Rules.MAX_PHOTOS})",
            style = MaterialTheme.typography.titleMedium
        )
        if (paths.isEmpty()) Text(
            "Agrega al menos una foto para finalizar la visita.",
            style = MaterialTheme.typography.bodySmall
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(paths, key = { it }) { path ->
                Column(Modifier.width(260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Photo(path)
                    if (onRemove != null) Button(
                        shape = ControlShape,
                        onClick = { onRemove(path) },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    ) {
                        Icon(
                            androidx.compose.ui.res.painterResource(R.drawable.ic_delete_photo),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Eliminar")
                    }
                }
            }
        }
        if (paths.size > 1) Text(
            "Desliza hacia los lados para ver las fotos.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
