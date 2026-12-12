package dev.codeorbit.commander.core

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import okhttp3.Interceptor
import okhttp3.Request
import okio.Buffer
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * App-wide safety switches. Every service client passes through [interceptor], so
 * read-only mode and the activity log cover all writes in one place.
 */
object Guard {
    private var prefs: SharedPreferences? = null

    var readOnly by mutableStateOf(false)
    var lockEnabled by mutableStateOf(false)
    var unlocked by mutableStateOf(true)
    var audit by mutableStateOf(listOf<String>())

    fun setup(ctx: Context) {
        if (prefs != null) return
        val p = ctx.applicationContext.getSharedPreferences("security", Context.MODE_PRIVATE)
        prefs = p
        readOnly = p.getBoolean("readOnly", false)
        lockEnabled = p.getBoolean("lock", false)
        unlocked = !lockEnabled
        audit = p.getString("audit", "").orEmpty().lines().filter { it.isNotBlank() }
    }

    // Not named setReadOnly / setLockEnabled: those are the generated property setters.
    fun enableReadOnly(on: Boolean) {
        readOnly = on
        prefs?.edit()?.putBoolean("readOnly", on)?.apply()
    }

    fun enableLock(on: Boolean) {
        lockEnabled = on
        unlocked = true
        prefs?.edit()?.putBoolean("lock", on)?.apply()
    }

    @Synchronized
    fun log(entry: String) {
        val stamp = SimpleDateFormat("MMM d HH:mm", Locale.US).format(Date())
        audit = (listOf("$stamp  $entry") + audit).take(100)
        prefs?.edit()?.putString("audit", audit.joinToString("\n"))?.apply()
    }

    fun clearLog() {
        audit = emptyList()
        prefs?.edit()?.remove("audit")?.apply()
    }

    /** Read-only mode still allows SQL that only reads (select, with, explain). */
    private fun isReadQuery(req: Request): Boolean {
        if (!req.url.encodedPath.endsWith("/database/query")) return false
        val buf = Buffer()
        req.body?.writeTo(buf)
        val s = buf.readUtf8().lowercase()
        val i = s.indexOf("\"query\"")
        if (i < 0) return false
        val rest = s.substring(i + 7).dropWhile { it == ':' || it == ' ' || it == '"' }
        return rest.startsWith("select") || rest.startsWith("with") || rest.startsWith("explain")
    }

    val interceptor = Interceptor { chain ->
        val req = chain.request()
        if (req.method == "GET") return@Interceptor chain.proceed(req)
        val where = "${req.method} ${req.url.host}${req.url.encodedPath}"
        if (readOnly && !isReadQuery(req)) {
            log("BLOCKED (read-only) $where")
            throw IOException("Read-only mode is on")
        }
        val res = chain.proceed(req)
        log("$where -> ${res.code}")
        res
    }
}
