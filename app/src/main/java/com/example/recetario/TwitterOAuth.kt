package com.example.recetario

import android.content.Context
import android.net.Uri
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

// OAuth 2.0 para apps nativas: el navegador recibe el reto, nunca el verificador.
class TwitterOAuth(private val context: Context) {
    private val preferencias = context.getSharedPreferences("twitter_oauth", Context.MODE_PRIVATE)

    data class Credencial(val codigo: String, val verificador: String)

    fun crearSolicitud(): Uri {
        val verificador = aleatorio()
        val estado = aleatorio()
        val reto = base64(MessageDigest.getInstance("SHA-256")
            .digest(verificador.toByteArray(Charsets.US_ASCII)))
        check(preferencias.edit().putString("verificador", verificador)
            .putString("estado", estado).putLong("fecha", System.currentTimeMillis()).commit())
        return Uri.parse("https://x.com/i/oauth2/authorize").buildUpon()
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("client_id", context.getString(R.string.twitter_client_id))
            .appendQueryParameter("redirect_uri", RETORNO)
            .appendQueryParameter("scope", "tweet.read users.read")
            .appendQueryParameter("state", estado)
            .appendQueryParameter("code_challenge", reto)
            .appendQueryParameter("code_challenge_method", "S256").build()
    }

    fun recibir(uri: Uri): Credencial {
        require(esRetorno(uri))
        val estado = preferencias.getString("estado", null)
        val recibido = uri.getQueryParameter("state")
        // Un enlace ajeno no debe cancelar la solicitud legítima pendiente.
        require(estado != null && recibido != null && MessageDigest.isEqual(
            estado.toByteArray(Charsets.UTF_8), recibido.toByteArray(Charsets.UTF_8)))
        val fecha = preferencias.getLong("fecha", 0)
        val verificador = preferencias.getString("verificador", null)
        cancelar() // Cada retorno válido se procesa una sola vez, incluso si se canceló.
        require(System.currentTimeMillis() - fecha in 0..600_000)
        require(uri.getQueryParameter("error") == null)
        val codigo = uri.getQueryParameter("code")
        require(!codigo.isNullOrBlank() && codigo.length <= 4096 && verificador != null)
        return Credencial(codigo, verificador)
    }

    fun cancelar() { preferencias.edit().clear().commit() }

    private fun aleatorio(): String = base64(ByteArray(32).also { SecureRandom().nextBytes(it) })
    private fun base64(bytes: ByteArray): String = Base64.encodeToString(bytes,
        Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

    companion object {
        const val RETORNO = "com.example.recetario://oauth/x"
        fun esRetorno(uri: Uri): Boolean = uri.scheme == "com.example.recetario" &&
            uri.host == "oauth" && uri.path == "/x" && uri.port == -1 && uri.userInfo == null
    }
}
