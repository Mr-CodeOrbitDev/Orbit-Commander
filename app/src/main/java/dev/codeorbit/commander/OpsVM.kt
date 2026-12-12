package dev.codeorbit.commander

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.codeorbit.commander.core.*
import kotlinx.coroutines.launch

/** Background alerts and one-tap rollback. */
class OpsVM(app: Application) : AndroidViewModel(app) {
    private val store = SecureTokenStore(app)
    private val vercel = buildApi(store, "https://api.vercel.com/", Service.VERCEL, GoLiveVercel::class.java)
    private val prefs = app.getSharedPreferences("projects", Context.MODE_PRIVATE)

    var alerts by mutableStateOf(prefs.getBoolean("alerts", false))
    var target by mutableStateOf<LinkedProject?>(null)
    var candidates by mutableStateOf<List<VDepX>?>(null)
    var loading by mutableStateOf(false)
    var note by mutableStateOf<String?>(null)

    init { if (alerts) Watch.schedule(app) }

    // Not named setAlerts: that would clash with the generated setter of the alerts property.
    fun enableAlerts(on: Boolean) {
        alerts = on
        prefs.edit().putBoolean("alerts", on).apply()
        val ctx = getApplication<Application>()
        if (on) Watch.schedule(ctx) else Watch.cancel(ctx)
    }

    fun openRollback(p: LinkedProject) {
        target = p
        candidates = emptyList()
        loading = true
        viewModelScope.launch {
            try {
                candidates = vercel.productionDeployments(p.vercelId).deployments.orEmpty()
                    .filter { it.state == "READY" }
            } catch (e: Exception) {
                note = "Could not load deployments: ${e.message?.take(80)}"
                closeRollback()
            }
            loading = false
        }
    }

    fun closeRollback() {
        target = null
        candidates = null
    }

    fun rollback(d: VDepX) {
        val p = target ?: return
        viewModelScope.launch {
            loading = true
            try {
                vercel.promote(p.vercelId, d.uid)
                note = "Rolled back ${p.name} to ${d.uid.take(8)}"
                closeRollback()
            } catch (e: Exception) {
                note = "Rollback failed: ${e.message?.take(80)}"
            }
            loading = false
        }
    }
}
