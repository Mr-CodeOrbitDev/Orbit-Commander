package dev.codeorbit.commander.core

import com.google.gson.annotations.SerializedName
import retrofit2.http.Body
import retrofit2.http.POST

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

/** The Anthropic key lives on the backend; the phone only talks to the backend. */
fun buildAiApi(store: SecureTokenStore): AnthropicApi =
    Backend.create(store, "anthropic", AnthropicApi::class.java, 60)
