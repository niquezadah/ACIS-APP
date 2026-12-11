package cl.acis.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cl.acis.app.R
import cl.acis.app.model.coordinatesForMaps

internal val ControlShape = RoundedCornerShape(6.dp)

@Composable
internal fun OrderPanel(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (highlighted) colors.primaryContainer else colors.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
internal fun CorrectionNotice(reason: String) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ControlShape,
        color = colors.errorContainer,
        contentColor = colors.onErrorContainer
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Devuelta para corregir", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(reason, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun Page(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        content()
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
internal fun Info(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(value.ifBlank { "Sin registrar" })
    }
}

@Composable
internal fun ActionIcon(resource: Int) {
    Icon(
        androidx.compose.ui.res.painterResource(resource),
        contentDescription = null,
        modifier = Modifier.size(22.dp)
    )
    Spacer(Modifier.width(8.dp))
}

@Composable
internal fun CoordinateInfo(label: String, value: String) {
    val context = LocalContext.current
    val coordinates = coordinatesForMaps(value)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(value.ifBlank { "Sin registrar" }, modifier = Modifier.weight(1f))
            if (coordinates != null) IconButton(onClick = {
                val clipboard =
                    context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Coordenadas", coordinates))
                if (Build.VERSION.SDK_INT < 33) Toast.makeText(
                    context,
                    "Coordenadas copiadas",
                    Toast.LENGTH_SHORT
                ).show()
            }) {
                Icon(
                    androidx.compose.ui.res.painterResource(R.drawable.ic_copy),
                    contentDescription = "Copiar coordenadas",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Field(
    label: String,
    value: String,
    error: String? = null,
    multiline: Boolean = false,
    enabled: Boolean = true,
    onChange: (String) -> Unit
) {
    val requester = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(focused, imeBottom) {
        if (focused && imeBottom > 0) {
            withFrameNanos { }
            requester.bringIntoView()
        }
    }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        enabled = enabled,
        label = { Text(label) },
        isError = error != null,
        trailingIcon = {
            if (error != null) Icon(
                androidx.compose.ui.res.painterResource(android.R.drawable.ic_dialog_alert),
                contentDescription = "Error",
                tint = MaterialTheme.colorScheme.error
            )
        },
        supportingText = { if (error != null) Text("! $error") },
        singleLine = !multiline,
        minLines = if (multiline) 3 else 1,
        modifier = Modifier.fillMaxWidth().bringIntoViewRequester(requester)
            .onFocusChanged { focused = it.isFocused },
        shape = ControlShape
    )
}

@Composable
internal fun Choice(
    label: String,
    options: List<String>,
    selected: String,
    enabled: Boolean = true,
    onChange: (String) -> Unit
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { option ->
                val scheme = MaterialTheme.colorScheme
                val colors = when {
                    label == "Prioridad" && option == "Normal" -> FilterChipDefaults.filterChipColors(
                        selectedContainerColor = scheme.tertiaryContainer,
                        selectedLabelColor = scheme.onTertiaryContainer
                    )

                    label == "Prioridad" && option == "Alta" -> FilterChipDefaults.filterChipColors(
                        selectedContainerColor = scheme.primaryContainer,
                        selectedLabelColor = scheme.onPrimaryContainer
                    )

                    label == "Prioridad" && option == "Urgente" -> FilterChipDefaults.filterChipColors(
                        selectedContainerColor = scheme.errorContainer,
                        selectedLabelColor = scheme.onErrorContainer
                    )

                    else -> FilterChipDefaults.filterChipColors()
                }
                FilterChip(
                    selected = option == selected,
                    onClick = { onChange(option) },
                    label = { Text(option) },
                    shape = ControlShape,
                    colors = colors,
                    enabled = enabled
                )
            }
        }
    }
}
