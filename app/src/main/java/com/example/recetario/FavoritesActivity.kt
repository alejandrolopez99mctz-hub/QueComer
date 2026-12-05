package com.example.recetario

import android.content.Intent
import android.database.sqlite.SQLiteException
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.bumptech.glide.Glide
import com.example.recetario.model.RecetaFavorita

class FavoritesActivity : AppCompatActivity() {
    private lateinit var dbHelper: DatabaseHelper
    private lateinit var contenedor: LinearLayout
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_favorites)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val barras = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(barras.left, barras.top, barras.right, barras.bottom)
            insets
        }
        dbHelper = DatabaseHelper(this)
        contenedor = findViewById(R.id.contenedorFavoritos)
        findViewById<Button>(R.id.btnVolverFavoritos).setOnClickListener { finish() }
        findViewById<Button>(R.id.btnReintentarFavoritos).setOnClickListener { cargarFavoritos() }
    }

    override fun onResume() {
        super.onResume()
        cargarFavoritos()
    }

    private fun cargarFavoritos() {
        contenedor.removeAllViews()
        val estado = findViewById<TextView>(R.id.tvEstadoFavoritos)
        val reintentar = findViewById<Button>(R.id.btnReintentarFavoritos)
        reintentar.visibility = View.GONE
        val recetas = try {
            dbHelper.obtenerRecetasFavoritas()
        } catch (_: SQLiteException) {
            estado.setText(R.string.error_cargar_favoritos)
            reintentar.visibility = View.VISIBLE
            return
        }
        estado.text = if (recetas.isEmpty()) getString(R.string.sin_guardados)
            else resources.getQuantityString(R.plurals.cantidad_favoritos, recetas.size, recetas.size)
        recetas.forEach { receta ->
            val tarjeta = layoutInflater.inflate(R.layout.item_receta_favorita, contenedor, false)
            tarjeta.findViewById<TextView>(R.id.tvNombreFavorito).text = receta.nombre
            tarjeta.findViewById<ImageView>(R.id.imgFavorito).also { imagen ->
                imagen.contentDescription = getString(R.string.foto_receta_nombre, receta.nombre)
                Glide.with(this).load(receta.imagen).placeholder(R.drawable.logo)
                    .error(R.drawable.logo).centerCrop().into(imagen)
            }
            tarjeta.findViewById<Button>(R.id.btnVerFavorito).setOnClickListener {
                startActivity(Intent(this, DetailsActivity::class.java).apply {
                    putExtra(DetailsActivity.EXTRA_ID_RECETA, receta.idReceta.toString())
                    putExtra(DetailsActivity.EXTRA_NOMBRE_RECETA, receta.nombre)
                    putExtra(DetailsActivity.EXTRA_IMAGEN_RECETA, receta.imagen)
                })
            }
            tarjeta.findViewById<Button>(R.id.btnQuitarFavorito).apply {
                contentDescription = getString(R.string.quitar_receta_favorita, receta.nombre)
                setOnClickListener {
                    AlertDialog.Builder(this@FavoritesActivity)
                        .setTitle(R.string.quitar_favorito)
                        .setMessage(getString(R.string.confirmar_quitar_favorito, receta.nombre))
                        .setNegativeButton(R.string.cancelar, null)
                        .setPositiveButton(R.string.quitar_favorito) { _, _ -> eliminar(receta) }
                        .show()
                }
            }
            contenedor.addView(tarjeta)
        }
    }

    private fun eliminar(receta: RecetaFavorita) {
        val eliminado = try { dbHelper.eliminarRecetaFavorita(receta.idReceta) }
            catch (_: SQLiteException) { false }
        if (eliminado) {
            Toast.makeText(this, getString(R.string.receta_eliminada_favoritos, receta.nombre), Toast.LENGTH_SHORT).show()
        } else Toast.makeText(this, R.string.error_guardar_favorito, Toast.LENGTH_SHORT).show()
        cargarFavoritos()
    }

    override fun onDestroy() {
        dbHelper.close()
        super.onDestroy()
    }
}
