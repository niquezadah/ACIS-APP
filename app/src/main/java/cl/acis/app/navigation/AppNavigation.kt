package cl.acis.app.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import androidx.lifecycle.viewmodel.compose.viewModel
import cl.acis.app.data.remote.weatherApi
import cl.acis.app.repository.ForecastRepository
import cl.acis.app.ui.CatalogForm
import cl.acis.app.ui.CatalogList
import cl.acis.app.ui.Confirmation
import cl.acis.app.ui.DetailAction
import cl.acis.app.ui.OrderDetail
import cl.acis.app.ui.OrderForm
import cl.acis.app.ui.OrderList
import cl.acis.app.ui.VisitForm
import cl.acis.app.ui.account.ProfileScreen
import cl.acis.app.ui.account.UsersScreen
import cl.acis.app.ui.components.AcisTopBar
import cl.acis.app.ui.components.ResolveConflict
import cl.acis.app.viewmodel.EquipmentViewModel
import cl.acis.app.viewmodel.ForecastViewModel
import cl.acis.app.viewmodel.OrderHistoryViewModel
import cl.acis.app.viewmodel.ProfileViewModel
import cl.acis.app.viewmodel.SessionViewModel
import cl.acis.app.model.Order
import cl.acis.app.repository.FieldStore
import cl.acis.app.viewmodel.CatalogViewModel
import cl.acis.app.viewmodel.ConfirmationViewModel
import cl.acis.app.viewmodel.OrderDetailViewModel
import cl.acis.app.viewmodel.OrderFormViewModel
import cl.acis.app.viewmodel.OrderListViewModel
import cl.acis.app.viewmodel.VisitViewModel

