package cl.acis.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

internal class OrderListViewModel(val session: OrderSession) : ViewModel() {
    val state = session.state

    init {
        retry()
    }

    fun retry() {
        viewModelScope.launch { session.whileIdle { session.readOrders() } }
    }

    fun notify(message: String?) = session.showMessage(message)
}
