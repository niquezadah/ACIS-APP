package cl.acis.app.ui.components

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.acis.app.model.Stage
import cl.acis.app.viewmodel.OrderHistoryViewModel
import java.text.DateFormat
import java.util.Date

@Composable
internal fun OrderHistory(vm: OrderHistoryViewModel, id: Long, revision: Long) {
    val state by vm.state.collectAsStateWithLifecycle()
    TextButton(onClick = vm::toggle) {
        Text(if (state.expanded) "Ocultar historial" else "Ver historial de la orden")
    }
    LaunchedEffect(id, revision, state.expanded) { vm.refresh(id, state.expanded) }
    if (state.expanded) {
        if (state.message.isNotEmpty()) Text(state.message)
        state.events.forEach { event ->
            val action = Stage.entries.find { it.name == event.action }?.label ?: event.action
            val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(event.at))
            Text("$time · ${event.name} · $action")
            event.reason?.let { Text(it) }
        }
    }
}
