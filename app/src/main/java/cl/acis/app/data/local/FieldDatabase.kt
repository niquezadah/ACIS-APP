package cl.acis.app.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import cl.acis.app.data.remote.Write
import cl.acis.app.model.Order
import com.google.gson.Gson
import java.io.File

internal data class VisitMetadata(val revision: Long, val serverKey: String)

internal data class CachedVisit(val order: Order, val serverKey: String)

internal data class PendingChange(val sequence: Long, val orderId: Long, val request: Write)

internal class FieldDatabase(context: Context, partition: String) :
    SQLiteOpenHelper(context, "campo-$partition.db", null, 1) {
    private val json = Gson()
    private val db get() = writableDatabase

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("create table visits(id integer primary key,revision integer not null,payload text not null,server_key text not null)")
        db.execSQL("create table pending(seq integer primary key autoincrement,id integer not null,body text not null)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun orders(): List<Order> = db.rawQuery("select payload from visits order by id desc", null).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(json.fromJson(cursor.getString(0), Order::class.java))
        }
    }

    fun order(id: Long): Order = json.fromJson(orderJson(id), Order::class.java)

    fun orderJson(id: Long): String =
        db.rawQuery("select payload from visits where id=?", arrayOf(id.toString())).use { cursor ->
            check(cursor.moveToFirst()) { "Orden no disponible" }
            cursor.getString(0)
        }

    fun metadata(id: Long): VisitMetadata =
        db.rawQuery("select revision,server_key from visits where id=?", arrayOf(id.toString())).use { cursor ->
            check(cursor.moveToFirst()) { "Orden no disponible" }
            VisitMetadata(cursor.getLong(0), cursor.getString(1))
        }

    fun revisionForDeletion(id: Long): Long =
        db.rawQuery(
            "select revision from visits where id=? and not exists(select 1 from pending where id=?)",
            arrayOf(id.toString(), id.toString())
        ).use { cursor ->
            check(cursor.moveToFirst()) { "La orden no está disponible para eliminar" }
            cursor.getLong(0)
        }

    fun storeVisit(visit: CachedVisit) {
        val (order, key) = visit
        db.execSQL(
            "insert or replace into visits(id,revision,payload,server_key) values(?,?,?,?)",
            arrayOf(order.id, order.serverRevision, json.toJson(order), key)
        )
    }

    fun enqueue(visit: CachedVisit, change: Write) = db.transaction {
        storeVisit(visit)
        execSQL("insert into pending(id,body) values(?,?)", arrayOf(visit.order.id, json.toJson(change)))
    }

    fun pendingCount(): Int = db.rawQuery("select count(*) from pending", null).use { cursor ->
        cursor.moveToFirst()
        cursor.getInt(0)
    }

    fun nextPending(excludedOrders: Set<Long>): PendingChange? {
        val excluded = excludedOrders.map(Long::toString).toTypedArray()
        val filter = if (excluded.isEmpty()) "" else " where id not in (${excluded.joinToString(",") { "?" }})"
        return db.rawQuery("select seq,id,body from pending$filter order by seq limit 1", excluded).use { cursor ->
            if (cursor.moveToFirst()) {
                PendingChange(cursor.getLong(0), cursor.getLong(1), json.fromJson(cursor.getString(2), Write::class.java))
            } else null
        }
    }

    fun pendingFor(id: Long): List<Write> =
        db.rawQuery("select body from pending where id=? order by seq", arrayOf(id.toString())).use { cursor ->
            buildList { while (cursor.moveToNext()) add(json.fromJson(cursor.getString(0), Write::class.java)) }
        }

    fun acknowledge(sequence: Long) {
        db.delete("pending", "seq=?", arrayOf(sequence.toString()))
    }

    fun deleteVisit(id: Long) {
        db.delete("visits", "id=?", arrayOf(id.toString()))
    }

    fun removeMissingVisits(visible: Set<Long>) = db.transaction {
        val ids = rawQuery("select id from visits", null).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getLong(0)) }
        }
        (ids - visible).forEach(::deleteVisit)
    }

    fun resolve(id: Long, replacement: CachedVisit?) = db.transaction {
        if (replacement == null) deleteVisit(id) else storeVisit(replacement)
        delete("pending", "id=?", arrayOf(id.toString()))
        Unit
    }

    fun referencedPhotos(): Set<String> = buildSet {
        db.rawQuery("select payload from visits", null).use { cursor ->
            while (cursor.moveToNext()) {
                val order = json.fromJson(cursor.getString(0), Order::class.java)
                order.evidencePhotos.forEach { add(File(it).name) }
            }
        }
        db.rawQuery("select body from pending", null).use { cursor ->
            while (cursor.moveToNext()) addAll(json.fromJson(cursor.getString(0), Write::class.java).photos)
        }
    }
}
