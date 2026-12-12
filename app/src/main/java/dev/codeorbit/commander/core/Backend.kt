package dev.codeorbit.commander.core

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import java.io.IOException
import java.util.concurrent.TimeUnit

data class BackendStatus(
    val vercel: Boolean,
    val supabase: Boolean,
    val github: Boolean,
    val anthropic: Boolean,
    val readOnly: Boolean
)

interface BackendApi {
    @GET("api/status") suspend fun status(): BackendStatus
}

/**
 * Every request is built against a placeholder host, then sent to the configured backend
 * with the Commander key. Provider tokens never exist on the phone.
 */
object Backend {
    private const val PLACEHOLDER = "https://backend.invalid/"

    private fun redirect(store: SecureTokenStore) = Interceptor { chain ->
        val req = chain.request()
        val target = store.backendUrl()?.toHttpUrlOrNull()
            ?: throw IOException("Backend is not set up. Open Settings, Backend.")
        val url = req.url.newBuilder().scheme(target.scheme).host(target.host).port(target.port).build()
        val b = req.newBuilder().url(url)
        store.appKey()?.let { b.header("Authorization", "Bearer $it") }
        chain.proceed(b.build())
    }

    private fun client(store: SecureTokenStore, timeoutSeconds: Long): OkHttpClient =
        OkHttpClient.Builder()
            .readTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .addInterceptor(redirect(store))
            .addInterceptor(Guard.interceptor)
            .build()

    fun <T> create(store: SecureTokenStore, provider: String, type: Class<T>, timeoutSeconds: Long = 30): T =
        Retrofit.Builder().baseUrl("${PLACEHOLDER}api/$provider/").client(client(store, timeoutSeconds))
            .addConverterFactory(GsonConverterFactory.create()).build().create(type)

    fun statusApi(store: SecureTokenStore): BackendApi =
        Retrofit.Builder().baseUrl(PLACEHOLDER).client(client(store, 30))
            .addConverterFactory(GsonConverterFactory.create()).build().create(BackendApi::class.java)
}
