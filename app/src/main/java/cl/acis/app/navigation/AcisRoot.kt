package cl.acis.app.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import cl.acis.app.AcisApplication
import cl.acis.app.connected.FieldWorker
import cl.acis.app.data.local.SessionStorage
import cl.acis.app.data.local.locateAddress
import cl.acis.app.data.local.readVisitLocation
import cl.acis.app.data.remote.Network
import cl.acis.app.data.remote.Session
import cl.acis.app.repository.AccountRepository
import cl.acis.app.repository.FieldStores
import cl.acis.app.ui.account.SignInScreen
import cl.acis.app.viewmodel.CatalogViewModel
import cl.acis.app.viewmodel.ConfirmationViewModel
import cl.acis.app.viewmodel.OrderDetailViewModel
import cl.acis.app.viewmodel.OrderFormViewModel
import cl.acis.app.viewmodel.OrderListViewModel
import cl.acis.app.viewmodel.OrderSession
import cl.acis.app.viewmodel.SessionViewModel
import cl.acis.app.viewmodel.SignInViewModel
import cl.acis.app.viewmodel.VisitViewModel

@Composable
internal fun AcisRoot(onHeaderVisibility: (Boolean) -> Unit) {
    val context = LocalContext.current.applicationContext
    val sessionViewModel = viewModel<SessionViewModel> { SessionViewModel(SessionStorage(context)) }
    val session by sessionViewModel.session.collectAsStateWithLifecycle()
    val active = session
    val hasHeader = active != null
    SideEffect { onHeaderVisibility(hasHeader) }
    if (active == null) {
        val signIn = viewModel<SignInViewModel> { SignInViewModel(AccountRepository(Network().accounts)) }
        Surface(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            SignInScreen(signIn, sessionViewModel::change)
        }
    } else key(active.token) {
        SignedInApp(active, sessionViewModel)
    }
}

@Composable
private fun SignedInApp(session: Session, sessionViewModel: SessionViewModel) {
    val app = LocalContext.current.applicationContext as AcisApplication
    val store = remember(session) { FieldStores.forSession(app, session, FieldWorker.Companion::schedule) }
    val key = "${session.profile.id}-${session.expires}"
    val orders = viewModel<OrderListViewModel>(key = "orders-$key") {
        OrderListViewModel(OrderSession(store, session.profile.role))
    }
    val form = viewModel<OrderFormViewModel>(key = "form-$key") {
        OrderFormViewModel(orders.session, store.catalogs, createSavedStateHandle()) { address ->
            locateAddress(app, address)
        }
    }
    val detail = viewModel<OrderDetailViewModel>(key = "detail-$key") {
        OrderDetailViewModel(orders.session, app.evidenceStore)
    }
    val visit = viewModel<VisitViewModel>(key = "visit-$key") {
        VisitViewModel(orders.session, app.evidenceStore, createSavedStateHandle()) { readVisitLocation(app) }
    }
    val confirmation = viewModel<ConfirmationViewModel>(key = "confirmation-$key") {
        ConfirmationViewModel(orders.session, createSavedStateHandle())
    }
    val catalogs = viewModel<CatalogViewModel>(key = "catalog-$key") {
        CatalogViewModel(store.catalogs) { session.profile.role }
    }

    val sync by sessionViewModel.syncState.collectAsStateWithLifecycle()
    LaunchedEffect(store) { sessionViewModel.watch(store) }
    LaunchedEffect(sync.revision) {
        if (sync.revision > 0) orders.retry()
    }
    AppNavigation(orders, form, detail, visit, confirmation, catalogs, store, sessionViewModel)
}
