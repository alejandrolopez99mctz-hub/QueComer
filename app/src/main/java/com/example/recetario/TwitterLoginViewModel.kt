package com.example.recetario

import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

// El canje continúa si Android gira o recrea la pantalla de acceso.
class TwitterLoginViewModel : ViewModel() {
    enum class Estado { LIBRE, CONECTANDO, COMPLETADO, ERROR }
    val estado = MutableLiveData(Estado.LIBRE)
    fun conectando() = estado.value == Estado.CONECTANDO
    fun limpiarResultado() { estado.value = Estado.LIBRE }

    fun iniciar(url: String, credencial: TwitterOAuth.Credencial) {
        if (conectando()) return
        estado.value = Estado.CONECTANDO
        viewModelScope.launch {
            try {
                val respuesta = withContext(Dispatchers.IO) { canjear(url, credencial) }
                suspendCoroutine<Unit> { continuacion ->
                    FirebaseAuth.getInstance().signInWithCustomToken(respuesta.getString("firebaseToken"))
                        .addOnSuccessListener { continuacion.resume(Unit) }
                        .addOnFailureListener { continuacion.resumeWithException(it) }
                }
                val nombre = respuesta.optString("displayName").take(100)
                if (nombre.isNotBlank()) {
                    suspendCoroutine<Unit> { continuacion ->
                        FirebaseAuth.getInstance().currentUser?.updateProfile(
                            UserProfileChangeRequest.Builder().setDisplayName(nombre).build())
                            ?.addOnCompleteListener { continuacion.resume(Unit) }
                            ?: continuacion.resume(Unit)
                    }
                }
                estado.value = Estado.COMPLETADO
            } catch (cancelado: kotlinx.coroutines.CancellationException) {
                throw cancelado
            } catch (_: Exception) {
                estado.value = Estado.ERROR
            }
        }
    }

    private fun canjear(url: String, credencial: TwitterOAuth.Credencial): JSONObject {
        val conexion = URL(url).openConnection() as HttpsURLConnection
        try {
            conexion.requestMethod = "POST"
            conexion.instanceFollowRedirects = false
            conexion.connectTimeout = 15_000
            conexion.readTimeout = 30_000
            conexion.doOutput = true
            conexion.setRequestProperty("Content-Type", "application/json")
            val cuerpo = JSONObject().put("code", credencial.codigo)
                .put("codeVerifier", credencial.verificador).toString()
            conexion.outputStream.use { it.write(cuerpo.toByteArray(Charsets.UTF_8)) }
            val respuesta = if (conexion.responseCode == 302 || conexion.responseCode == 303) {
                // ContentService entrega su JSON mediante una URL temporal de Google.
                // El código y el verificador se enviaron solo al servicio original.
                val destino = URL(conexion.getHeaderField("Location"))
                check(destino.protocol == "https" && destino.host == "script.googleusercontent.com" &&
                    destino.port in listOf(-1, 443) && destino.userInfo == null)
                val contenido = destino.openConnection() as HttpsURLConnection
                try {
                    contenido.instanceFollowRedirects = false
                    contenido.connectTimeout = 15_000
                    contenido.readTimeout = 30_000
                    check(contenido.responseCode == 200)
                    contenido.inputStream.bufferedReader().use { it.readText() }
                } finally { contenido.disconnect() }
            } else {
                check(conexion.responseCode == 200)
                conexion.inputStream.bufferedReader().use { it.readText() }
            }
            return JSONObject(respuesta).also { check(it.optString("firebaseToken").isNotBlank()) }
        } finally {
            conexion.disconnect()
        }
    }
}
