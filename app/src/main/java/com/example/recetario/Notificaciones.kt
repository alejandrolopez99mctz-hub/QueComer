package com.example.recetario

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Avisos después de confirmar los cambios en SQLite. */
object Notificaciones {
    const val CANAL_ID = "canal_general"
    const val NOTIFICACION_ID = 1
    private const val PREFERENCIAS = "notificaciones"
    private const val ACTIVADAS = "activadas"

    fun activadas(context: Context): Boolean =
        context.getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE).getBoolean(ACTIVADAS, true)

    fun establecerActivadas(context: Context, activadas: Boolean) {
        context.getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE).edit()
            .putBoolean(ACTIVADAS, activadas).apply()
        if (!activadas) {
            NotificationManagerCompat.from(context).cancel(NOTIFICACION_ID)
        }
    }

    fun tienePermiso(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

    fun crearCanal(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val canal = NotificationChannel(CANAL_ID, context.getString(R.string.canal_notificaciones),
                NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.descripcion_canal_notificaciones)
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
        }
    }

    fun disponibles(context: Context): Boolean {
        if (!tienePermiso(context) || !NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.getSystemService(NotificationManager::class.java).getNotificationChannel(CANAL_ID)
                ?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun mostrarRecetaGuardada(context: Context, id: String, nombre: String, imagen: String) {
        val detalle = Intent(context, DetailsActivity::class.java).apply {
            putExtra(DetailsActivity.EXTRA_ID_RECETA, id)
            putExtra(DetailsActivity.EXTRA_NOMBRE_RECETA, nombre)
            putExtra(DetailsActivity.EXTRA_IMAGEN_RECETA, imagen)
        }
        mostrar(context, NOTIFICACION_ID, detalle,
            context.getString(R.string.notificacion_receta_guardada, nombre))
    }

    private fun mostrar(context: Context, notificacionId: Int, destino: Intent, mensaje: String) {
        crearCanal(context)
        if (!activadas(context) || !disponibles(context)) return
        val abrir = PendingIntent.getActivity(context, notificacionId, destino,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val aviso = NotificationCompat.Builder(context, CANAL_ID)
            .setSmallIcon(R.drawable.ic_notificacion_estado)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(mensaje)
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(mensaje))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .build()
        // El usuario puede revocar el permiso entre la comprobación y el envío.
        try {
            NotificationManagerCompat.from(context).notify(notificacionId, aviso)
        } catch (_: SecurityException) {
            // El favorito ya quedó guardado; el permiso sólo afecta al aviso.
        }
    }
}
