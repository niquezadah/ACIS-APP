package cl.acis.app.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.acis.app.model.Order
import cl.acis.app.viewmodel.ForecastViewModel

@Composable
internal fun WeatherNotice(order: Order, vm: ForecastViewModel) {
    val text by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(order.latitude, order.longitude, order.scheduled) {
        vm.load(order.latitude, order.longitude, order.scheduled)
    }
    if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.bodyMedium)
}
