package com.example.recetario

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Comprueba SQLite y los avisos del sistema sin depender de la respuesta de TheMealDB. */
@RunWith(AndroidJUnit4::class)
class NotificacionesTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val manager get() = context.getSystemService(NotificationManager::class.java)
    private val id = 99999991L
    private var avisosAntes = true

    @Before fun preparar() {
        avisosAntes = Notificaciones.activadas(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        Notificaciones.establecerActivadas(context, true)
        Notificaciones.crearCanal(context)
        manager.cancelAll()
        DatabaseHelper(context).use { it.eliminarRecetaFavorita(id) }
    }

    @After fun limpiar() {
        manager.cancelAll()
        DatabaseHelper(context).use { it.eliminarRecetaFavorita(id) }
        Notificaciones.establecerActivadas(context, avisosAntes)
    }

    private fun abrirDetalle(): ActivityScenario<DetailsActivity> = ActivityScenario.launch(
        Intent(context, DetailsActivity::class.java)
            .putExtra(DetailsActivity.EXTRA_ID_RECETA, id.toString())
            .putExtra(DetailsActivity.EXTRA_NOMBRE_RECETA, "Receta de prueba")
    )

    private fun esperarAviso() {
        val limite = android.os.SystemClock.elapsedRealtime() + 5000
        while (manager.activeNotifications.isEmpty() && android.os.SystemClock.elapsedRealtime() < limite) {
            android.os.SystemClock.sleep(50)
        }
        assertEquals(1, manager.activeNotifications.size)
    }

    @Test fun soloGuardarEnSqliteEnviaNotificacion() {
        abrirDetalle().use { detalle ->
            detalle.onActivity { it.findViewById<ImageButton>(R.id.btnFavorito).performClick() }
            esperarAviso()
            val aviso = manager.activeNotifications.single()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                assertEquals(Notificaciones.CANAL_ID, aviso.notification.channelId)
            }
            assertEquals("QueComer", aviso.notification.extras.getString(Notification.EXTRA_TITLE))
            assertTrue(aviso.notification.extras.getString(Notification.EXTRA_TEXT)!!.contains("Receta de prueba"))
            assertNotNull(aviso.notification.contentIntent)
            DatabaseHelper(context).use { assertTrue(it.existeRecetaFavorita(id)) }
            detalle.onActivity { it.findViewById<ImageButton>(R.id.btnFavorito).performClick() }
            DatabaseHelper(context).use { assertFalse(it.existeRecetaFavorita(id)) }
            assertEquals(1, manager.activeNotifications.size)
            assertEquals(Notificaciones.NOTIFICACION_ID, manager.activeNotifications.single().id)
            assertEquals(aviso.postTime, manager.activeNotifications.single().postTime)

        }
    }

    @Test fun desactivarAvisosConservaElGuardado() {
        Notificaciones.establecerActivadas(context, false)
        abrirDetalle().use { detalle ->
            detalle.onActivity { it.findViewById<ImageButton>(R.id.btnFavorito).performClick() }
            DatabaseHelper(context).use { assertTrue(it.existeRecetaFavorita(id)) }
            assertTrue(manager.activeNotifications.isEmpty())
        }
    }

    @Test fun falloDeInsercionNoNotifica() {
        abrirDetalle().use { detalle ->
            // Otro guardado posterior a la lectura inicial produce un conflicto UNIQUE real.
            DatabaseHelper(context).use { assertTrue(it.guardarRecetaFavorita(id, "Existente", "")) }
            detalle.onActivity { it.findViewById<ImageButton>(R.id.btnFavorito).performClick() }
            assertTrue(manager.activeNotifications.isEmpty())
        }
    }

    @Test fun preferenciaPersisteAlRecrearPantalla() {
        ActivityScenario.launch(NotificacionesActivity::class.java).use { pantalla ->
            pantalla.onActivity { it.findViewById<SwitchCompat>(R.id.switchNotificaciones).isChecked = false }
            pantalla.recreate()
            pantalla.onActivity {
                assertFalse(it.findViewById<SwitchCompat>(R.id.switchNotificaciones).isChecked)
                assertEquals(it.getString(R.string.notificaciones_desactivadas),
                    it.findViewById<TextView>(R.id.tvEstadoNotificaciones).text.toString())
            }
        }
    }

    @Test fun tocarAvisoAbreLaRecetaGuardada() {
        Notificaciones.mostrarRecetaGuardada(context, id.toString(), "Receta de prueba", "")
        esperarAviso()
        val monitor = instrumentation.addMonitor(DetailsActivity::class.java.name, null, false)
        try {
            manager.activeNotifications.single().notification.contentIntent.send()
            val detalle = instrumentation.waitForMonitorWithTimeout(monitor, 5000) as? DetailsActivity
            assertNotNull(detalle)
            assertEquals(id.toString(), detalle!!.intent.getStringExtra(DetailsActivity.EXTRA_ID_RECETA))
            instrumentation.runOnMainSync { detalle.finish() }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }
}
