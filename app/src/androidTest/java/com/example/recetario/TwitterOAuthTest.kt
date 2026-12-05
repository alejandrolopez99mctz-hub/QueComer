package com.example.recetario

import android.net.Uri
import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.security.MessageDigest

class TwitterOAuthTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun pkceS256ValidaEstadoYConsumeElRetornoUnaSolaVez() {
        val oauth = TwitterOAuth(context)
        val solicitud = oauth.crearSolicitud()
        val estado = solicitud.getQueryParameter("state")!!
        val invalido = Uri.parse(TwitterOAuth.RETORNO).buildUpon()
            .appendQueryParameter("state", "ajeno").appendQueryParameter("code", "codigo").build()
        assertThrows(IllegalArgumentException::class.java) { oauth.recibir(invalido) }
        val retorno = invalido.buildUpon().clearQuery()
            .appendQueryParameter("state", estado).appendQueryParameter("code", "codigo").build()
        val credencial = oauth.recibir(retorno)
        val reto = Base64.encodeToString(MessageDigest.getInstance("SHA-256")
            .digest(credencial.verificador.toByteArray(Charsets.US_ASCII)),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        assertEquals("S256", solicitud.getQueryParameter("code_challenge_method"))
        assertEquals(reto, solicitud.getQueryParameter("code_challenge"))
        assertFalse(solicitud.toString().contains(credencial.verificador))
        assertThrows(IllegalArgumentException::class.java) { oauth.recibir(retorno) }
    }

    @Test fun cadaSolicitudEsUnicaYElRetornoRechazaOtrosDestinos() {
        val oauth = TwitterOAuth(context)
        val a = oauth.crearSolicitud()
        val b = oauth.crearSolicitud()
        assertNotEquals(a.getQueryParameter("state"), b.getQueryParameter("state"))
        assertNotEquals(a.getQueryParameter("code_challenge"), b.getQueryParameter("code_challenge"))
        assertFalse(TwitterOAuth.esRetorno(Uri.parse("com.example.recetario://ajeno/x")))
        assertFalse(TwitterOAuth.esRetorno(Uri.parse("com.example.recetario://oauth/x/otro")))
        oauth.cancelar()
    }
}
