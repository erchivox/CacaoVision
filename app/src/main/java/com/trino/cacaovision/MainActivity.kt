package com.trino.cacaovision

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.trino.cacaovision.databinding.ActivityMainBinding
import com.trino.cacaovision.db.CacaoDao
import com.trino.cacaovision.db.MuestraCacao
import com.trino.cacaovision.db.ResultadoIA
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_TIPO      = "tipo_analisis"
        const val EXTRA_PROVEEDOR = "proveedor"
        const val EXTRA_PESO      = "peso_kg"
        private val REQUIRED_PERMISSIONS = arrayOf(Manifest.permission.CAMERA)
    }

    private lateinit var binding: ActivityMainBinding
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var dao: CacaoDao

    private var cacaoAnalyzer: CacaoAnalyzer? = null
    private var tfliteInterpreter: Interpreter? = null
    private var imageCapture: ImageCapture? = null

    private var tipoAnalisis = "superficial"
    private var nombreProv   = ""
    private var pesoKg       = 0f

    private var lastBitmap:     Bitmap? = null
    private var lastDetections: List<CacaoAnalyzer.Detection> = emptyList()

    private enum class AppState { PREVIEW, ANALYZING, RESULT }
    private var state = AppState.PREVIEW

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        tipoAnalisis = intent.getStringExtra(EXTRA_TIPO)      ?: "superficial"
        nombreProv   = intent.getStringExtra(EXTRA_PROVEEDOR) ?: "Desconocido"
        pesoKg       = intent.getFloatExtra(EXTRA_PESO, 0f)

        dao            = CacaoDao(this)
        cameraExecutor = Executors.newSingleThreadExecutor()

        supportActionBar?.title = if (tipoAnalisis == "corte") "Prueba de Corte" else "Análisis Superficial"

        // Cargar modelo solo para análisis superficial
        if (tipoAnalisis != "corte") {
            try {
                val model   = loadModelFile("best_int8_fondo.tflite")
                val options = Interpreter.Options().apply { numThreads = 4; useNNAPI = true }
                tfliteInterpreter = Interpreter(model, options)
                cacaoAnalyzer     = CacaoAnalyzer(tfliteInterpreter!!) { _, _ -> }
            } catch (e: Exception) {
                Toast.makeText(this, "Error cargando modelo: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }

        binding.btnAnalizar.setOnClickListener { if (state == AppState.PREVIEW) captureAndAnalyze() }
        binding.btnVolver.setOnClickListener   { showPreviewMode() }
        binding.btnGuardar.setOnClickListener  { mostrarDialogoGuardar() }

        if (allPermissionsGranted()) startCamera()
        else ActivityCompat.requestPermissions(this, REQUIRED_PERMISSIONS, 10)
    }

    // ── Cámara ────────────────────────────────────────────────────────────────
    private fun startCamera() {
        ProcessCameraProvider.getInstance(this).also { future ->
            future.addListener({
                val provider = future.get()
                val preview  = Preview.Builder()
                    .setTargetAspectRatio(AspectRatio.RATIO_16_9) // Ahora sí reconocerá AspectRatio
                    .build()
                    .also {
                        it.setSurfaceProvider(binding.viewFinder.surfaceProvider)
                    }
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setTargetAspectRatio(AspectRatio.RATIO_16_9) // Ahora sí reconocerá AspectRatio
                    .build()
                try {
                    provider.unbindAll()
                    provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture!!)
                } catch (e: Exception) {
                    Toast.makeText(this, "Error al abrir cámara", Toast.LENGTH_SHORT).show()
                }
            }, ContextCompat.getMainExecutor(this))
        }
    }

    // ── Captura y análisis ────────────────────────────────────────────────────
    private fun captureAndAnalyze() {
        if (cacaoAnalyzer == null) {
            AlertDialog.Builder(this)
                .setTitle("Modelo no disponible")
                .setMessage("El modelo para la Prueba de Corte aún está en desarrollo y no puede ejecutarse.")
                .setPositiveButton("Aceptar", null)
                .show()
            return
        }

        val capture = imageCapture ?: return
        setState(AppState.ANALYZING)

        capture.takePicture(cameraExecutor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(imageProxy: ImageProxy) {
                val t0     = System.currentTimeMillis()
                val buffer = imageProxy.planes[0].buffer
                val bytes  = ByteArray(buffer.remaining()).also { buffer.get(it) }
                var bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                imageProxy.close()

                val rot = imageProxy.imageInfo.rotationDegrees
                if (rot != 0) {
                    val m = android.graphics.Matrix().apply { postRotate(rot.toFloat()) }
                    bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
                }

                val dets       = cacaoAnalyzer!!.analyzeBitmap(bitmap)
                val ms         = System.currentTimeMillis() - t0
                val resultBmp  = drawDetectionsOnBitmap(bitmap.copy(Bitmap.Config.ARGB_8888, true), dets)

                lastBitmap     = resultBmp
                lastDetections = dets

                runOnUiThread { showResultMode(resultBmp, dets, ms) }
            }

            override fun onError(ex: ImageCaptureException) {
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "Error al capturar", Toast.LENGTH_SHORT).show()
                    setState(AppState.PREVIEW)
                }
            }
        })
    }

    // ── Guardar ───────────────────────────────────────────────────────────────
    private fun mostrarDialogoGuardar() {
        AlertDialog.Builder(this)
            .setTitle("Guardar análisis")
            .setMessage("Proveedor: $nombreProv\nPeso: ${pesoKg}kg\n\n¿Deseas incluir la imagen?")
            .setPositiveButton("Guardar con imagen")  { _, _ -> guardarEnDB(true)  }
            .setNeutralButton ("Guardar sin imagen")  { _, _ -> guardarEnDB(false) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun guardarEnDB(guardarImagen: Boolean) {
        try {
            val idProv    = dao.upsertProveedor(nombreProv)
            val idMuestra = dao.insertMuestra(MuestraCacao(
                idProveedor = idProv,
                tipoCacao   = tipoAnalisis,
                pesoKg      = pesoKg
            ))

            val total     = lastDetections.size.toFloat().coerceAtLeast(1f)
            val pPrimera  = lastDetections.count { it.className == "CacaoPrimera" } / total * 100f
            val pSegunda  = lastDetections.count { it.className == "CacaoSegunda" } / total * 100f
            val pMoho     = lastDetections.count { it.className == "Mohoso"       } / total * 100f
            val pInsectos = lastDetections.count { it.className == "Insecto"      } / total * 100f
            val calidad   = calcularCalidadFinal(pPrimera, pSegunda, pMoho, pInsectos)

            val imgPath = if (guardarImagen) saveImageToStorage(lastBitmap, idMuestra) else null

            dao.insertResultado(ResultadoIA(
                idRegistro         = idMuestra,
                porcentajePrimera  = pPrimera,
                porcentajeSegunda  = pSegunda,
                porcentajeMoho     = pMoho,
                porcentajeInsectos = pInsectos,
                calidadFinal       = calidad,
                imgExternaPath     = if (tipoAnalisis == "superficial") imgPath else null,
                imgCortePath       = if (tipoAnalisis == "corte")       imgPath else null
            ))

            Toast.makeText(this, "✅ Guardado correctamente", Toast.LENGTH_SHORT).show()
            finish()
        } catch (e: Exception) {
            Toast.makeText(this, "Error al guardar: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun calcularCalidadFinal(p1: Float, p2: Float, pMoho: Float, pInsectos: Float): Float =
        ((p1 * 1.0f + p2 * 0.6f) - (pMoho * 1.5f + pInsectos * 2.0f)).coerceIn(0f, 100f)

    private fun saveImageToStorage(bitmap: Bitmap?, id: Long): String? {
        if (bitmap == null) return null
        return try {
            val ts   = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val dir  = File(filesDir, "analisis_images").also { it.mkdirs() }
            val file = File(dir, "cacao_${id}_$ts.jpg")
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            file.absolutePath
        } catch (e: Exception) { null }
    }

    // ── Dibujar detecciones ───────────────────────────────────────────────────
    private fun drawDetectionsOnBitmap(src: Bitmap, dets: List<CacaoAnalyzer.Detection>): Bitmap {
        val result = src.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)
        val w = result.width.toFloat(); val h = result.height.toFloat()

        val colors = mapOf(
            "CacaoPrimera" to android.graphics.Color.parseColor("#00C853"),
            "CacaoSegunda" to android.graphics.Color.parseColor("#FFD600"),
            "Mohoso"       to android.graphics.Color.parseColor("#D50000")
        )
        val defColor = android.graphics.Color.parseColor("#2979FF")

        val boxP  = android.graphics.Paint().apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = (w*0.004f).coerceAtLeast(3f); isAntiAlias = true }
        val fillP = android.graphics.Paint().apply { style = android.graphics.Paint.Style.FILL;   isAntiAlias = true }
        val txtP  = android.graphics.Paint().apply { color = android.graphics.Color.WHITE; textSize = (w*0.035f).coerceAtLeast(24f); isFakeBoldText = true; isAntiAlias = true }

        for (d in dets) {
            val c = colors[d.className] ?: defColor
            val l = d.x1*w; val t = d.y1*h; val r = d.x2*w; val b = d.y2*h
            boxP.color = c
            canvas.drawRoundRect(android.graphics.RectF(l,t,r,b), 12f, 12f, boxP)
            val lbl  = "${d.className} ${"%.0f".format(d.confidence*100)}%"
            val tW   = txtP.measureText(lbl); val tH = txtP.textSize
            fillP.color = android.graphics.Color.argb(180, android.graphics.Color.red(c), android.graphics.Color.green(c), android.graphics.Color.blue(c))
            if (t - tH - 8f >= 0f) {
                canvas.drawRoundRect(android.graphics.RectF(l, t-tH-8f, l+tW+16f, t), 8f, 8f, fillP)
                canvas.drawText(lbl, l+8f, t-4f, txtP)
            } else {
                canvas.drawRoundRect(android.graphics.RectF(l, b, l+tW+16f, b+tH+8f), 8f, 8f, fillP)
                canvas.drawText(lbl, l+8f, b+tH, txtP)
            }
        }
        return result
    }

    // ── Estados ───────────────────────────────────────────────────────────────
    private fun showPreviewMode() = setState(AppState.PREVIEW)

    private fun showResultMode(bmp: Bitmap, dets: List<CacaoAnalyzer.Detection>, ms: Long) {
        binding.ivCaptured.setImageBitmap(bmp)
        binding.tvInferenceTime.text  = "Latencia: ${ms}ms"
        binding.tvDetectionCount.text = "Detecciones: ${dets.size}"
        val total    = dets.size.toFloat().coerceAtLeast(1f)
        val p1 = dets.count { it.className=="CacaoPrimera" } / total * 100f
        val p2 = dets.count { it.className=="CacaoSegunda" } / total * 100f
        val pm = dets.count { it.className=="Mohoso"       } / total * 100f
        binding.tvQualityScore.text = if (dets.isEmpty()) "Sin detecciones"
        else "1ra: ${"%.1f".format(p1)}%  2da: ${"%.1f".format(p2)}%  Moho: ${"%.1f".format(pm)}%\nCalidad: ${"%.1f".format(calcularCalidadFinal(p1,p2,pm,0f))}%"
        setState(AppState.RESULT)
    }

    private fun setState(s: AppState) {
        state = s
        runOnUiThread {
            binding.viewFinder.visibility      = if (s == AppState.PREVIEW)   View.VISIBLE else View.GONE
            binding.ivCaptured.visibility      = if (s == AppState.RESULT)    View.VISIBLE else View.GONE
            binding.progressBar.visibility     = if (s == AppState.ANALYZING) View.VISIBLE else View.GONE
            binding.panelResultados.visibility = if (s == AppState.RESULT)    View.VISIBLE else View.GONE
            binding.btnAnalizar.visibility     = if (s == AppState.PREVIEW)   View.VISIBLE else View.GONE
            binding.btnVolver.visibility       = if (s == AppState.RESULT)    View.VISIBLE else View.GONE
            binding.btnGuardar.visibility      = if (s == AppState.RESULT)    View.VISIBLE else View.GONE
        }
    }

    private fun loadModelFile(name: String): MappedByteBuffer {
        val fd = assets.openFd(name)
        return FileInputStream(fd.fileDescriptor).channel
            .map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
    }

    override fun onRequestPermissionsResult(rc: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(rc, perms, results)
        if (rc == 10 && allPermissionsGranted()) startCamera()
        else Toast.makeText(this, "Permiso de cámara necesario", Toast.LENGTH_SHORT).show()
    }

    private fun allPermissionsGranted() = REQUIRED_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(baseContext, it) == PackageManager.PERMISSION_GRANTED
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
        tfliteInterpreter?.close()
    }
}