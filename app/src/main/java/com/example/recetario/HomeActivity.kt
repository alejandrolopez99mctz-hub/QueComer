package com.example.recetario

import android.content.Intent
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.widget.Toast
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.enableEdgeToEdge

import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.bumptech.glide.Glide
import com.example.recetario.model.Meal
import com.example.recetario.model.MealResponse
import com.example.recetario.network.RetrofitClient
import com.google.android.material.bottomnavigation.BottomNavigationView
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.ClearCredentialException
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class HomeActivity : AppCompatActivity(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private var sensorLuz: Sensor? = null
    private var modoSensor = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    private data class Pais(val boton: Int, val nombre: String, val area: String)

    // TheMealDB recibe el nombre de la cocina en inglés, no el país en español.
    private val paises = listOf(
        Pais(R.id.btnChina, "China", "Chinese"),
        Pais(R.id.btnArgentina, "Argentina", "Argentine"),
        Pais(R.id.btnItalia, "Italia", "Italian"),
        Pais(R.id.btnAlemania, "Alemania", "German"),
        Pais(R.id.btnJapon, "Japón", "Japanese"),
        Pais(R.id.btnMexico, "México", "Mexican"),
        Pais(R.id.btnColombia, "Colombia", "Colombian"),
        Pais(R.id.btnEspana, "España", "Spanish")
    )
    private lateinit var paisActual: Pais
    private lateinit var tvEstado: TextView
    private lateinit var progreso: ProgressBar
    private lateinit var btnReintentar: Button
    private lateinit var contenedor: LinearLayout
    private var cerrandoSesion = false
    private lateinit var menu: BottomNavigationView
    private var llamadaLista: Call<MealResponse>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        modoSensor = savedInstanceState?.getInt("modoSensor",
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM) ?: AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        // Solo cambia esta pantalla, sin alterar las otras Activities.
        delegate.localNightMode = modoSensor
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_home)
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        sensorLuz = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)
        findViewById<TextView>(R.id.tvSensorLuz).setText(
            if (sensorLuz == null) R.string.sin_sensor_luz else R.string.modo_sensor_luz
        )
        tvEstado = findViewById(R.id.tvEstado)
        progreso = findViewById(R.id.progresoRecetas)
        btnReintentar = findViewById(R.id.btnReintentar)
        contenedor = findViewById(R.id.contenedorRecetas)

        configurarMenu()
        paises.forEach { pais ->
            findViewById<Button>(pais.boton).setOnClickListener { obtenerRecetas(pais) }
        }
        btnReintentar.setOnClickListener { obtenerRecetas(paisActual) }
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val barras = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(barras.left, barras.top, barras.right, 0)
            insets
        }
        val areaGuardada = savedInstanceState?.getString("area")
        paisActual = paises.firstOrNull { it.area == areaGuardada } ?: paises[5]
        obtenerRecetas(paisActual)
    }

    private fun configurarMenu() {
        menu = findViewById(R.id.barraInferior)
        menu.selectedItemId = R.id.nav_inicio
        menu.setOnItemSelectedListener { item ->
            if (cerrandoSesion) return@setOnItemSelectedListener false
            when (item.itemId) {
                R.id.nav_inicio -> { obtenerRecetas(paisActual); true }
                R.id.nav_favoritos -> {
                    startActivity(Intent(this, FavoritesActivity::class.java))
                    false
                }
                R.id.nav_perfil -> {
                    startActivity(Intent(this, PerfilActivity::class.java))
                    false
                }
                R.id.nav_salir -> { cerrarSesion(); false }
                else -> false
            }
        }
    }

    private fun cerrarSesion() {
        if (cerrandoSesion) return
        cerrandoSesion = true
        llamadaLista?.cancel()
        FirebaseAuth.getInstance().signOut()
        lifecycleScope.launch {
            try {
                CredentialManager.create(this@HomeActivity)
                    .clearCredentialState(ClearCredentialStateRequest())
            } catch (_: ClearCredentialException) {
                // Firebase ya cerró la sesión aunque el proveedor no pueda limpiarse.
            }
            startActivity(Intent(this@HomeActivity, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            })
            Toast.makeText(applicationContext, R.string.sesion_cerrada, Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun obtenerRecetas(pais: Pais) {
        menu.menu.findItem(R.id.nav_inicio).isChecked = true
        llamadaLista?.cancel()
        paisActual = pais
        paises.forEach {
            findViewById<Button>(it.boton).apply {
                isSelected = it == pais
                alpha = if (it == pais) 1f else 0.65f
            }
        }
        findViewById<TextView>(R.id.tvTituloRecetas).text = getString(R.string.recetas_de, pais.nombre)
        contenedor.removeAllViews()
        tvEstado.setText(R.string.cargando_recetas)
        progreso.visibility = View.VISIBLE
        btnReintentar.visibility = View.GONE

        val peticion = RetrofitClient.api.obtenerPorPais(pais.area)
        llamadaLista = peticion
        peticion.enqueue(object : Callback<MealResponse> {
            override fun onResponse(call: Call<MealResponse>, response: Response<MealResponse>) {
                if (llamadaLista !== call || isDestroyed) return
                progreso.visibility = View.GONE
                if (!response.isSuccessful) {
                    mostrarError(getString(R.string.error_servidor, response.code()))
                    return
                }
                val recetas = response.body()?.meals.orEmpty().filter { !it.idMeal.isNullOrBlank() }
                if (recetas.isEmpty()) {
                    tvEstado.setText(R.string.sin_recetas)
                } else {
                    tvEstado.text = getString(R.string.recetas_encontradas, recetas.size)
                    recetas.forEach(::agregarReceta)
                }
            }

            override fun onFailure(call: Call<MealResponse>, error: Throwable) {
                if (call.isCanceled || llamadaLista !== call || isDestroyed) return
                mostrarError(getString(R.string.error_recetas))
            }
        })
    }

    private fun mostrarError(mensaje: String) {
        progreso.visibility = View.GONE
        tvEstado.text = mensaje
        btnReintentar.visibility = View.VISIBLE
    }

    private fun agregarReceta(receta: Meal) {
        val tarjeta = layoutInflater.inflate(R.layout.item_receta, contenedor, false)
        val nombre = receta.strMeal ?: getString(R.string.receta_sin_nombre)
        tarjeta.findViewById<TextView>(R.id.tvNombreReceta).text = nombre
        val imagen = tarjeta.findViewById<ImageView>(R.id.imgReceta)
        imagen.contentDescription = getString(R.string.foto_receta_nombre, nombre)
        Glide.with(this)
            .load(receta.strMealThumb)
            .placeholder(R.drawable.logo)
            .error(R.drawable.logo)
            .centerCrop()
            .into(imagen)
        tarjeta.setOnClickListener { mostrarDetalle(receta) }
        contenedor.addView(tarjeta)
    }

    // Igual que MusicApp: la tarjeta envía los datos de la API a otra Activity.
    private fun mostrarDetalle(receta: Meal) {
        val id = receta.idMeal?.takeIf { it.isNotBlank() } ?: return
        val intent = Intent(this, DetailsActivity::class.java).apply {
            putExtra(DetailsActivity.EXTRA_ID_RECETA, id)
            putExtra(DetailsActivity.EXTRA_NOMBRE_RECETA, receta.strMeal)
            putExtra(DetailsActivity.EXTRA_IMAGEN_RECETA, receta.strMealThumb)
        }
        startActivity(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("area", paisActual.area)
        outState.putInt("modoSensor", modoSensor)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        sensorLuz?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    override fun onPause() {
        sensorManager.unregisterListener(this)
        super.onPause()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_LIGHT) return
        val lux = event.values[0]
        // Dos límites evitan cambios continuos cuando la luz ronda los 10 lux.
        val oscuroActual = resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val oscuro = when {
            lux < 10f -> true
            lux > 20f -> false
            else -> oscuroActual
        }
        val nuevoModo = if (oscuro) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        if (modoSensor != nuevoModo) {
            modoSensor = nuevoModo
            delegate.localNightMode = nuevoModo
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) { }

    override fun onDestroy() {
        llamadaLista?.cancel()
        super.onDestroy()
    }
}
