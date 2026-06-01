package com.trino.cacaovision

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.trino.cacaovision.databinding.ActivityDatosAnalisisBinding
import com.trino.cacaovision.db.CacaoDao
import com.trino.cacaovision.db.Proveedor

class DatosAnalisisActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_TIPO        = "tipo_analisis"
        const val TIPO_SUPERFICIAL  = "superficial"
        const val TIPO_CORTE        = "corte"
    }

    private lateinit var binding: ActivityDatosAnalisisBinding
    private lateinit var dao: CacaoDao
    private var tipoAnalisis = TIPO_SUPERFICIAL
    private var proveedores: List<Proveedor> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDatosAnalisisBinding.inflate(layoutInflater)
        setContentView(binding.root)

        tipoAnalisis = intent.getStringExtra(EXTRA_TIPO) ?: TIPO_SUPERFICIAL
        dao = CacaoDao(this)

        binding.tvTituloTipo.text = when (tipoAnalisis) {
            TIPO_CORTE -> "🔪 Prueba de Corte"
            else       -> "🔍 Análisis Superficial"
        }

        if (tipoAnalisis == TIPO_CORTE) {
            AlertDialog.Builder(this)
                .setTitle("Módulo en desarrollo")
                .setMessage("La Prueba de Corte aún no está disponible. El modelo de IA para este análisis está en entrenamiento.\n\nPuedes continuar para ver el flujo, pero el análisis no se ejecutará.")
                .setPositiveButton("Entendido") { d, _ -> d.dismiss() }
                .setNegativeButton("Volver") { _, _ -> finish() }
                .show()
        }

        // ── Selector de proveedor frecuente ──────────────────────────────────
        binding.btnSeleccionarProveedor.setOnClickListener {
            proveedores = dao.getAllProveedores()
            if (proveedores.isEmpty()) {
                Toast.makeText(this, "Aún no hay proveedores registrados. Escribe el nombre la primera vez.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            mostrarDialogoProveedores()
        }

        // ── Continuar ─────────────────────────────────────────────────────────
        binding.btnContinuar.setOnClickListener {
            val nombre = binding.etProveedor.text.toString().trim()
            val pesoStr = binding.etPeso.text.toString().trim()

            if (nombre.isEmpty()) {
                binding.etProveedor.error = "Ingresa el nombre del proveedor"
                return@setOnClickListener
            }
            if (pesoStr.isEmpty()) {
                binding.etPeso.error = "Ingresa el peso en kg"
                return@setOnClickListener
            }
            val peso = pesoStr.toFloatOrNull()
            if (peso == null || peso <= 0f) {
                binding.etPeso.error = "Peso inválido"
                return@setOnClickListener
            }

            startActivity(Intent(this, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_TIPO,      tipoAnalisis)
                putExtra(MainActivity.EXTRA_PROVEEDOR, nombre)
                putExtra(MainActivity.EXTRA_PESO,      peso)
            })
        }

        binding.btnCancelar.setOnClickListener { finish() }
    }

    private fun mostrarDialogoProveedores() {
        val lista = proveedores.toMutableList()

        // Layout personalizado para cada fila: nombre + botón eliminar
        val adapter = object : android.widget.ArrayAdapter<Proveedor>(
            this, android.R.layout.simple_list_item_1, lista
        ) {
            override fun getView(position: Int, convertView: android.view.View?, parent: android.view.ViewGroup): android.view.View {
                val row = android.view.LayoutInflater.from(context)
                    .inflate(android.R.layout.simple_list_item_1, parent, false)

                val tv = row.findViewById<android.widget.TextView>(android.R.id.text1)
                tv.text = lista[position].nombre
                tv.setTextColor(android.graphics.Color.WHITE)
                tv.textSize = 16f
                tv.setPadding(32, 0, 0, 0)

                return row
            }
        }

        val dialogView = android.widget.ListView(this).apply {
            setAdapter(adapter)
            dividerHeight = 1
            setPadding(0, 16, 0, 0)
            setBackgroundColor(android.graphics.Color.parseColor("#1A1A2E"))
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("Seleccionar proveedor")
            .setView(dialogView)
            .setNegativeButton("Cancelar", null)
            .create()

        // Tap en nombre → seleccionar
        dialogView.setOnItemClickListener { _, _, position, _ ->
            binding.etProveedor.setText(lista[position].nombre)
            dialog.dismiss()
        }

        // Tap largo → eliminar
        dialogView.setOnItemLongClickListener { _, _, position, _ ->
            val prov = lista[position]
            val tieneHistorial = dao.proveedorTieneHistorial(prov.id)

            val mensaje = if (tieneHistorial)
                "\"${prov.nombre}\" tiene análisis guardados en el historial.\n\n¿Eliminar solo de la lista de proveedores frecuentes?"
            else
                "¿Eliminar a \"${prov.nombre}\" de los proveedores frecuentes?"

            AlertDialog.Builder(this)
                .setTitle("Eliminar proveedor")
                .setMessage(mensaje)
                .setPositiveButton("Eliminar") { _, _ ->
                    dao.deleteProveedor(prov.id)
                    lista.removeAt(position)
                    adapter.notifyDataSetChanged()
                    if (lista.isEmpty()) dialog.dismiss()
                    Toast.makeText(this, "✅ Proveedor eliminado", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancelar", null)
                .show()
            true
        }

        dialog.show()
    }
}