package com.example.recetario

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.graphics.Bitmap
import android.os.Build
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class FavoritesTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val id = 9000000001L
    private val nombre = "Tacos de prueba"
    private var preferencia = true
    private val manager get() = context.getSystemService(NotificationManager::class.java)

    @Before fun preparar() {
        preferencia = Notificaciones.activadas(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        Notificaciones.establecerActivadas(context, true)
        manager.cancelAll()
        DatabaseHelper(context).use {
            it.eliminarRecetaFavorita(id)
            assertTrue(it.guardarRecetaFavorita(id, nombre, ""))
        }
    }

    @After fun limpiar() {
        DatabaseHelper(context).use { it.eliminarRecetaFavorita(id) }
        manager.cancelAll()
        Notificaciones.establecerActivadas(context, preferencia)
    }

    private fun tarjeta(activity: FavoritesActivity): View =
        (0 until activity.findViewById<LinearLayout>(R.id.contenedorFavoritos).childCount)
            .map { activity.findViewById<LinearLayout>(R.id.contenedorFavoritos).getChildAt(it) }
            .single { it.findViewById<TextView>(R.id.tvNombreFavorito).text.toString() == nombre }

    @Test fun consultaDevuelveIdRealNombreEImagenYLaListaPersiste() {
        DatabaseHelper(context).use {
            val receta = it.obtenerRecetasFavoritas().single { it.idReceta == id }
            assertEquals(nombre, receta.nombre)
            assertEquals("", receta.imagen)
        }
        ActivityScenario.launch(FavoritesActivity::class.java).use { pantalla ->
            pantalla.onActivity { assertNotNull(tarjeta(it)) }
            pantalla.recreate()
            pantalla.onActivity { assertNotNull(tarjeta(it)) }
        }
    }

    @Test fun quitarRequiereConfirmacionYNoEnviaAviso() {
        ActivityScenario.launch(FavoritesActivity::class.java).use { pantalla ->
            pantalla.onActivity { tarjeta(it).findViewById<Button>(R.id.btnQuitarFavorito).performClick() }
            onView(withId(android.R.id.button2)).inRoot(isDialog()).perform(click())
            DatabaseHelper(context).use { assertTrue(it.existeRecetaFavorita(id)) }
            assertTrue(manager.activeNotifications.isEmpty())
            pantalla.onActivity { tarjeta(it).findViewById<Button>(R.id.btnQuitarFavorito).performClick() }
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click())
            DatabaseHelper(context).use { assertFalse(it.existeRecetaFavorita(id)) }
            pantalla.onActivity {
                val lista = it.findViewById<LinearLayout>(R.id.contenedorFavoritos)
                assertEquals(0, lista.childCount)
                assertEquals(it.getString(R.string.sin_guardados),
                    it.findViewById<TextView>(R.id.tvEstadoFavoritos).text.toString())
            }
            assertTrue(manager.activeNotifications.isEmpty())

        }
    }

    @Test fun abrirDetalleUsaIdRealYRefrescaListaAlVolver() {
        val monitor = instrumentation.addMonitor(DetailsActivity::class.java.name, null, false)
        try {
            ActivityScenario.launch(FavoritesActivity::class.java).use { pantalla ->
                pantalla.onActivity { tarjeta(it).findViewById<Button>(R.id.btnVerFavorito).performClick() }
                val detalle = instrumentation.waitForMonitorWithTimeout(monitor, 5000) as DetailsActivity
                assertEquals(id.toString(), detalle.intent.getStringExtra(DetailsActivity.EXTRA_ID_RECETA))
                assertEquals(nombre, detalle.intent.getStringExtra(DetailsActivity.EXTRA_NOMBRE_RECETA))
                instrumentation.runOnMainSync {
                    DatabaseHelper(context).use { it.eliminarRecetaFavorita(id) }
                    detalle.finish()
                }
                instrumentation.waitForIdleSync()
                pantalla.onActivity {
                    assertEquals(0, it.findViewById<LinearLayout>(R.id.contenedorFavoritos).childCount)
                }
            }
        } finally { instrumentation.removeMonitor(monitor) }
    }

    @Test fun perfilAbreFavoritos() {
        val monitor = instrumentation.addMonitor(FavoritesActivity::class.java.name, null, false)
        try {
            ActivityScenario.launch(PerfilActivity::class.java).use { perfil ->
                perfil.onActivity { it.findViewById<Button>(R.id.btnFavoritos).performClick() }
                val favoritos = instrumentation.waitForMonitorWithTimeout(monitor, 5000) as FavoritesActivity
                instrumentation.waitForIdleSync()
                instrumentation.runOnMainSync { assertNotNull(tarjeta(favoritos)) }
                onView(withId(R.id.tvEstadoFavoritos)).check(matches(isDisplayed()))
                val salida = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
                if (salida != null) {
                    File(salida).mkdirs()
                    instrumentation.uiAutomation.takeScreenshot()?.let { imagen ->
                        File(salida, "favoritos.png").outputStream().use {
                            imagen.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        imagen.recycle()
                    }
                }
                instrumentation.runOnMainSync { favoritos.finish() }
            }
        } finally { instrumentation.removeMonitor(monitor) }
    }
}
