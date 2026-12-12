package dev.codeorbit.commander.core

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

enum class Service(val label: String) {
    VERCEL("Vercel"),
    SUPABASE("Supabase"),
    GITHUB("GitHub")
}

/**
 * The phone keeps only the backend address and the Commander key (AES-256 encrypted).
 * Vercel, Supabase, GitHub and Anthropic tokens live on the backend.
 */
class SecureTokenStore(ctx: Context) {
    private val prefs = EncryptedSharedPreferences.create(
        ctx,
        "commander_tokens",
        MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    init {
        // Earlier builds stored provider tokens on the phone; remove any that are left.
        val e = prefs.edit()
        Service.values().forEach { e.remove(it.name) }
        e.remove("secret:anthropic").apply()
    }

    fun backendUrl(): String? = prefs.getString("backend_url", null)
    fun appKey(): String? = prefs.getString("app_key", null)

    fun saveBackend(url: String, key: String) {
        prefs.edit().putString("backend_url", url.trim().trimEnd('/')).putString("app_key", key.trim()).apply()
    }

    fun clearBackend() {
        prefs.edit().remove("backend_url").remove("app_key").apply()
    }
}
