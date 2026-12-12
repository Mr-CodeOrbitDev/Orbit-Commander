package dev.codeorbit.commander.core

import android.util.Base64
import com.goterl.lazysodium.LazySodiumAndroid
import com.goterl.lazysodium.SodiumAndroid
import com.goterl.lazysodium.interfaces.Box
import com.google.gson.annotations.SerializedName
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Path

data class GPublicKey(@SerializedName("key_id") val keyId: String, val key: String)
data class GSecretBody(
    @SerializedName("encrypted_value") val encryptedValue: String,
    @SerializedName("key_id") val keyId: String
)

interface GitHubSecretsApi {
    @GET("repos/{o}/{r}/actions/secrets/public-key")
    suspend fun publicKey(@Path("o") o: String, @Path("r") r: String): GPublicKey

    @PUT("repos/{o}/{r}/actions/secrets/{name}")
    suspend fun put(@Path("o") o: String, @Path("r") r: String, @Path("name") name: String, @Body body: GSecretBody): ResponseBody
}

/** GitHub expects secrets encrypted as a libsodium sealed box against the repo public key. */
object Sealed {
    fun seal(message: String, publicKeyBase64: String): String {
        val sodium = LazySodiumAndroid(SodiumAndroid())
        val pk = Base64.decode(publicKeyBase64, Base64.DEFAULT)
        val msg = message.toByteArray(Charsets.UTF_8)
        val out = ByteArray(Box.SEALBYTES + msg.size)
        check(sodium.cryptoBoxSealEasy(out, msg, msg.size.toLong(), pk)) { "Encryption failed" }
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }
}
