package cl.acis.app.navigation

import androidx.compose.foundation.layout.size
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import cl.acis.app.R

internal data class RoleTab(val route: String, val label: String, val icon: Int)

internal fun tabsFor(role: String): List<RoleTab> {
    val orders = RoleTab(Routes.ORDERS, "Órdenes", R.drawable.ic_stage_assigned)
    val account = RoleTab(Routes.ACCOUNT, "Mi cuenta", R.drawable.ic_account)
    return when (role) {
        "Jefatura" -> listOf(orders, RoleTab(Routes.SITES, "Locales", R.drawable.ic_location), account)
        "Técnico" -> listOf(orders.copy(label = "Agenda"), RoleTab(Routes.HISTORY, "Historial", R.drawable.ic_stage_pending), account)
        "Administrador" -> listOf(RoleTab(Routes.USERS, "Usuarios", R.drawable.ic_stage_accepted), orders, account)
        else -> listOf(orders.copy(label = "Mi local", icon = R.drawable.ic_location), account)
    }
}

@Composable
internal fun RoleNavigation(tabs: List<RoleTab>, route: String, open: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    NavigationBar(containerColor = colors.surface, tonalElevation = 0.dp) {
        tabs.forEach { tab ->
            NavigationBarItem(
                selected = route == tab.route,
                onClick = { open(tab.route) },
                icon = { Icon(painterResource(tab.icon), null, Modifier.size(22.dp)) },
                label = { Text(tab.label) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.onPrimaryContainer,
                    selectedTextColor = colors.primary,
                    indicatorColor = colors.primaryContainer
                )
            )
        }
    }
}
