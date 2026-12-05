package com.example.recetario

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class NotificacionesActivity : AppCompatActivity() {
    private lateinit var interruptor: SwitchCompat
    private val permiso = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        actualizarEstado()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_notificaciones)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val barras = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(barras.left, barras.top, barras.right, barras.bottom)
            insets
        }
        Notificaciones.crearCanal(this)
        interruptor = findViewById(R.id.switchNotificaciones)
        interruptor.isChecked = Notificaciones.activadas(this)
        interruptor.setOnCheckedChangeListener { _, activadas ->
            Notificaciones.establecerActivadas(this, activadas)
            if (activadas) solicitarPermiso()
            actualizarEstado()
        }
        findViewById<Button>(R.id.btnPermisoNotificaciones).setOnClickListener { solicitarPermiso() }
        findViewById<Button>(R.id.btnAjustesNotificaciones).setOnClickListener {
            val ajustes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, Notificaciones.CANAL_ID)
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:$packageName"))
            }
            startActivity(ajustes)
        }
        findViewById<Button>(R.id.btnVolverPerfil).setOnClickListener { finish() }
    }

    private fun solicitarPermiso() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Notificaciones.tienePermiso(this)) {
            permiso.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onResume() {
        super.onResume()
        actualizarEstado()
    }

    private fun actualizarEstado() {
        findViewById<TextView>(R.id.tvEstadoNotificaciones).setText(when {
            !Notificaciones.activadas(this) -> R.string.notificaciones_desactivadas
            !Notificaciones.disponibles(this) -> R.string.notificaciones_bloqueadas
            else -> R.string.notificaciones_activadas
        })
        findViewById<Button>(R.id.btnPermisoNotificaciones).visibility =
            if (Notificaciones.activadas(this) && !Notificaciones.tienePermiso(this))
                android.view.View.VISIBLE else android.view.View.GONE
    }
}
