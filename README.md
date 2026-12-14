# Sistem Pengecekan Kelengkapan Alat Tulis Ujian

Aplikasi Android untuk mengecek kelengkapan alat tulis ujian (pensil, penghapus, rautan, penggaris) menggunakan deteksi objek **YOLO11n**. Model berjalan lokal di HP (TFLite), tanpa server dan tanpa internet.

> Anggota: **[Defvi Puriyuniar Wulandari 3D]**

## Masalah yang diselesaikan
Pengecekan alat tulis peserta sebelum ujian umumnya manual: lambat dan bergantung pada ketelitian pengawas. Aplikasi ini memeriksa kelengkapan empat alat dari kamera dan langsung menampilkan **lengkap** atau **belum lengkap** beserta alat yang kurang.

## Fitur
- Kamera live dengan kotak deteksi (label dan confidence) secara langsung
- Tombol **Capture** untuk membekukan frame, lalu popup lengkap/belum lengkap
- **Pilih Foto** dari galeri
- Daftar centang ✓/✗ per alat dan slider confidence
- Tab **Informasi**: akurasi model, rincian per kelas, dataset, dan pengaturan training

## Dataset
- **Sumber publik:** Stationery v7 oleh *Lalaworkspace*, Roboflow Universe, lisensi **CC BY 4.0**
  Tautan: (https://universe.roboflow.com/lalaworkspace/stationery-l7qrn)
- **Foto sendiri:** dikumpulkan dan dianotasi sendiri di Roboflow, lalu digabung dengan dataset publik di atas
- **Dataset gabungan:** Stationery-UAS versi 1, total 2.595 gambar
  Tautan: (https://universe.roboflow.com/defvis-workspace/stationery-uas/dataset/1)
- **Kelas (4):** `pencil`, `eraser`, `pencil sharpener`, `ruler`
- **Pembagian:** Train 2.265 gambar (5 diabaikan karena label rusak), Valid 110, Test 201

## Model dan hasil
Model: YOLO11n pre-trained (transfer learning), 30 epoch, ukuran gambar 640, batch 16, Google Colab GPU T4.

| Data | Precision | Recall | mAP@0.5 |
|---|---|---|---|
| Training | 0,851 | 0,779 | 0,867 |
| Validasi | 0,848 | 0,760 | 0,819 |
| Testing | 0,799 | 0,665 | 0,769 |

Per kelas (testing): pencil 0,826 · ruler 0,794 · eraser 0,763 · pencil sharpener 0,693.

## Struktur repository
```
android/    Project Android Studio (Kotlin, CameraX, TFLite)
training/   Skrip ekspor ke TFLite (convert_tflite.py) dan catatan training
models/     best.pt, model.tflite, labels.txt
```

## Cara menjalankan
**Android**
1. Buka folder `android/` di Android Studio, tunggu Gradle sync.
2. Pastikan `model.tflite` dan `labels.txt` ada di `app/src/main/assets/`.
3. Sambungkan HP (USB debugging aktif), lalu klik Run.
4. Atau pasang APK dari halaman **Releases**.

**Ekspor model ke TFLite**
```
python training/convert_tflite.py
```

## Inovasi
- Hasil deteksi diubah menjadi **keputusan kelengkapan**, bukan hanya kotak dan label
- Berjalan lokal di HP, dua mode input (kamera live dan foto)
- Dataset gabungan data publik dan foto sendiri

## Keterbatasan
- Hanya 4 kelas alat
- Penghapus dan rautan paling lemah (contoh lebih sedikit dan bentuknya kecil)
- Masih ada deteksi palsu dan hasil dipengaruhi pencahayaan, sudut, serta latar
- Waktu proses di HP sekitar 1 detik per gambar (bergantung perangkat)

## Rencana pengembangan
- Menambah foto dan kelas, membersihkan label di Roboflow
- Aturan satu kotak terbaik per jenis alat dan riwayat pemeriksaan

## Kredit
- Dataset: Lalaworkspace, *Stationery* (Roboflow Universe), CC BY 4.0
- Model: Ultralytics YOLO11

## Unduh Aplikasi
[Unduh APK (app-debug.apk)](https://github.com/7defvi/uas-deteksi-alat-tulis/releases)