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
    private val backend = Backend.statusApi(store)

    var backendUrl by mutableStateOf(store.backendUrl().orEmpty())
    var hasBackend by mutableStateOf(store.appKey() != null)
    var backendNote by mutableStateOf<String?>(null)
    var serverReadOnly by mutableStateOf(false)
    var aiConfigured by mutableStateOf(false)
    var connected by mutableStateOf(setOf<Service>())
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

    init { if (hasBackend) refreshBackend() }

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

    // Backend connection
    fun saveBackend(url: String, key: String) {
        store.saveBackend(url, key)
        backendUrl = store.backendUrl().orEmpty()
        hasBackend = true
        refreshBackend()
    }

    fun refreshBackend() {
        go("Backend", { backend.status() }, fail = { backendNote = "Could not reach the backend. Check the address and the key." }) { s ->
            connected = setOfNotNull(
                Service.VERCEL.takeIf { s.vercel },
                Service.SUPABASE.takeIf { s.supabase },
                Service.GITHUB.takeIf { s.github }
            )
            aiConfigured = s.anthropic
            serverReadOnly = s.readOnly
            backendNote = null
            connected.forEach { load(it) }
        }
    }

    fun clearBackend() {
        store.clearBackend()
        hasBackend = false
        backendUrl = ""
        backendNote = null
        serverReadOnly = false
        aiConfigured = false
        connected = emptySet()
        vProjects = emptyList(); vDeps = emptyList(); vEnvs = emptyList()
        sProjects = emptyList(); sTables = emptyList(); sKeys = emptyList(); sqlOut = ""
        gRepos = emptyList(); gRuns = emptyList(); gSecrets = emptyList()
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
}
