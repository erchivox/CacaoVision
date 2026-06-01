package com.trino.cacaovision

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.trino.cacaovision.databinding.ActivityMenuPrincipalBinding

class MenuPrincipalActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMenuPrincipalBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMenuPrincipalBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Análisis Superficial → pide datos y arranca cámara con modelo superficial
        binding.btnSuperficial.setOnClickListener {
            startActivity(Intent(this, DatosAnalisisActivity::class.java).apply {
                putExtra(DatosAnalisisActivity.EXTRA_TIPO, DatosAnalisisActivity.TIPO_SUPERFICIAL)
            })
        }

        // Prueba de Corte → proximamente
        binding.btnCorte.setOnClickListener {
            startActivity(Intent(this, DatosAnalisisActivity::class.java).apply {
                putExtra(DatosAnalisisActivity.EXTRA_TIPO, DatosAnalisisActivity.TIPO_CORTE)
            })
        }

        // Historial
        binding.btnHistorial.setOnClickListener {
            startActivity(Intent(this, HistorialActivity::class.java))
        }
    }
}