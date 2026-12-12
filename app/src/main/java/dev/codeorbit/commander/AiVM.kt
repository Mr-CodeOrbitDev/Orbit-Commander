package dev.codeorbit.commander

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.codeorbit.commander.core.*
import kotlinx.coroutines.launch

private const val SYSTEM = "You help a developer manage Vercel, Supabase and GitHub projects from a phone. " +
    "Be concise and practical. Never ask for or repeat secrets or tokens. " +
    "You cannot run actions yourself; suggest steps the user can take in the app.\n\nLinked projects:\n"

class AiVM(app: Application) : AndroidViewModel(app) {
    private val store = SecureTokenStore(app)
    private val api = buildAiApi(store)

    var hasKey by mutableStateOf(store.secret("anthropic") != null)
    var chat by mutableStateOf(listOf<AMsg>())
    var thinking by mutableStateOf(false)

    fun saveKey(k: String) {
        store.putSecret("anthropic", k.trim())
        hasKey = true
    }

    fun removeKey() {
        store.clearSecret("anthropic")
        hasKey = false
        chat = emptyList()
    }

    fun clearChat() {
        chat = emptyList()
    }

    fun send(text: String, projects: String) {
        if (text.isBlank() || thinking) return
        chat = chat + AMsg("user", text.trim())
        thinking = true
        viewModelScope.launch {
            val reply = try {
                api.send(AReq(AI_MODEL, 1024, SYSTEM + projects, chat)).content.orEmpty()
                    .mapNotNull { it.text }.joinToString("\n").ifBlank { "(empty reply)" }
            } catch (e: Exception) {
                "Request failed: ${e.message?.take(120)}"
            }
            chat = chat + AMsg("assistant", reply)
            thinking = false
        }
    }
}
