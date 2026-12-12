package dev.codeorbit.commander.core

import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

data class VProjects(val projects: List<VProject>?)
data class VProject(val id: String, val name: String, val framework: String?)
data class VDeps(val deployments: List<VDep>?)
data class VDep(val uid: String, val url: String?, val state: String?)
data class VEnvs(val envs: List<VEnv>?)
data class VEnv(val id: String?, val key: String, val target: List<String>?)
data class VEnvBody(
    val key: String,
    val value: String,
    val type: String = "encrypted",
    val target: List<String> = listOf("production", "preview", "development")
)
data class VRedeploy(val name: String, val deploymentId: String, val target: String = "production")

data class SProject(val id: String, val name: String, val region: String?, val status: String?)
data class SKey(val name: String, @SerializedName("api_key") val apiKey: String?)
data class SQuery(val query: String)
data class SSecret(val name: String, val value: String)

data class GUser(val login: String)
data class GRepo(
    @SerializedName("full_name") val fullName: String,
    @SerializedName("private") val isPrivate: Boolean,
    val language: String?
)
data class GRuns(@SerializedName("workflow_runs") val runs: List<GRun>?)
data class GRun(
    val id: Long,
    val name: String?,
    val status: String?,
    val conclusion: String?,
    @SerializedName("head_branch") val branch: String?
)
data class GSecrets(val secrets: List<GSecret>?)
data class GSecret(val name: String)

interface VercelApi {
    @GET("v2/user") suspend fun user(): JsonElement
    @GET("v9/projects") suspend fun projects(): VProjects
    @GET("v6/deployments") suspend fun deployments(@Query("projectId") id: String, @Query("limit") limit: Int = 10): VDeps
    @GET("v9/projects/{id}/env") suspend fun envs(@Path("id") id: String): VEnvs
    @POST("v10/projects/{id}/env") suspend fun setEnv(@Path("id") id: String, @Query("upsert") upsert: String = "true", @Body body: VEnvBody): JsonElement
    @POST("v13/deployments") suspend fun redeploy(@Query("forceNew") force: Int = 1, @Body body: VRedeploy): JsonElement
}

interface SupabaseApi {
    @GET("v1/projects") suspend fun projects(): List<SProject>
    @GET("v1/projects/{ref}/api-keys") suspend fun keys(@Path("ref") ref: String): List<SKey>
    @POST("v1/projects/{ref}/database/query") suspend fun query(@Path("ref") ref: String, @Body body: SQuery): JsonElement
    @POST("v1/projects/{ref}/secrets") suspend fun secrets(@Path("ref") ref: String, @Body body: List<SSecret>): JsonElement
}

interface GitHubApi {
    @GET("user") suspend fun user(): GUser
    @GET("user/repos") suspend fun repos(@Query("per_page") n: Int = 30, @Query("sort") sort: String = "updated"): List<GRepo>
    @GET("repos/{o}/{r}/actions/runs") suspend fun runs(@Path("o") o: String, @Path("r") r: String, @Query("per_page") n: Int = 10): GRuns
    @GET("repos/{o}/{r}/actions/secrets") suspend fun secrets(@Path("o") o: String, @Path("r") r: String): GSecrets
}

class Api(private val store: SecureTokenStore) {
    private fun <T> make(base: String, svc: Service, type: Class<T>, extra: Map<String, String> = emptyMap()): T {
        val http = OkHttpClient.Builder()
            .addInterceptor(Guard.interceptor)
            .addInterceptor(Interceptor { chain ->
                val b = chain.request().newBuilder()
                store.get(svc)?.let { b.header("Authorization", "Bearer $it") }
                extra.forEach { (k, v) -> b.header(k, v) }
                chain.proceed(b.build())
            }).build()
        return Retrofit.Builder().baseUrl(base).client(http)
            .addConverterFactory(GsonConverterFactory.create()).build().create(type)
    }

    val vercel: VercelApi = make("https://api.vercel.com/", Service.VERCEL, VercelApi::class.java)
    val supabase: SupabaseApi = make("https://api.supabase.com/", Service.SUPABASE, SupabaseApi::class.java)
    val github: GitHubApi = make(
        "https://api.github.com/", Service.GITHUB, GitHubApi::class.java,
        mapOf("Accept" to "application/vnd.github+json", "X-GitHub-Api-Version" to "2022-11-28")
    )
}
