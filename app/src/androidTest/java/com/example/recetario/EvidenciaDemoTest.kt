package com.example.recetario

import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.firebase.auth.FirebaseAuth
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Recorrido grabable de la app real. Se ejecuta con el argumento demo=true. */
@RunWith(AndroidJUnit4::class)
class EvidenciaDemoTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val context = inst.targetContext
    private val salida get() = File(context.getExternalFilesDir(null), "evidencia_ei_v2").apply { mkdirs() }
    private val reloj = SystemClock.elapsedRealtime()

    private fun comando(texto: String) {
        val descriptor = inst.uiAutomation.executeShellCommand(texto)
        android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
    }

    private fun foto(nombre: String, pausa: Long = 2500) {
        inst.waitForIdleSync()
        SystemClock.sleep(700)
        val imagen = inst.uiAutomation.takeScreenshot()
        File(salida, "$nombre.png").outputStream().use { imagen.compress(Bitmap.CompressFormat.PNG, 100, it) }
        imagen.recycle()
        File(salida, "eventos.txt").appendText("${(SystemClock.elapsedRealtime()-reloj)/1000.0}\t$nombre\n")
        SystemClock.sleep(pausa)
    }

    private fun esperar(condicion: () -> Boolean) {
        val hasta = SystemClock.elapsedRealtime() + 30000
        while (SystemClock.elapsedRealtime() < hasta) {
            var cumple = false
            inst.runOnMainSync { cumple = condicion() }
            if (cumple) return
            SystemClock.sleep(200)
        }
        fail("No se obtuvo el estado esperado para la demostración")
    }

    private fun abrir(clase: Class<out android.app.Activity>): android.app.Activity {
        val monitor = inst.addMonitor(clase.name, null, false)
        try {
            context.startActivity(Intent(context, clase).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return inst.waitForMonitorWithTimeout(monitor, 10000) ?: error("No abrió ${clase.simpleName}")
        } finally { inst.removeMonitor(monitor) }
    }

    @Test fun recorridoParaVideo() {
        if (InstrumentationRegistry.getArguments().getString("demo") != "true") return
        RecipeDetailsTest().configurarCertificadoOpcionalDelEntorno()
        FirebaseAuth.getInstance().signOut()
        if (Build.VERSION.SDK_INT >= 33) inst.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        Notificaciones.establecerActivadas(context, true)
        File(salida, "eventos.txt").writeText("")
        DatabaseHelper(context).use { it.registrarUsuario("Equipo QueComer", "equipo@quecomer.test", "Recetas2026!") }
        val monitorHome = inst.addMonitor(HomeActivity::class.java.name, null, false)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { login ->
                foto("01_login_google_twitter")
                login.onActivity {
                    it.findViewById<EditText>(R.id.etCorreo).setText("equipo@quecomer.test")
                    it.findViewById<EditText>(R.id.etPassword).setText("Recetas2026!")
                }
                foto("02_acceso_local", 1500)
                login.onActivity { it.findViewById<Button>(R.id.btnIniciar).performClick() }
                val home = inst.waitForMonitorWithTimeout(monitorHome, 10000) as HomeActivity
                esperar { home.findViewById<LinearLayout>(R.id.contenedorRecetas).childCount > 0 }
                foto("03_recetas_api")
                val monitorDetalle = inst.addMonitor(DetailsActivity::class.java.name, null, false)
                val detalle: DetailsActivity
                try {
                    inst.runOnMainSync { home.findViewById<LinearLayout>(R.id.contenedorRecetas).getChildAt(0).performClick() }
                    detalle = inst.waitForMonitorWithTimeout(monitorDetalle, 10000) as DetailsActivity
                } finally { inst.removeMonitor(monitorDetalle) }
                esperar { detalle.findViewById<View>(R.id.contenidoDetalle).visibility == View.VISIBLE }
                foto("04_detalle_api")
                val id = detalle.intent.getStringExtra(DetailsActivity.EXTRA_ID_RECETA)!!.toLong()
                val antes = DatabaseHelper(context).use { it.existeRecetaFavorita(id) }
                inst.runOnMainSync {
                    if (detalle.findViewById<ImageButton>(R.id.btnFavorito).isSelected) detalle.findViewById<ImageButton>(R.id.btnFavorito).performClick()
                    detalle.findViewById<ImageButton>(R.id.btnFavorito).performClick()
                }
                foto("05_favorito_guardado")
                comando("cmd statusbar expand-notifications")
                foto("06_notificacion_sistema")
                comando("cmd statusbar collapse")
                inst.runOnMainSync { detalle.finish() }
                val favoritos = abrir(FavoritesActivity::class.java) as FavoritesActivity
                foto("07_lista_favoritos")
                inst.runOnMainSync { favoritos.finish() }
                val perfil = abrir(PerfilActivity::class.java) as PerfilActivity
                foto("08_perfil")
                inst.runOnMainSync { perfil.findViewById<Button>(R.id.btnNotificaciones).performClick() }
                foto("09_ajustes_notificaciones")
                comando("input keyevent 4")
                SystemClock.sleep(500)
                inst.runOnMainSync { perfil.finish(); home.finish() }
                ActivityScenario.launch(HomeActivity::class.java).use { sensor ->
                    foto("10_inicio_claro")
                    File(salida, "etapa.txt").writeText("oscuro")
                    esperar {
                        var listo = false
                        sensor.onActivity { listo = it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES }
                        listo
                    }
                    foto("11_sensor_oscuro", 3500)
                    File(salida, "etapa.txt").writeText("claro")
                    esperar {
                        var listo = false
                        sensor.onActivity { listo = it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_NO }
                        listo
                    }
                    foto("12_sensor_claro", 3500)
                }
                DatabaseHelper(context).use { db ->
                    if (!antes) db.eliminarRecetaFavorita(id)
                    db.writableDatabase.delete("usuarios", "correo = ?", arrayOf("equipo@quecomer.test"))
                }
                File(salida, "etapa.txt").writeText("terminado")
            }
        } finally { inst.removeMonitor(monitorHome) }
    }
}
