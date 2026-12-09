package cl.acis.app.data.local

import android.content.Context
import cl.acis.app.BuildConfig
import cl.acis.app.data.remote.Session
import com.google.gson.Gson
import java.net.URI

internal class SessionStorage(context: Context) {
    private val name = if (BuildConfig.ACCOUNTS_URL.startsWith("https://")) {
        "access-" + URI(BuildConfig.ACCOUNTS_URL).host
    } else "access"
    private val preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private val json = Gson()

    fun load(): Session? {
        val raw = preferences.getString("session", null) ?: return null
        return json.fromJson(raw, Session::class.java)?.takeIf { it.expires > System.currentTimeMillis() }
    }

    fun save(session: Session?) {
        preferences.edit().putString("session", session?.let(json::toJson)).commit()
    }
}
