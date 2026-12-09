package cl.acis.app.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import cl.acis.app.data.local.writeReport
import cl.acis.app.model.Order
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ReportButton(orders: List<Order>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            val message = try {
                writeReport(context.contentResolver, uri, orders)
                "Informe guardado"
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                "No se pudo guardar el informe"
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
    OutlinedButton(onClick = { launcher.launch("ordenes-acis.csv") }, shape = ControlShape) {
        Text("Exportar informe")
    }
}
