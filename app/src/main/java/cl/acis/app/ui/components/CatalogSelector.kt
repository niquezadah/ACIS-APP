package cl.acis.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun CatalogReadError(message: String, retry: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp)) {
            Text(message)
            TextButton(onClick = retry, shape = ControlShape) { Text("Reintentar lectura") }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun CatalogSelector(
    label: String,
    selectedId: String?,
    selectedName: String,
    entries: List<Pair<String, String>>,
    error: String?,
    enabled: Boolean,
    placeholder: String = "Selecciona una opción",
    actionLabel: String = "",
    onAction: (() -> Unit)? = null,
    select: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val available = enabled && (entries.isNotEmpty() || onAction != null)
    ExposedDropdownMenuBox(
        expanded = expanded && available,
        onExpandedChange = { if (available) expanded = it }) {
        OutlinedTextField(
            value = if (selectedId == null) "" else selectedName,
            onValueChange = {},
            readOnly = true,
            enabled = available,
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            isError = error != null,
            supportingText = { if (error != null) Text(error) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded && available) },
            shape = ControlShape,
            modifier = Modifier.menuAnchor(
                ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                enabled = available
            ).fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded && available,
            onDismissRequest = { expanded = false }) {
            entries.forEach { (id, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        select(id)
                        expanded = false
                    })
            }
            if (onAction != null) DropdownMenuItem(
                text = { Text(actionLabel, color = MaterialTheme.colorScheme.primary) },
                onClick = {
                    expanded = false
                    onAction()
                }
            )
        }
    }
}
