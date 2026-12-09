package cl.acis.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import cl.acis.app.R
import cl.acis.app.connected.ProfileScreen
import cl.acis.app.connected.ResolveConflict
import cl.acis.app.model.Order
import cl.acis.app.repository.FieldStore
import cl.acis.app.viewmodel.CatalogViewModel
import cl.acis.app.viewmodel.ConfirmationViewModel
import cl.acis.app.viewmodel.OrderDetailViewModel
import cl.acis.app.viewmodel.OrderFormViewModel
import cl.acis.app.viewmodel.OrderListViewModel
import cl.acis.app.viewmodel.VisitViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AcisApp(
    orders: OrderListViewModel,
    form: OrderFormViewModel,
    detail: OrderDetailViewModel,
    visit: VisitViewModel,
    confirmation: ConfirmationViewModel,
    catalogVm: CatalogViewModel,
    store: FieldStore,
    syncStatus: String,
    conflict: Long?,
    logout: () -> Unit
) {
    val s by orders.state.collectAsStateWithLifecycle()
    val catalogState by catalogVm.state.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: "orders"
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    fun goBack() {
        if (route.startsWith("catalog/") && catalogState.busy) return
        if (route == "new" && s.busy) return
        val visitId =
            if (route == "visit/{id}") entry?.arguments?.getString("id")?.toLongOrNull() else null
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
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            androidx.compose.ui.res.painterResource(R.drawable.acis_logo_clean),
                            contentDescription = "Logo ACIS",
                            modifier = Modifier.size(42.dp).clip(RoundedCornerShape(8.dp))
                        )
                        Column {
                            Text(
                                "ACIS",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "SERVICIO EN TERRENO",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (route != "orders") IconButton(onClick = { goBack() }) {
                        Icon(
                            androidx.compose.ui.res.painterResource(R.drawable.ic_undo),
                            contentDescription = "Volver",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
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
                    startDestination = "orders",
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
                    composable("account") { ProfileScreen(store, logout) { nav.popBackStack() } }
                    composable("orders") {
                        OrderList(
                            s,
                            orders,
                            syncStatus,
                            { conflict?.let { ResolveConflict(store, it, orders) } },
                            account = { nav.navigate("account") },
                            onOpen = { nav.navigate("detail/$it") },
                            onNew = {
                                form.change(
                                    Order(
                                        creationKey = java.util.UUID.randomUUID().toString()
                                    )
                                )
                                nav.navigate("new")
                            },
                            onCatalog = { nav.navigate("catalog/$it") }
                        )
                    }
                    composable("new") {
                        OrderForm(
                            s,
                            form,
                            catalogState,
                            catalogVm,
                            store.network.field,
                            onManage = { nav.navigate("catalog/$it") }) { id ->
                            nav.navigate("detail/$id") { popUpTo("orders") }
                        }
                    }
                    composable("catalog/{kind}") { back ->
                        if (s.role == "Jefatura") CatalogList(
                            back.arguments?.getString("kind") == "technicians",
                            catalogState,
                            catalogVm
                        ) { id -> nav.navigate("catalog/" + back.arguments?.getString("kind") + "/$id") }
                        else Text(
                            "Solo Jefatura puede administrar estos registros",
                            Modifier.padding(20.dp)
                        )
                    }
                    composable("catalog/{kind}/{recordId}") { back ->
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
                    composable("detail/{id}") { back ->
                        val order = s.orders.find {
                            it.id == back.arguments?.getString("id")?.toLongOrNull()
                        }
                        if (order != null) {
                            OrderDetail(
                                order,
                                s,
                                detail,
                                store.network.field,
                                onDeleted = { nav.popBackStack("orders", false) }) { target ->
                                when (target) {
                                    "new" -> {
                                        form.change(order)
                                        nav.navigate("new")
                                    }

                                    "visit" -> {
                                        visit.open(order)
                                        nav.navigate("visit/${order.id}")
                                    }

                                    "confirm" -> {
                                        confirmation.change(order)
                                        nav.navigate("confirm/${order.id}")
                                    }
                                }
                            }
                        } else Text("Orden no disponible", Modifier.padding(24.dp))
                    }
                    composable("visit/{id}") {
                        val draft by visit.draft.collectAsStateWithLifecycle()
                        val id = it.arguments?.getString("id")?.toLongOrNull()
                        if (id != null && draft.id == id) VisitForm(
                            draft,
                            s.busy,
                            visit
                        ) { nav.popBackStack() }
                        else Text("Orden no disponible", Modifier.padding(24.dp))
                    }
                    composable("confirm/{id}") { back ->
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
                BackHandler(enabled = route != "orders" && !keyboardVisible) { goBack() }
            }
        }
    }
}
