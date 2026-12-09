package cl.acis.app.repository

import android.content.Context
import cl.acis.app.data.remote.Network
import cl.acis.app.data.remote.Session

internal object FieldStores {
    private var current: FieldStore? = null

    @Synchronized
    fun forSession(context: Context, session: Session, schedule: (Context, String) -> Unit): FieldStore {
        return current?.takeIf { it.session == session }
            ?: FieldStore(context.applicationContext, session, Network(session.token), schedule)
                .also { current = it }
    }
}
