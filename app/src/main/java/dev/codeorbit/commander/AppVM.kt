package dev.codeorbit.commander

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import dev.codeorbit.commander.core.*
import kotlinx.coroutines.launch

class AppVM(app: Application) : AndroidViewModel(app) {
    private val store = SecureTokenStore(app)
    private val api = Api(store)

    var connected by mutableStateOf(Service.values().filter { store.get(it) != null }.toSet())
    var busy by mutableStateOf<String?>(null)
    var msg by mutableStateOf<String?>(null)

    var vProjects by mutableStateOf(listOf<VProject>())
    var vSel by mutableIntStateOf(0)
    var vDeps by mutableStateOf(listOf<VDep>())
    var vEnvs by mutableStateOf(listOf<VEnv>())

    var sProjects by mutableStateOf(listOf<SProject>())
    var sSel by mutableIntStateOf(0)
    var sTables by mutableStateOf(listOf<String>())
    var sKeys by mutableStateOf(listOf<SKey>())
    var sqlOut by mutableStateOf("")

    var gRepos by mutableStateOf(listOf<GRepo>())
    var gSel by mutableIntStateOf(0)
    var gRuns by mutableStateOf(listOf<GRun>())
    var gSecrets by mutableStateOf(listOf<GSecret>())

    var syncOut by mutableStateOf(listOf<Pair<Service, String>>())

    init { connected.forEach { load(it) } }

    private fun <T> go(label: String, block: suspend () -> T, fail: () -> Unit = {}, ok: (T) -> Unit = {}) {
        viewModelScope.launch {
            busy = label
            try {
                ok(block())
            } catch (e: Exception) {
                fail()
                msg = "$label failed: ${e.message?.take(90)}"
            } finally {
                busy = null
            }
        }
    }

    fun connect(s: Service, token: String) {
        store.put(s, token.trim())
        go(s.label, {
            when (s) {
                Service.VERCEL -> api.vercel.user()
                Service.SUPABASE -> api.supabase.projects()
                Service.GITHUB -> api.github.user()
            }
        }, fail = { store.clear(s) }) {
            connected = connected + s
            msg = "${s.label} connected"
            load(s)
        }
    }

    fun disconnect(s: Service) {
        store.clear(s)
        connected = connected - s
    }

    private fun load(s: Service) = when (s) {
        Service.VERCEL -> loadVercel()
        Service.SUPABASE -> loadSupabase()
        Service.GITHUB -> loadGitHub()
    }

    // Vercel
    private fun loadVercel() = go("Vercel", { api.vercel.projects().projects.orEmpty() }) { vProjects = it; vSelect(0) }

    fun vSelect(i: Int) {
        vSel = i
        val p = vProjects.getOrNull(i) ?: return
        go("Deployments", { api.vercel.deployments(p.id).deployments.orEmpty() }) { vDeps = it }
        go("Env vars", { api.vercel.envs(p.id).envs.orEmpty() }) { vEnvs = it }
    }

    fun redeploy() {
        val p = vProjects.getOrNull(vSel) ?: return
        val d = vDeps.firstOrNull() ?: run { msg = "No deployment to redeploy"; return }
        go("Redeploy", { api.vercel.redeploy(body = VRedeploy(p.name, d.uid)) }) {
            msg = "Redeploy started for ${p.name}"
            vSelect(vSel)
        }
    }

    // Supabase
    private fun loadSupabase() = go("Supabase", { api.supabase.projects() }) { sProjects = it; sSelect(0) }

    fun sSelect(i: Int) {
        sSel = i
        val p = sProjects.getOrNull(i) ?: return
        val q = "select table_name from information_schema.tables where table_schema = 'public' order by 1"
        go("Tables", { api.supabase.query(p.id, SQuery(q)) }) { r ->
            sTables = (r as? JsonArray)?.map { it.asJsonObject.get("table_name").asString }.orEmpty()
        }
        go("API keys", { api.supabase.keys(p.id) }) { sKeys = it }
    }

    fun runSql(q: String) {
        val p = sProjects.getOrNull(sSel) ?: return
        val head = q.trimStart().lowercase()
        if (head.startsWith("drop") || head.startsWith("truncate")) {
            msg = "Blocked: destructive statement"
            return
        }
        go("SQL", { api.supabase.query(p.id, SQuery(q)) }) {
            sqlOut = GsonBuilder().setPrettyPrinting().create().toJson(it)
        }
    }

    // GitHub
    private fun loadGitHub() = go("GitHub", { api.github.repos() }) { gRepos = it; gSelect(0) }

    fun gSelect(i: Int) {
        gSel = i
        val repo = gRepos.getOrNull(i) ?: return
        val (o, r) = repo.fullName.split("/")
        go("Actions", { api.github.runs(o, r).runs.orEmpty() }) { gRuns = it }
        go("Secrets", { api.github.secrets(o, r).secrets.orEmpty() }) { gSecrets = it }
    }

    // Env sync
    fun sync(key: String, value: String, targets: Set<Service>) {
        viewModelScope.launch {
            busy = "sync"
            val out = mutableListOf<Pair<Service, String>>()
            for (t in targets) {
                out += try {
                    when (t) {
                        Service.VERCEL -> {
                            val p = vProjects.getOrNull(vSel) ?: error("Select a Vercel project")
                            api.vercel.setEnv(p.id, body = VEnvBody(key, value))
                        }
                        Service.SUPABASE -> {
                            val p = sProjects.getOrNull(sSel) ?: error("Select a Supabase project")
                            api.supabase.secrets(p.id, listOf(SSecret(key, value)))
                        }
                        Service.GITHUB -> error("GitHub secrets sync is coming next")
                    }
                    t to "Synced"
                } catch (e: Exception) {
                    t to "Failed: ${e.message?.take(80)}"
                }
            }
            syncOut = out
            busy = null
        }
    }
}
