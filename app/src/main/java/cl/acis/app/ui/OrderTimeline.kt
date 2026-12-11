package cl.acis.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cl.acis.app.R
import cl.acis.app.model.Order
import cl.acis.app.model.Stage
import cl.acis.app.ui.components.ControlShape

private val timelineSteps = listOf(
    "Asignada" to R.drawable.ic_stage_assigned,
    "Aceptada" to R.drawable.ic_stage_accepted,
    "En atención" to R.drawable.ic_stage_active,
    "Por confirmar" to R.drawable.ic_stage_pending,
    "Por aprobar" to R.drawable.ic_stage_pending,
    "Cerrada" to R.drawable.ic_stage_finished
)

@Composable
internal fun OrderTimeline(order: Order) {
    val colors = MaterialTheme.colorScheme
    val current = when (order.stage) {
        Stage.DONE -> if (order.customerConfirmed) 4 else 3
        Stage.CLOSED -> 5
        else -> order.stage.ordinal
    }
    Column {
        Text("Estado de la orden", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        timelineSteps.forEachIndexed { index, (label, icon) ->
            val reached = index <= current
            val state = when {
                index == current -> "Etapa actual"
                reached -> "Completada"
                else -> "Pendiente"
            }
            val marker by animateColorAsState(
                when {
                    index == current -> colors.primary
                    reached -> colors.primaryContainer
                    else -> colors.surfaceVariant
                },
                label = "etapa"
            )
            Row(Modifier.semantics { stateDescription = state }, verticalAlignment = Alignment.Top) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(shape = ControlShape, color = marker) {
                        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                painterResource(icon),
                                contentDescription = null,
                                tint = if (index == current) colors.onPrimary else colors.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (index < timelineSteps.lastIndex) {
                        Box(Modifier.width(2.dp).height(8.dp).background(
                            if (index < current) colors.primary else colors.outlineVariant
                        ))
                    }
                }
                Text(
                    if (index == current) order.statusLabel else label,
                    modifier = Modifier.padding(start = 10.dp, top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (index == current) FontWeight.Bold else FontWeight.Normal,
                    color = if (index == current) colors.primary else colors.onSurfaceVariant
                )
            }
        }
    }
}