@Composable
internal fun AppNavigation(
    orders: OrderListViewModel,
    form: OrderFormViewModel,
    detail: OrderDetailViewModel,
    visit: VisitViewModel,
    confirmation: ConfirmationViewModel,
    catalogVm: CatalogViewModel,
    store: FieldStore,
    session: SessionViewModel
) {
    val s by orders.state.collectAsStateWithLifecycle()
    val catalogState by catalogVm.state.collectAsStateWithLifecycle()
    val sync by session.syncState.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val tabs = remember(s.role) { tabsFor(s.role) }
    val start = tabs.first().route
    val route = entry?.destination?.route ?: start
    val onTab = tabs.any { it.route == route }
    val weather = remember { ForecastRepository(weatherApi) }
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    fun goBack() {
        if (route.startsWith(Routes.CATALOG_PREFIX) && catalogState.busy) return
        if (route == Routes.ORDER_FORM && s.busy) return
        val visitId =
            if (route == Routes.VISIT) entry?.arguments?.getString("id")?.toLongOrNull() else null
        if (visitId != null) visit.saveVisitBeforeLeaving(visitId) { nav.popBackStack() } else nav.popBackStack()
    }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(catalogState.message) {
        catalogState.message?.let {
            snackbar.showSnackbar(it)
            catalogVm.dismissMessage()
        }
    }
    LaunchedEffect(s.message) {
        s.message?.let {
            snackbar.showSnackbar(it)
            orders.notify(null)
        }
    }
    Scaffold(
        topBar = { AcisTopBar(if (onTab) null else ::goBack) },
        bottomBar = {
            if (onTab && !keyboardVisible) RoleNavigation(tabs, route) { destination ->
                if (destination != route) nav.navigate(destination) {
                    popUpTo(start) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
                if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                NavHost(
                    navController = nav,
                    startDestination = start,
                    modifier = Modifier.weight(1f).background(MaterialTheme.colorScheme.background),
                    enterTransition = {
                        slideInHorizontally(
                            tween(
                                160,
                                easing = FastOutSlowInEasing
                            )
                        ) { it }
                    },
                    exitTransition = {
                        slideOutHorizontally(
                            tween(
                                160,
                                easing = FastOutSlowInEasing
                            )
                        ) { -it }
                    },
                    popEnterTransition = {
                        slideInHorizontally(
                            tween(
                                160,
                                easing = FastOutSlowInEasing
                            )
                        ) { -it }
                    },
                    popExitTransition = {
                        slideOutHorizontally(
                            tween(
                                160,
                                easing = FastOutSlowInEasing
                            )
                        ) { it }
                    }
                ) {
                    composable(Routes.ACCOUNT) {
                        val profile = viewModel<ProfileViewModel> {
                            ProfileViewModel(store.session.profile, store.accounts, store.catalogs)
                        }
                        ProfileScreen(profile, onExit = { session.change(null) })
                    }
                    if (s.role == "Administrador") composable(Routes.USERS) {
                        val profile = viewModel<ProfileViewModel> {
                            ProfileViewModel(store.session.profile, store.accounts, store.catalogs, manageUsers = true)
                        }
                        UsersScreen(profile)
                    }
                    val orderTabs = if (s.role == "Técnico") listOf(Routes.ORDERS, Routes.HISTORY) else listOf(Routes.ORDERS)
                    orderTabs.forEach { destination ->
                        composable(destination) {
                            OrderList(
                                s,
                                orders,
                                sync.status,
                                {
                                    sync.conflict?.let { id ->
                                        ResolveConflict(id, sync.resolving) { orderId, uri ->
                                            session.resolve(orderId, uri, orders::notify)
                                        }
                                    }
                                },
                                onOpen = { nav.navigate(Routes.detail(it)) },
                                onNew = {
                                    form.change(
                                        Order(
                                            creationKey = java.util.UUID.randomUUID().toString()
                                        )
                                    )
                                    nav.navigate(Routes.ORDER_FORM)
                                },
                                history = destination == Routes.HISTORY
                            )
                        }
                    }
                    if (s.role == "Jefatura") composable(Routes.SITES) {
                        CatalogList(false, catalogState, catalogVm, onTechnicians = {
                            nav.navigate(Routes.catalog("technicians"))
                        }) { id -> nav.navigate(Routes.catalogForm("sites", id)) }
                    }
                    composable(Routes.ORDER_FORM) {
                        val equipment = viewModel<EquipmentViewModel> { EquipmentViewModel(store.equipment) }
                        val forecast = viewModel<ForecastViewModel> { ForecastViewModel(weather) }
                        OrderForm(
                            s,
                            form,
                            catalogState,
                            catalogVm,
                            equipment,
                            forecast,
                            onManage = { nav.navigate(Routes.catalog(it)) }) { id ->
                            nav.navigate(Routes.detail(id)) { popUpTo(Routes.ORDERS) }
                        }
                    }
                    composable(Routes.CATALOG) { back ->
                        val kind = back.arguments?.getString("kind").orEmpty()
                        if (s.role == "Jefatura") CatalogList(
                            kind == "technicians",
                            catalogState,
                            catalogVm
                        ) { id -> nav.navigate(Routes.catalogForm(kind, id)) }
                        else Text(
                            "Solo Jefatura puede administrar estos registros",
                            Modifier.padding(20.dp)
                        )
                    }
                    composable(Routes.CATALOG_FORM) { back ->
                        if (s.role == "Jefatura") CatalogForm(
                            back.arguments?.getString("kind") == "technicians",
                            back.arguments?.getString("recordId") ?: "new",
                            catalogState,
                            catalogVm
                        ) { nav.popBackStack() }
                        else Text(
                            "Solo Jefatura puede administrar estos registros",
                            Modifier.padding(20.dp)
                        )
                    }
                    composable(Routes.DETAIL) { back ->
                        val order = s.orders.find {
                            it.id == back.arguments?.getString("id")?.toLongOrNull()
                        }
                        if (order != null) {
                            val history = viewModel<OrderHistoryViewModel> { OrderHistoryViewModel(store::history) }
                            val forecast = viewModel<ForecastViewModel> { ForecastViewModel(weather) }
                            OrderDetail(
                                order,
                                s,
                                detail,
                                history,
                                forecast,
                                onDeleted = { nav.popBackStack() }) { target ->
                                when (target) {
                                    DetailAction.EDIT -> {
                                        form.change(order)
                                        nav.navigate(Routes.ORDER_FORM)
                                    }

                                    DetailAction.VISIT -> {
                                        visit.open(order)
                                        nav.navigate(Routes.visit(order.id))
                                    }

                                    DetailAction.CONFIRM -> {
                                        confirmation.change(order)
                                        nav.navigate(Routes.confirm(order.id))
                                    }
                                }
                            }
                        } else Text("Orden no disponible", Modifier.padding(24.dp))
                    }
                    composable(Routes.VISIT) {
                        val draft by visit.draft.collectAsStateWithLifecycle()
                        val id = it.arguments?.getString("id")?.toLongOrNull()
                        if (id != null && draft.id == id) VisitForm(
                            draft,
                            s.busy,
                            visit
                        ) { nav.popBackStack() }
                        else Text("Orden no disponible", Modifier.padding(24.dp))
                    }
                    composable(Routes.CONFIRM) { back ->
                        val draft by confirmation.draft.collectAsStateWithLifecycle()
                        val id = back.arguments?.getString("id")?.toLongOrNull()
                        if (id != null && draft.id == id) Confirmation(
                            draft,
                            s.busy,
                            confirmation
                        ) { nav.popBackStack() }
                        else Text("Orden no disponible", Modifier.padding(24.dp))
                    }
                }
                // Registrado después de NavHost para unificar el retroceso de Android y Volver.
                BackHandler(enabled = route != start && !keyboardVisible) { goBack() }
            }
        }
    }
}
