package com.example.uasai  // samakan dengan package project-mu

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

// Lapisan transparan di atas preview kamera untuk menggambar kotak deteksi
class OverlayView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private var dets: List<Deteksi> = emptyList()
    private var fw = 0
    private var fh = 0
    var kelas: List<String> = emptyList()

    private val warna = intArrayOf(
        Color.parseColor("#FF5D73"), Color.parseColor("#FFB020"),
        Color.parseColor("#2DD4BF"), Color.parseColor("#7C9CFF")
    )
    private val garis = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 6f; isAntiAlias = true }
    private val isi = Paint().apply { style = Paint.Style.FILL }
    private val teks = Paint().apply { color = Color.BLACK; textSize = 34f; isFakeBoldText = true; isAntiAlias = true }

    fun set(d: List<Deteksi>, frameW: Int, frameH: Int) {
        dets = d; fw = frameW; fh = frameH
        invalidate()
    }

    fun bersihkan() { dets = emptyList(); invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (fw == 0 || fh == 0) return
        // Frame ditampilkan "fit center" di dalam view, jadi hitung skala dan offset yang sama
        val s = minOf(width.toFloat() / fw, height.toFloat() / fh)
        val ox = (width - fw * s) / 2f
        val oy = (height - fh * s) / 2f
        val kanan = ox + fw * s
        for (d in dets) {
            val c = warna[kelas.indexOf(d.label).coerceAtLeast(0) % warna.size]
            garis.color = c; isi.color = c
            val x1 = ox + d.x1 * fw * s; val y1 = oy + d.y1 * fh * s
            val x2 = ox + d.x2 * fw * s; val y2 = oy + d.y2 * fh * s
            canvas.drawRect(x1, y1, x2, y2, garis)

            // Label: tidak boleh terpotong di tepi atas atau kanan
            val t = "${d.label} ${"%.2f".format(d.conf)}"
            val tw = teks.measureText(t) + 12
            val th = teks.textSize + 8
            var lx = x1
            var ly = y1 - th
            if (ly < oy) ly = y1                      // tidak muat di atas -> taruh di dalam kotak
            if (lx + tw > kanan) lx = kanan - tw      // melewati tepi kanan -> geser ke kiri
            if (lx < ox) lx = ox
            canvas.drawRect(lx, ly, lx + tw, ly + th, isi)
            canvas.drawText(t, lx + 6, ly + th - 8, teks)
        }
    }
}