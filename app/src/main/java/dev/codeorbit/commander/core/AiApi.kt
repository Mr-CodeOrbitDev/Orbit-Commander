package dev.codeorbit.commander.core

import com.google.gson.annotations.SerializedName
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

const val AI_MODEL = "claude-sonnet-5-5"

data class AMsg(val role: String, val content: String)
data class AReq(
    val model: String,
    @SerializedName("max_tokens") val maxTokens: Int,
    val system: String,
    val messages: List<AMsg>
)
data class ABlock(val type: String?, val text: String?)
data class AResp(val content: List<ABlock>?)

interface AnthropicApi {
    @POST("v1/messages") suspend fun send(@Body body: AReq): AResp
}

fun buildAiApi(store: SecureTokenStore): AnthropicApi {
    val http = OkHttpClient.Builder()
        .readTimeout(60, TimeUnit.SECONDS)
        .addInterceptor(Interceptor { chain ->
            val b = chain.request().newBuilder().header("anthropic-version", "2023-06-01")
            store.secret("anthropic")?.let { b.header("x-api-key", it) }
            chain.proceed(b.build())
        }).build()
    return Retrofit.Builder().baseUrl("https://api.anthropic.com/").client(http)
        .addConverterFactory(GsonConverterFactory.create()).build().create(AnthropicApi::class.java)
}
