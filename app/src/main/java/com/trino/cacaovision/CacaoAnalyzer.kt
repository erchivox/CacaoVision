package com.trino.cacaovision

import android.graphics.Bitmap
import android.graphics.Matrix
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder

class CacaoAnalyzer(
    private val model: Interpreter,
    private val onResult: (detections: List<Detection>, inferenceMs: Long) -> Unit
) {

    companion object {
        const val INPUT_SIZE        = 640
        const val CONFIDENCE_THRESH = 0.60f
        const val IOU_THRESH        = 0.40f

        val CLASS_NAMES = arrayOf(
            "CacaoPrimera",   // 0
            "CacaoSegunda",   // 1
            "Mohoso"          // 2
        )
    }

    private val inputBuffer: ByteBuffer = ByteBuffer
        .allocateDirect(1 * INPUT_SIZE * INPUT_SIZE * 3 * 4)
        .apply { order(ByteOrder.nativeOrder()) }

    private var outputShape: IntArray? = null

    /**
     * Analiza un Bitmap ya girado y devuelve las detecciones.
     * Las coordenadas de cada Detection están normalizadas [0,1]
     * relativas al tamaño del bitmap de entrada.
     */
    fun analyzeBitmap(bitmap: Bitmap): List<Detection> {
        return try {
            val scaled = Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true)
            fillInputBuffer(scaled)

            if (outputShape == null) outputShape = model.getOutputTensor(0).shape()
            val shape = outputShape!!
            val outputBuffer = Array(1) { Array(shape[1]) { FloatArray(shape[2]) } }

            model.run(inputBuffer, outputBuffer)

            parseDetections(outputBuffer[0], shape)
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun rotateBitmap(src: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return src
        val m = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    private fun fillInputBuffer(bitmap: Bitmap) {
        inputBuffer.rewind()
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        for (px in pixels) {
            inputBuffer.putFloat(((px shr 16) and 0xFF) / 255f)
            inputBuffer.putFloat(((px shr 8)  and 0xFF) / 255f)
            inputBuffer.putFloat((px           and 0xFF) / 255f)
        }
    }

    /**
     * Ultralytics YOLOv8/v11 TFLite exporta en forma [1, 4+num_classes, 8400] (transpuesto).
     * Las coordenadas cx,cy,w,h están normalizadas [0,1] respecto al input (640×640).
     */
    private fun parseDetections(raw: Array<FloatArray>, shape: IntArray): List<Detection> {
        val rows = shape[1]
        val cols = shape[2]

        // Transponer si viene en formato [campos, boxes]
        val matrix: Array<FloatArray> = if (rows < cols) {
            Array(cols) { bi -> FloatArray(rows) { fi -> raw[fi][bi] } }
        } else raw

        val numFields  = matrix[0].size
        val numClasses = (numFields - 4).coerceAtLeast(1)
        val candidates = mutableListOf<Detection>()

        for (box in matrix) {
            val cx = box[0]; val cy = box[1]; val bw = box[2]; val bh = box[3]

            val classScores = FloatArray(numClasses) { i -> box[4 + i] }
            val classIdx    = classScores.indices.maxByOrNull { classScores[it] } ?: continue
            val confidence  = classScores[classIdx]

            if (confidence < CONFIDENCE_THRESH) continue

            // cx,cy,w,h → x1,y1,x2,y2 normalizados [0,1]
            val x1 = (cx - bw / 2f).coerceIn(0f, 1f)
            val y1 = (cy - bh / 2f).coerceIn(0f, 1f)
            val x2 = (cx + bw / 2f).coerceIn(0f, 1f)
            val y2 = (cy + bh / 2f).coerceIn(0f, 1f)

            val name = if (classIdx < CLASS_NAMES.size) CLASS_NAMES[classIdx] else "Clase $classIdx"
            candidates.add(Detection(name, confidence, x1, y1, x2, y2))
        }

        return nms(candidates)
    }

    private fun nms(boxes: List<Detection>): List<Detection> {
        val sorted = boxes.sortedByDescending { it.confidence }.toMutableList()
        val kept   = mutableListOf<Detection>()
        while (sorted.isNotEmpty()) {
            val best = sorted.removeAt(0)
            kept.add(best)
            sorted.removeAll { iou(best, it) > IOU_THRESH }
        }
        return kept
    }

    private fun iou(a: Detection, b: Detection): Float {
        val ix1 = maxOf(a.x1, b.x1); val iy1 = maxOf(a.y1, b.y1)
        val ix2 = minOf(a.x2, b.x2); val iy2 = minOf(a.y2, b.y2)
        val inter = maxOf(0f, ix2 - ix1) * maxOf(0f, iy2 - iy1)
        val union = (a.x2-a.x1)*(a.y2-a.y1) + (b.x2-b.x1)*(b.y2-b.y1) - inter
        return if (union <= 0f) 0f else inter / union
    }

    data class Detection(
        val className:  String,
        val confidence: Float,
        val x1: Float = 0f,
        val y1: Float = 0f,
        val x2: Float = 1f,
        val y2: Float = 1f
    )
}