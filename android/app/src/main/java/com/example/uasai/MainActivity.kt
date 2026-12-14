package com.example.uasai  // samakan dengan package project-mu

import android.Manifest
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.util.concurrent.Executors
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    // ====== DATA INFORMASI (sama dengan INFO di app.py; ubah jika angkanya berubah) ======
    private val infoDataset = "Stationery v7 (Lalaworkspace, Roboflow Universe, CC BY 4.0) + foto sendiri"
    private val infoSplit = listOf(
        "Train" to "2.265 gambar (5 diabaikan: label rusak)",
        "Valid" to "110 gambar",
        "Test" to "201 gambar"
    )
    private val infoTraining = listOf(
        "Model" to "YOLO11n pre-trained (transfer learning)",
        "Epoch" to "30",
        "Ukuran gambar" to "640",
        "Batch" to "16",
        "Perangkat" to "Google Colab, GPU T4"
    )
    // nama, precision, recall, mAP@0.5
    private val infoMetrik = listOf(
        listOf("Training", 0.851, 0.779, 0.867),
        listOf("Validasi", 0.848, 0.760, 0.819),
        listOf("Testing", 0.799, 0.665, 0.769)
    )
    private val infoPerKelas = listOf(
        "Training" to listOf(
            listOf("pencil", 0.942, 0.795, 0.909), listOf("ruler", 0.903, 0.777, 0.891),
            listOf("eraser", 0.853, 0.805, 0.887), listOf("pencil sharpener", 0.705, 0.741, 0.781)
        ),
        "Validasi" to listOf(
            listOf("pencil", 0.961, 0.917, 0.964), listOf("ruler", 0.871, 0.824, 0.814),
            listOf("pencil sharpener", 0.683, 0.833, 0.811), listOf("eraser", 0.878, 0.467, 0.689)
        ),
        "Testing" to listOf(
            listOf("pencil", 0.891, 0.727, 0.826), listOf("ruler", 0.852, 0.726, 0.794),
            listOf("eraser", 0.774, 0.625, 0.763), listOf("pencil sharpener", 0.679, 0.581, 0.693)
        )
    )

    private val warna = intArrayOf(
        Color.parseColor("#FF5D73"), Color.parseColor("#FFB020"),
        Color.parseColor("#2DD4BF"), Color.parseColor("#7C9CFF")
    )

    private class Hasil(val bmp: Bitmap, val dets: List<Deteksi>, val ms: Long)

    private lateinit var detector: Detector
    private lateinit var previewView: PreviewView
    private lateinit var overlay: OverlayView
    private lateinit var imageView: ImageView
    private lateinit var textView: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvConf: TextView
    private lateinit var sbConf: SeekBar
    private lateinit var panelDeteksi: View
    private lateinit var panelInfo: View
    private lateinit var btnTabDeteksi: Button
    private lateinit var btnTabInfo: Button
    private lateinit var btnCapture: Button

    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var confNow = 0.25f
    @Volatile private var beku = false          // true = menampilkan foto hasil capture/galeri
    @Volatile private var tabDeteksi = true
    @Volatile private var hasilTerakhir: Hasil? = null
    private var bmpBeku: Bitmap? = null         // foto asli yang sedang ditampilkan (capture/galeri)

    private val izinKamera = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) mulaiKamera()
        else {
            tvStatus.text = "Izin kamera ditolak"
            textView.text = "Aktifkan izin kamera di Pengaturan, atau pakai Pilih Foto."
        }
    }
    private val pilihFoto = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) prosesGaleri(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Beri jarak dari status bar (atas) dan tombol navigasi (bawah) agar tidak terpotong
        val root = findViewById<View>(R.id.main)
        val pad = dp(16)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.setPadding(pad + b.left, pad + b.top, pad + b.right, pad + b.bottom)
            insets
        }

        detector = Detector(this)

        previewView = findViewById(R.id.previewView)
        previewView.scaleType = PreviewView.ScaleType.FIT_CENTER
        previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        overlay = findViewById(R.id.overlay)
        overlay.kelas = detector.labels
        imageView = findViewById(R.id.imageView)
        textView = findViewById(R.id.textView)
        tvStatus = findViewById(R.id.tvStatus)
        tvConf = findViewById(R.id.tvConf)
        sbConf = findViewById(R.id.sbConf)
        panelDeteksi = findViewById(R.id.panelDeteksi)
        panelInfo = findViewById(R.id.panelInfo)
        btnTabDeteksi = findViewById(R.id.btnTabDeteksi)
        btnTabInfo = findViewById(R.id.btnTabInfo)
        btnCapture = findViewById(R.id.btnCapture)

        btnTabDeteksi.setOnClickListener { pilihTab(true) }
        btnTabInfo.setOnClickListener { pilihTab(false) }
        findViewById<Button>(R.id.btnPilih).setOnClickListener { pilihFoto.launch("image/*") }
        btnCapture.setOnClickListener { capture() }

        sbConf.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                confNow = 0.05f + 0.05f * p
                tvConf.text = "Confidence ${"%.2f".format(confNow)}"
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {
                // Jika sedang menampilkan foto, analisis ulang dengan confidence baru
                if (beku) bmpBeku?.let { deteksiFoto(it, false) }
            }
        })

        bangunInfo()
        pilihTab(true)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            mulaiKamera()
        } else {
            izinKamera.launch(Manifest.permission.CAMERA)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdown()
    }

    private fun pilihTab(deteksi: Boolean) {
        tabDeteksi = deteksi
        panelDeteksi.visibility = if (deteksi) View.VISIBLE else View.GONE
        panelInfo.visibility = if (deteksi) View.GONE else View.VISIBLE
        btnTabDeteksi.backgroundTintList = ColorStateList.valueOf(Color.parseColor(if (deteksi) "#14B8A6" else "#33FFFFFF"))
        btnTabInfo.backgroundTintList = ColorStateList.valueOf(Color.parseColor(if (deteksi) "#33FFFFFF" else "#14B8A6"))
    }

    // ====================== KAMERA LIVE ======================
    private fun mulaiKamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder()
                .setTargetAspectRatio(AspectRatio.RATIO_4_3)
                .build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val analisis = ImageAnalysis.Builder()
                .setTargetAspectRatio(AspectRatio.RATIO_4_3)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
            analisis.setAnalyzer(executor) { proxy -> analisisFrame(proxy) }
            try {
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analisis)
                tvStatus.text = "Kamera aktif"
            } catch (e: Exception) {
                tvStatus.text = "Kamera gagal dibuka"
                textView.text = e.message ?: ""
            }
        }, ContextCompat.getMainExecutor(this))
    }

    // Dipanggil untuk setiap frame kamera (di thread terpisah)
    private fun analisisFrame(proxy: ImageProxy) {
        try {
            if (!tabDeteksi || beku) return
            var bmp = proxy.toBitmap()
            val rot = proxy.imageInfo.rotationDegrees
            if (rot != 0) {
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height,
                    Matrix().apply { postRotate(rot.toFloat()) }, true)
            }
            val t = System.currentTimeMillis()
            val dets = jalankan(bmp, confNow)
            val ms = System.currentTimeMillis() - t
            hasilTerakhir = Hasil(bmp, dets, ms)
            runOnUiThread {
                if (!beku) {
                    overlay.set(dets, bmp.width, bmp.height)
                    tampilStatus(dets, false)
                }
            }
        } catch (e: Exception) {
            Log.e("LIVE", "Gagal menganalisis frame", e)
        } finally {
            proxy.close()
        }
    }

    // Interpreter tidak thread-safe, jadi panggilannya dikunci
    private fun jalankan(bmp: Bitmap, conf: Float): List<Deteksi> =
        synchronized(detector) { detector.detect(bmp, conf) }

    // ====================== CAPTURE ======================
    private fun capture() {
        if (beku) { setBeku(false); return }   // tombol berubah jadi "Kembali Live"
        val h = hasilTerakhir
        if (h == null) { Toast.makeText(this, "Kamera belum siap, tunggu sebentar", Toast.LENGTH_SHORT).show(); return }
        setBeku(true)
        bmpBeku = h.bmp
        imageView.setImageBitmap(gambarKotak(h.bmp, h.dets))
        tampilStatus(h.dets, true)
    }

    private fun setBeku(b: Boolean) {
        beku = b
        previewView.visibility = if (b) View.INVISIBLE else View.VISIBLE
        overlay.visibility = if (b) View.INVISIBLE else View.VISIBLE
        imageView.visibility = if (b) View.VISIBLE else View.GONE
        btnCapture.text = if (b) "▶ Kembali Live" else "📸 Capture"
        if (!b) {
            bmpBeku = null
            overlay.bersihkan()
            tvStatus.setTextColor(Color.WHITE)
            tvStatus.text = "Kamera aktif"
        }
    }

    // ====================== FOTO DARI GALERI ======================
    private fun prosesGaleri(uri: Uri) {
        val bmp = muat(uri)
        if (bmp == null) { textView.text = "Foto gagal dibaca"; return }
        setBeku(true)
        bmpBeku = bmp
        imageView.setImageBitmap(bmp)
        deteksiFoto(bmp, true)
    }

    private fun deteksiFoto(bmp: Bitmap, popup: Boolean) {
        tvStatus.setTextColor(Color.WHITE)
        tvStatus.text = "Mendeteksi..."
        val c = confNow
        thread {
            try {
                val dets = jalankan(bmp, c)
                runOnUiThread {
                    if (beku && bmpBeku === bmp) {
                        imageView.setImageBitmap(gambarKotak(bmp, dets))
                        tampilStatus(dets, popup)
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { textView.text = "Gagal mendeteksi:\n${e.message}" }
            }
        }
    }

    // ====================== TAMPILAN HASIL ======================
    private fun gambarKotak(asli: Bitmap, dets: List<Deteksi>): Bitmap {
        val hasil = asli.copy(Bitmap.Config.ARGB_8888, true)
        val kanvas = Canvas(hasil)
        val w = hasil.width.toFloat(); val h = hasil.height.toFloat()
        val garis = Paint().apply { style = Paint.Style.STROKE; strokeWidth = w / 150f }
        val isi = Paint().apply { style = Paint.Style.FILL }
        val teks = Paint().apply { color = Color.BLACK; textSize = w / 28f; isFakeBoldText = true }
        val kelas = detector.labels
        for (d in dets) {
            val c = warna[kelas.indexOf(d.label).coerceAtLeast(0) % warna.size]
            garis.color = c; isi.color = c
            val x1 = d.x1 * w; val y1 = d.y1 * h; val x2 = d.x2 * w; val y2 = d.y2 * h
            kanvas.drawRect(x1, y1, x2, y2, garis)

            // Label: tidak boleh terpotong di tepi atas atau kanan gambar
            val t = "${d.label} ${"%.2f".format(d.conf)}"
            val tw = teks.measureText(t) + 12
            val th = teks.textSize + 8
            var lx = x1
            var ly = y1 - th
            if (ly < 0f) ly = y1                      // tidak muat di atas -> taruh di dalam kotak
            if (lx + tw > w) lx = w - tw              // melewati tepi kanan -> geser ke kiri
            if (lx < 0f) lx = 0f
            kanvas.drawRect(lx, ly, lx + tw, ly + th, isi)
            kanvas.drawText(t, lx + 6, ly + th - 8, teks)
        }
        return hasil
    }

    // Banner status + daftar centang (✓ ada / ✗ belum ada)
    private fun tampilStatus(dets: List<Deteksi>, popup: Boolean) {
        val kelas = detector.labels
        val ketemu = dets.map { it.label }.toSet()
        val kurang = kelas.filter { it !in ketemu }
        if (kurang.isEmpty()) {
            tvStatus.setTextColor(Color.parseColor("#34D399"))
            tvStatus.text = "✓ Alat tulis lengkap"
        } else {
            tvStatus.setTextColor(Color.parseColor("#FBBF24"))
            tvStatus.text = "Belum lengkap: ${kurang.joinToString(", ")}"
        }

        val sb = SpannableStringBuilder()
        for ((i, k) in kelas.withIndex()) {
            val ok = k in ketemu
            val awal = sb.length
            sb.append(if (ok) "✓" else "✗")
            sb.setSpan(
                ForegroundColorSpan(Color.parseColor(if (ok) "#34D399" else "#FB7185")),
                awal, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            sb.append("  ").append(k)
            if (i < kelas.size - 1) sb.append("\n")
        }
        textView.text = sb

        if (popup) {
            AlertDialog.Builder(this)
                .setTitle(if (kurang.isEmpty()) "Alat tulis lengkap" else "Alat belum lengkap")
                .setMessage(if (kurang.isEmpty()) "Silakan masuk." else "Lengkapi alat: ${kurang.joinToString(", ")}.")
                .setPositiveButton("OK", null).show()
        }
    }

    // ====================== TAB INFORMASI ======================
    private val MP = ViewGroup.LayoutParams.MATCH_PARENT
    private val WC = ViewGroup.LayoutParams.WRAP_CONTENT
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    private fun tv(t: String, size: Float = 14f, color: String = "#FFFFFF", bold: Boolean = false) =
        TextView(this).apply {
            text = t; textSize = size; setTextColor(Color.parseColor(color))
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    private fun kartu(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_card)
        setPadding(dp(14), dp(12), dp(14), dp(12))
        layoutParams = LinearLayout.LayoutParams(MP, WC).apply { topMargin = dp(12) }
    }

    private fun judulKartu(t: String) = tv(t.uppercase(), 12f, "#8BA39E", true)

    private fun barisKV(k: String, v: String): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(MP, WC).apply { topMargin = dp(6) }
        addView(tv(k, 13f, "#8BA39E").apply { layoutParams = LinearLayout.LayoutParams(dp(105), WC) })
        addView(tv(v, 13f, "#FFFFFF", true).apply { layoutParams = LinearLayout.LayoutParams(0, WC, 1f) })
    }

    private fun barMetrik(nama: String, nilai: Double): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LinearLayout.LayoutParams(MP, WC).apply { topMargin = dp(6) }
        addView(tv(nama, 12f, "#8BA39E").apply { layoutParams = LinearLayout.LayoutParams(dp(74), WC) })
        addView(ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; progress = (nilai * 100).toInt()
            progressTintList = ColorStateList.valueOf(Color.parseColor("#2DD4BF"))
            layoutParams = LinearLayout.LayoutParams(0, dp(8), 1f).apply { marginEnd = dp(8) }
        })
        addView(tv("%.2f".format(nilai), 12f, "#FFFFFF", true))
    }

    private fun baris4(a: String, b: String, c: String, d: String, header: Boolean = false): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(MP, WC).apply { topMargin = dp(4) }
            val warnaTeks = if (header) "#8BA39E" else "#FFFFFF"
            addView(tv(a, 12f, warnaTeks, header).apply { layoutParams = LinearLayout.LayoutParams(0, WC, 2.2f) })
            for (x in listOf(b, c, d)) {
                addView(tv(x, 12f, warnaTeks, header).apply {
                    gravity = Gravity.END
                    layoutParams = LinearLayout.LayoutParams(0, WC, 1f)
                })
            }
        }

    private fun bangunInfo() {
        val box = findViewById<LinearLayout>(R.id.infoContainer)

        box.addView(tv("Akurasi Model", 18f, "#FFFFFF", true))
        for (m in infoMetrik) {
            val k = kartu()
            k.addView(judulKartu(m[0] as String))
            k.addView(tv("%.3f".format(m[3] as Double), 34f, "#2DD4BF", true))
            k.addView(tv("mAP@0.5", 12f, "#8BA39E"))
            k.addView(barMetrik("Precision", m[1] as Double))
            k.addView(barMetrik("Recall", m[2] as Double))
            box.addView(k)
        }

        val kk = kartu()
        kk.addView(judulKartu("Rincian per kelas"))
        for ((nama, rows) in infoPerKelas) {
            kk.addView(tv(nama, 14f, "#2DD4BF", true).apply { setPadding(0, dp(10), 0, 0) })
            kk.addView(baris4("Kelas", "P", "R", "mAP", true))
            for (r in rows) {
                kk.addView(baris4(r[0] as String, "%.2f".format(r[1] as Double),
                    "%.2f".format(r[2] as Double), "%.2f".format(r[3] as Double)))
            }
        }
        kk.addView(tv("Pensil paling baik, rautan paling lemah (contoh paling sedikit dan bentuknya kecil).",
            12f, "#8BA39E").apply { setPadding(0, dp(10), 0, 0) })
        box.addView(kk)

        val kd = kartu()
        kd.addView(judulKartu("Dataset"))
        kd.addView(tv(infoDataset, 13f).apply { setPadding(0, dp(6), 0, 0) })
        for ((k, v) in infoSplit) kd.addView(barisKV(k, v))
        box.addView(kd)

        val kt = kartu()
        kt.addView(judulKartu("Training"))
        for ((k, v) in infoTraining) kt.addView(barisKV(k, v))
        box.addView(kt)
    }

    // ====================== UTIL ======================
    // Baca foto galeri, kecilkan, dan putar sesuai EXIF
    private fun muat(uri: Uri): Bitmap? {
        val batas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, batas) }
        var skala = 1
        while (maxOf(batas.outWidth, batas.outHeight) / skala > 1600) skala *= 2
        val opsi = BitmapFactory.Options().apply { inSampleSize = skala }
        val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opsi) } ?: return null
        val derajat = contentResolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        if (derajat == 0f) return bmp
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(derajat) }, true)
    }
}