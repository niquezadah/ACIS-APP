package cl.acis.app.navigation

import android.net.Uri

internal object Routes {
    const val ORDERS = "orders"
    const val ACCOUNT = "account"
    const val USERS = "users"
    const val SITES = "sites"
    const val HISTORY = "history"
    const val ORDER_FORM = "new"
    const val CATALOG_PREFIX = "catalog/"
    const val CATALOG = "${CATALOG_PREFIX}{kind}"
    const val CATALOG_FORM = "${CATALOG_PREFIX}{kind}/{recordId}"
    const val DETAIL = "detail/{id}"
    const val VISIT = "visit/{id}"
    const val CONFIRM = "confirm/{id}"

    fun catalog(kind: String) = "$CATALOG_PREFIX${Uri.encode(kind)}"
    fun catalogForm(kind: String, id: String) = "${catalog(kind)}/${Uri.encode(id)}"
    fun detail(id: Long) = "detail/$id"
    fun visit(id: Long) = "visit/$id"
    fun confirm(id: Long) = "confirm/$id"
}
