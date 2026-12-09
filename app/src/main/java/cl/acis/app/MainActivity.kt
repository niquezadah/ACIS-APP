package cl.acis.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import cl.acis.app.connected.*
import cl.acis.app.data.remote.Session
import cl.acis.app.repository.SyncConflict
import cl.acis.app.ui.AcisApp
import cl.acis.app.ui.theme.AppTheme
import cl.acis.app.viewmodel.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import retrofit2.HttpException

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var session by remember { mutableStateOf(Sessions.load(this)) }
            fun change(s: Session?) {
                Sessions.save(this, s)
                session = s
            }
            AppTheme {
                val s = session
                if (s == null) Surface(
                    Modifier.fillMaxSize().safeDrawingPadding().imePadding()
                ) { SignIn { change(it) } }
                else key(s.token) {
                    val store = remember { Sessions.store(applicationContext, s) }
                    val accountKey = "${s.profile.id}-${s.expires}"
                    val evidence = (application as AcisApplication).evidenceStore
                    val orders = viewModel<OrderListViewModel>(key = "orders-$accountKey") {
                        OrderListViewModel(OrderSession(store, s.profile.role))
                    }
                    val form = viewModel<OrderFormViewModel>(key = "form-$accountKey") {
                        OrderFormViewModel(orders.session, store.catalogs, createSavedStateHandle())
                    }
                    val detail = viewModel<OrderDetailViewModel>(key = "detail-$accountKey") {
                        OrderDetailViewModel(orders.session, evidence)
                    }
                    val visit = viewModel<VisitViewModel>(key = "visit-$accountKey") {
                        VisitViewModel(orders.session, evidence, createSavedStateHandle())
                    }
                    val confirmation =
                        viewModel<ConfirmationViewModel>(key = "confirmation-$accountKey") {
                            ConfirmationViewModel(orders.session, createSavedStateHandle())
                        }
                    val catalogs = viewModel<CatalogViewModel>(key = "catalog-$accountKey") {
                        CatalogViewModel(store.catalogs) { s.profile.role }
                    }
                    var status by remember { mutableStateOf("Conectando…") }
                    var conflict by remember { mutableStateOf<Long?>(null) }
                    LaunchedEffect(store) {
                        while (true) {
                            if (s.expires <= System.currentTimeMillis()) {
                                change(null)
                                break
                            }
                            try {
                                store.sync()
                                conflict = null
                                orders.retry()
                                status = "Al día con el servidor"
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                if (e is HttpException && e.code() == 401) {
                                    change(null)
                                    break
                                }
                                conflict = (e as? SyncConflict)?.orderId
                                val count = store.pending()
                                status =
                                    (if (e is SyncConflict) "Hay dos versiones de la OT " + e.orderId + "." else if (e is HttpException) problem(
                                        e
                                    ) else "Sin conexión con el servidor.") + " Cambios pendientes: " + count
                            }
                            delay(12000)
                        }
                    }
                    AcisApp(
                        orders,
                        form,
                        detail,
                        visit,
                        confirmation,
                        catalogs,
                        store,
                        status,
                        conflict
                    ) { change(null) }
                }
            }
        }
    }
}
