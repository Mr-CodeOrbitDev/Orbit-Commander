package dev.codeorbit.commander

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import dev.codeorbit.commander.core.*
import kotlinx.coroutines.launch
import java.util.UUID

/** state: 0 running, 1 done, 2 failed */
data class Step(val text: String, val state: Int, val note: String = "")

class ProjectsVM(app: Application) : AndroidViewModel(app) {
    private val store = SecureTokenStore(app)
    private val vercel = buildApi(store, "https://api.vercel.com/", Service.VERCEL, GoLiveVercel::class.java)
    private val supabase = buildApi(store, "https://api.supabase.com/", Service.SUPABASE, SupabaseApi::class.java)
    private val github = buildApi(
        store, "https://api.github.com/", Service.GITHUB, GitHubApi::class.java,
        mapOf("Accept" to "application/vnd.github+json", "X-GitHub-Api-Version" to "2022-11-28")
    )
    private val prefs = app.getSharedPreferences("projects", Context.MODE_PRIVATE)
    private val gson = Gson()

    var projects by mutableStateOf(readAll())
    var log by mutableStateOf(listOf<Step>())
    var running by mutableStateOf(false)
    var done by mutableStateOf(false)
    var status by mutableStateOf(mapOf<String, String>())

    private fun readAll(): List<LinkedProject> = try {
        gson.fromJson(prefs.getString("list", "[]"), Array<LinkedProject>::class.java).toList()
    } catch (e: Exception) {
        emptyList()
    }

    private fun save(list: List<LinkedProject>) {
        projects = list
        prefs.edit().putString("list", gson.toJson(list)).apply()
    }

    fun remove(p: LinkedProject) = save(projects - p)

    fun resetWizard() {
        log = emptyList()
        done = false
    }

    private suspend fun <T> step(text: String, block: suspend () -> T): T {
        log = log + Step(text, 0)
        try {
            val r = block()
            log = log.dropLast(1) + Step(text, 1)
            return r
        } catch (e: Exception) {
            log = log.dropLast(1) + Step(text, 2, e.message.orEmpty().take(120))
            throw e
        }
    }

    private fun parseEnv(t: String): List<Pair<String, String>> =
        t.lines().map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains("=") }
            .map {
                val i = it.indexOf('=')
                it.substring(0, i).trim().removePrefix("export ").trim() to
                    it.substring(i + 1).trim().trim { c -> c == '"' || c.code == 39 }
            }
            .filter { it.first.isNotEmpty() }

    /** Create the Vercel project from the repo, wire env vars (and Supabase), then deploy. */
    fun goLive(name: String, repo: String, supa: SProject?, envText: String, branch: String = "main") {
        viewModelScope.launch {
            running = true
            done = false
            log = emptyList()
            try {
                val p = step("Create Vercel project") { vercel.create(VCreate(name, VGit("github", repo))) }
                val vars = parseEnv(envText).toMutableList()
                if (supa != null) {
                    val anon = step("Read Supabase API keys") {
                        supabase.keys(supa.id).firstOrNull { it.name == "anon" }?.apiKey
                    }
                    val url = "https://${supa.id}.supabase.co"
                    vars += listOf("SUPABASE_URL" to url, "NEXT_PUBLIC_SUPABASE_URL" to url)
                    if (anon != null) {
                        vars += listOf("SUPABASE_ANON_KEY" to anon, "NEXT_PUBLIC_SUPABASE_ANON_KEY" to anon)
                    }
                }
                if (vars.isNotEmpty()) {
                    step("Set ${vars.size} environment variables") {
                        vars.forEach { (k, v) -> vercel.setEnv(p.id, body = VEnvBody(k, v)) }
                    }
                }
                val (org, rep) = repo.split("/")
                step("Deploy to production") {
                    vercel.deploy(body = VGitDeploy(p.name, p.id, VGitSource("github", org, rep, branch)))
                }
                save(projects + LinkedProject(UUID.randomUUID().toString(), name, repo, p.id, p.name, supa?.id))
                done = true
            } catch (e: Exception) {
                // the failed step is already shown in the log
            }
            running = false
        }
    }

    fun refresh(p: LinkedProject) {
        viewModelScope.launch {
            val m = mutableMapOf<String, String>()
            m["${p.id}:v"] = try {
                vercel.deployments(p.vercelId).deployments?.firstOrNull()?.state ?: "none"
            } catch (e: Exception) { "unavailable" }
            m["${p.id}:g"] = try {
                val (o, r) = p.repo.split("/")
                val run = github.runs(o, r, 1).runs?.firstOrNull()
                run?.conclusion ?: run?.status ?: "no runs"
            } catch (e: Exception) { "unavailable" }
            if (p.supabaseRef != null) {
                m["${p.id}:s"] = try {
                    supabase.projects().firstOrNull { it.id == p.supabaseRef }?.status ?: "not found"
                } catch (e: Exception) { "unavailable" }
            }
            status = status + m
        }
    }
}
