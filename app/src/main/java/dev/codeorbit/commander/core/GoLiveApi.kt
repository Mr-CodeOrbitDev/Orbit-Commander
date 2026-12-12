package dev.codeorbit.commander.core

import com.google.gson.JsonElement
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** A GitHub repo, a Vercel project and (optionally) a Supabase project linked as one app. */
data class LinkedProject(
    val id: String,
    val name: String,
    val repo: String,
    val vercelId: String,
    val vercelName: String,
    val supabaseRef: String?
)

data class VGit(val type: String, val repo: String)
data class VCreate(val name: String, val gitRepository: VGit)
data class VGitSource(val type: String, val org: String, val repo: String, val ref: String)
data class VGitDeploy(val name: String, val project: String, val gitSource: VGitSource, val target: String = "production")

/** Deployment with creation time, used for the rollback list. */
data class VDepX(val uid: String, val url: String?, val state: String?, val created: Long?)
data class VDepsX(val deployments: List<VDepX>?)

interface GoLiveVercel {
    @POST("v11/projects") suspend fun create(@Body body: VCreate): VProject
    @POST("v10/projects/{id}/env") suspend fun setEnv(@Path("id") id: String, @Query("upsert") upsert: String = "true", @Body body: VEnvBody): JsonElement
    @POST("v13/deployments") suspend fun deploy(@Query("forceNew") force: Int = 1, @Body body: VGitDeploy): JsonElement
    @GET("v6/deployments") suspend fun deployments(@Query("projectId") id: String, @Query("limit") limit: Int = 1): VDeps
    @GET("v6/deployments") suspend fun productionDeployments(@Query("projectId") id: String, @Query("target") target: String = "production", @Query("limit") limit: Int = 10): VDepsX
    @POST("v10/projects/{project}/promote/{deployment}") suspend fun promote(@Path("project") project: String, @Path("deployment") deployment: String): ResponseBody
}

fun <T> buildApi(
    store: SecureTokenStore,
    base: String,
    svc: Service,
    type: Class<T>,
    extra: Map<String, String> = emptyMap()
): T {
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
