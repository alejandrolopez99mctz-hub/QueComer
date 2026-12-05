package com.example.recetario

import android.content.res.Configuration
import android.graphics.Bitmap
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Prueba con lecturas reales del sensor del emulador; ver verificar-sensor.ps1. */
@RunWith(AndroidJUnit4::class)
class SensorLuzTest {
    @Test fun aparienciaRespondeALaLuzYConservaElPais() {
        // Sin el script no hay una lectura controlada que verificar.
        val lux = InstrumentationRegistry.getArguments().getString("luxEsperados")?.toFloatOrNull() ?: return
        val esperado = if (lux < 10f) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        ActivityScenario.launch(HomeActivity::class.java).use { escenario ->
            var coincide = false
            repeat(50) {
                if (!coincide) {
                    Thread.sleep(100)
                    escenario.onActivity { inicio ->
                        coincide = inicio.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == esperado
                    }
                }
            }
            assertTrue("La apariencia debe responder a $lux lux", coincide)
            escenario.onActivity { it.findViewById<Button>(R.id.btnItalia).performClick() }
            escenario.recreate()
            escenario.onActivity { inicio ->
                assertEquals(esperado, inicio.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)
                assertEquals(inicio.getString(R.string.recetas_de, "Italia"),
                    inicio.findViewById<TextView>(R.id.tvTituloRecetas).text.toString())
            }
            Thread.sleep(1500)
            val captura = File(instrumentation.targetContext.getExternalFilesDir(null),
                if (esperado == Configuration.UI_MODE_NIGHT_YES) "inicio_oscuro.png" else "inicio_claro.png")
            instrumentation.uiAutomation.takeScreenshot().let { bitmap ->
                captura.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
            }
            ActivityScenario.launch(PerfilActivity::class.java).use { perfil ->
                perfil.onActivity {
                    assertEquals("El modo del inicio no debe forzarse en Perfil",
                        AppCompatDelegate.MODE_NIGHT_UNSPECIFIED, it.delegate.localNightMode)
                }
            }
        }
    }
}
