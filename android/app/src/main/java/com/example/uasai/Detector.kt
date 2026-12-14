package com.example.uasai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

data class Deteksi(val label: String, val conf: Float, val x1: Float, val y1: Float, val x2: Float, val y2: Float)

class Detector(context: Context) {

    private val interpreter: Interpreter
    val labels: List<String>

    init {
        val fd = context.assets.openFd("model.tflite")
        val buffer = FileInputStream(fd.fileDescriptor).channel
            .map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
        interpreter = Interpreter(buffer)
        labels = context.assets.open("labels.txt").bufferedReader().readLines()
            .map { it.trim() }.filter { it.isNotEmpty() }
        Log.d("TFL", "input=${interpreter.getInputTensor(0).shape().toList()} " +
            "output=${interpreter.getOutputTensor(0).shape().toList()} labels=${labels.size}")
    }

    fun detect(bitmap: Bitmap, confMin: Float = 0.25f, iouMax: Float = 0.45f): List<Deteksi> {
        // --- Input: baca bentuk dari model (NHWC [1,640,640,3] atau NCHW [1,3,640,640]) ---
        val inShape = interpreter.getInputTensor(0).shape()
        val nchw = inShape[1] == 3
        val size = if (nchw) inShape[2] else inShape[1]

        val resized = Bitmap.createScaledBitmap(bitmap, size, size, true)
        val pixels = IntArray(size * size)
        resized.getPixels(pixels, 0, size, 0, 0, size, size)

        val input = ByteBuffer.allocateDirect(4 * size * size * 3).order(ByteOrder.nativeOrder())
        if (nchw) {
            for (p in pixels) input.putFloat(((p shr 16) and 0xFF) / 255f)
            for (p in pixels) input.putFloat(((p shr 8) and 0xFF) / 255f)
            for (p in pixels) input.putFloat((p and 0xFF) / 255f)
        } else {
            for (p in pixels) {
                input.putFloat(((p shr 16) and 0xFF) / 255f) // R
                input.putFloat(((p shr 8) and 0xFF) / 255f)  // G
                input.putFloat((p and 0xFF) / 255f)          // B
            }
        }
        input.rewind()

        // --- Output: biasanya [1, 4+jumlahKelas, 8400] ---
        val os = interpreter.getOutputTensor(0).shape()
        val out = Array(1) { Array(os[1]) { FloatArray(os[2]) } }
        interpreter.run(input, out)

        val chFirst = os[1] < os[2]
        val n = if (chFirst) os[2] else os[1]
        val c = if (chFirst) os[1] else os[2]
        val nc = c - 4
        fun v(ch: Int, i: Int): Float = if (chFirst) out[0][ch][i] else out[0][i][ch]

        val kandidat = mutableListOf<Deteksi>()
        for (i in 0 until n) {
            var best = 0; var skor = 0f
            for (k in 0 until nc) {
                val s = v(4 + k, i)
                if (s > skor) { skor = s; best = k }
            }
            if (skor < confMin) continue

            var cx = v(0, i); var cy = v(1, i); var w = v(2, i); var h = v(3, i)
            // Jika nilainya piksel (bukan 0..1), normalkan
            if (cx > 1.5f || cy > 1.5f || w > 1.5f || h > 1.5f) {
                cx /= size; cy /= size; w /= size; h /= size
            }
            kandidat.add(Deteksi(
                labels.getOrElse(best) { "kelas$best" }, skor,
                (cx - w / 2).coerceIn(0f, 1f), (cy - h / 2).coerceIn(0f, 1f),
                (cx + w / 2).coerceIn(0f, 1f), (cy + h / 2).coerceIn(0f, 1f)
            ))
        }
        return nms(kandidat, iouMax)
    }

    // Non-Maximum Suppression per kelas
    private fun nms(dets: List<Deteksi>, iouMax: Float): List<Deteksi> {
        val hasil = mutableListOf<Deteksi>()
        for ((_, grup) in dets.groupBy { it.label }) {
            val urut = grup.sortedByDescending { it.conf }.toMutableList()
            while (urut.isNotEmpty()) {
                val a = urut.removeAt(0)
                hasil.add(a)
                urut.removeAll { iou(a, it) > iouMax }
            }
        }
        return hasil
    }

    private fun iou(a: Deteksi, b: Deteksi): Float {
        val ix = maxOf(0f, minOf(a.x2, b.x2) - maxOf(a.x1, b.x1))
        val iy = maxOf(0f, minOf(a.y2, b.y2) - maxOf(a.y1, b.y1))
        val inter = ix * iy
        val uni = (a.x2 - a.x1) * (a.y2 - a.y1) + (b.x2 - b.x1) * (b.y2 - b.y1) - inter
        return if (uni <= 0f) 0f else inter / uni
    }
}
