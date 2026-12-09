package cl.acis.app.repository

import android.net.Uri
import cl.acis.app.data.remote.Session

internal interface FieldSynchronization {
    val session: Session
    suspend fun sync()
    suspend fun pending(): Int
    suspend fun exportAndResolve(id: Long, uri: Uri)
}
