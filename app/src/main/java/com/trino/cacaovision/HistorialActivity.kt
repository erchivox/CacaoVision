package com.trino.cacaovision

import android.app.Dialog
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.trino.cacaovision.databinding.ActivityHistorialBinding
import com.trino.cacaovision.db.CacaoDao
import com.trino.cacaovision.db.HistorialItem
import java.io.File
import java.io.OutputStream

class HistorialActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHistorialBinding
    private lateinit var dao: CacaoDao
    private lateinit var adapter: HistorialAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHistorialBinding.inflate(layoutInflater)
        setContentView(binding.root)

        supportActionBar?.title = "Historial de Análisis"
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        dao = CacaoDao(this)

        binding.rvHistorial.layoutManager = LinearLayoutManager(this)
        adapter = HistorialAdapter(
            onDelete    = { item -> confirmarEliminar(item) },
            onImageClick = { imgPath -> mostrarImagenCompleta(imgPath) }
        )
        binding.rvHistorial.adapter = adapter

        cargarHistorial()
    }

    private fun cargarHistorial() {
        val lista = dao.getHistorial()
        if (lista.isEmpty()) {
            binding.tvVacio.visibility     = View.VISIBLE
            binding.rvHistorial.visibility = View.GONE
        } else {
            binding.tvVacio.visibility     = View.GONE
            binding.rvHistorial.visibility = View.VISIBLE
            adapter.submitList(lista)
        }
    }

    // ── Visor de imagen a pantalla completa ───────────────────────────────────

    private fun mostrarImagenCompleta(imgPath: String) {
        val bitmap = BitmapFactory.decodeFile(imgPath) ?: run {
            Toast.makeText(this, "No se pudo cargar la imagen", Toast.LENGTH_SHORT).show()
            return
        }

        val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_imagen_fullscreen)
        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )

        // Intentar usar PhotoView si está disponible; si no, usar ImageView normal
        val pvImagen: ImageView = dialog.findViewById(R.id.pvImagen)
        pvImagen.setImageBitmap(bitmap)

        // Botón cerrar
        dialog.findViewById<ImageButton>(R.id.btnCerrar).setOnClickListener {
            dialog.dismiss()
        }

        // Botón guardar en galería
        dialog.findViewById<MaterialButton>(R.id.btnGuardarGaleria).setOnClickListener {
            confirmarGuardarEnGaleria(dialog, bitmap)
        }

        dialog.show()
    }

    private fun confirmarGuardarEnGaleria(dialog: Dialog, bitmap: Bitmap) {
        AlertDialog.Builder(this)
            .setTitle("Guardar imagen")
            .setMessage("¿Deseas guardar esta imagen en tu galería?")
            .setPositiveButton("Sí, guardar") { _, _ ->
                guardarEnGaleria(bitmap)
                dialog.dismiss()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun guardarEnGaleria(bitmap: Bitmap) {
        try {
            val nombreArchivo = "CacaoVision_${System.currentTimeMillis()}.jpg"
            var outputStream: OutputStream? = null

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // Android 10+ → MediaStore (sin permisos extra)
                val resolver = contentResolver
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, nombreArchivo)
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/CacaoVision")
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                outputStream = uri?.let { resolver.openOutputStream(it) }
            } else {
                // Android 9 y anteriores → almacenamiento externo directo
                val picturesDir = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_PICTURES + "/CacaoVision"
                )
                if (!picturesDir.exists()) picturesDir.mkdirs()
                val file = File(picturesDir, nombreArchivo)
                outputStream = file.outputStream()
                // Notificar la galería
                android.media.MediaScannerConnection.scanFile(
                    this, arrayOf(file.absolutePath), arrayOf("image/jpeg"), null
                )
            }

            outputStream?.use {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)
            }

            Toast.makeText(this, "✅ Imagen guardada en Galería / CacaoVision", Toast.LENGTH_LONG).show()

        } catch (e: Exception) {
            Toast.makeText(this, "❌ Error al guardar: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // ── Eliminar registro ─────────────────────────────────────────────────────

    private fun confirmarEliminar(item: HistorialItem) {
        AlertDialog.Builder(this)
            .setTitle("Eliminar registro")
            .setMessage("¿Eliminar el análisis de ${item.nombreProveedor} del ${item.fecha}?")
            .setPositiveButton("Eliminar") { _, _ ->
                item.imgExternaPath?.let { File(it).delete() }
                item.imgCortePath?.let   { File(it).delete() }
                dao.deleteHistorialItem(item.idResultado)
                cargarHistorial()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }
}

// ── Adaptador RecyclerView ────────────────────────────────────────────────────
class HistorialAdapter(
    private val onDelete:     (HistorialItem) -> Unit,
    private val onImageClick: (String) -> Unit
) : RecyclerView.Adapter<HistorialAdapter.VH>() {

    private var items: List<HistorialItem> = emptyList()

    fun submitList(list: List<HistorialItem>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_historial, parent, false)
        return VH(view)
    }

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(items[position], onDelete, onImageClick)
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        private val tvProveedor:  TextView  = view.findViewById(R.id.tvProveedor)
        private val tvFecha:      TextView  = view.findViewById(R.id.tvFecha)
        private val tvTipo:       TextView  = view.findViewById(R.id.tvTipo)
        private val tvPeso:       TextView  = view.findViewById(R.id.tvPeso)
        private val tvResultados: TextView  = view.findViewById(R.id.tvResultados)
        private val tvCalidad:    TextView  = view.findViewById(R.id.tvCalidad)
        private val ivThumb:      ImageView = view.findViewById(R.id.ivThumb)
        private val btnEliminar:  View      = view.findViewById(R.id.btnEliminar)

        fun bind(
            item: HistorialItem,
            onDelete: (HistorialItem) -> Unit,
            onImageClick: (String) -> Unit
        ) {
            tvProveedor.text  = item.nombreProveedor
            tvFecha.text      = item.fecha
            tvTipo.text       = if (item.tipoCacao == "corte") "🔪 Prueba de Corte" else "🔍 Superficial"
            tvPeso.text       = "${"%.2f".format(item.pesoKg)} kg"
            tvResultados.text = "1ra: ${"%.1f".format(item.porcentajePrimera)}%  " +
                    "2da: ${"%.1f".format(item.porcentajeSegunda)}%  " +
                    "Moho: ${"%.1f".format(item.porcentajeMoho)}%"
            tvCalidad.text    = "Calidad final: ${"%.1f".format(item.calidadFinal)}%"

            // Mostrar miniatura y asignar click para ver imagen completa
            val imgPath = item.imgExternaPath ?: item.imgCortePath
            if (imgPath != null && File(imgPath).exists()) {
                ivThumb.visibility = View.VISIBLE
                val bmp = BitmapFactory.decodeFile(imgPath)
                ivThumb.setImageBitmap(bmp)
                // Click → visor pantalla completa
                ivThumb.setOnClickListener { onImageClick(imgPath) }
            } else {
                ivThumb.visibility = View.GONE
                ivThumb.setOnClickListener(null)
            }

            btnEliminar.setOnClickListener { onDelete(item) }
        }
    }
}