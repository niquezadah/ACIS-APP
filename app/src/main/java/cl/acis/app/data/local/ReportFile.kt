package cl.acis.app.data.local

import android.content.ContentResolver
import android.net.Uri
import cl.acis.app.model.Order
import cl.acis.app.util.report
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun writeReport(resolver: ContentResolver, uri: Uri, orders: List<Order>) =
    withContext(Dispatchers.IO) {
        checkNotNull(resolver.openOutputStream(uri)).bufferedWriter(Charsets.UTF_8).use {
            it.write("\uFEFF")
            it.write(report(orders, System.currentTimeMillis()))
        }
    }
