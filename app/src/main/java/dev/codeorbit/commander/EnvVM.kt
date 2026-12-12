package dev.codeorbit.commander

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.codeorbit.commander.core.*
import kotlinx.coroutines.launch

data class EnvResult(val key: String, val target: String, val ok: Boolean, val note: String = "")

/** Parses KEY=value lines; ignores comments and blank lines, strips quotes and `export`. */
fun parseEnvText(t: String): List<Pair<String, String>> =
    t.lines().map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains("=") }
        .map {
            val i = it.indexOf('=')
            it.substring(0, i).trim().removePrefix("export ").trim() to
                it.substring(i + 1).trim().trim { c -> c == '"' || c.code == 39 }
        }
        .filter { it.first.isNotEmpty() }

class EnvVM(app: Application) : AndroidViewModel(app) {
    private val store = SecureTokenStore(app)
    private val vercel = buildApi(store, "https://api.vercel.com/", Service.VERCEL, GoLiveVercel::class.java)
    private val supabase = buildApi(store, "https://api.supabase.com/", Service.SUPABASE, SupabaseApi::class.java)
    private val github = buildApi(
        store, "https://api.github.com/", Service.GITHUB, GitHubSecretsApi::class.java,
        mapOf("Accept" to "application/vnd.github+json", "X-GitHub-Api-Version" to "2022-11-28")
    )

    var results by mutableStateOf(listOf<EnvResult>())
    var running by mutableStateOf(false)

    private suspend fun attempt(key: String, target: String, block: suspend () -> Any?): EnvResult =
        try {
            block()
            EnvResult(key, target, true)
        } catch (e: Throwable) {
            EnvResult(key, target, false, e.message.orEmpty().take(90))
        }

    /** Pushes every variable to each chosen service. A null target means that service is skipped. */
    fun sync(
        vars: List<Pair<String, String>>,
        vercelProject: String?,
        vercelTargets: List<String>,
        supabaseRef: String?,
        repo: String?
    ) {
        viewModelScope.launch {
            running = true
            results = emptyList()
            var publicKey: GPublicKey? = null
            var keyError: String? = null
            if (repo != null) {
                try {
                    val (o, r) = repo.split("/")
                    publicKey = github.publicKey(o, r)
                } catch (e: Exception) {
                    keyError = e.message?.take(90)
                }
            }
            for ((k, v) in vars) {
                if (vercelProject != null) {
                    results = results + attempt(k, "Vercel") { vercel.setEnv(vercelProject, body = VEnvBody(k, v, target = vercelTargets)) }
                }
                if (supabaseRef != null) {
                    results = results + attempt(k, "Supabase") { supabase.secrets(supabaseRef, listOf(SSecret(k, v))) }
                }
                if (repo != null) {
                    val pk = publicKey
                    if (pk == null) {
                        results = results + EnvResult(k, "GitHub", false, keyError ?: "No public key")
                    } else {
                        val (o, r) = repo.split("/")
                        results = results + attempt(k, "GitHub") { github.put(o, r, k, GSecretBody(Sealed.seal(v, pk.key), pk.keyId)) }
                    }
                }
            }
            running = false
        }
    }
}
