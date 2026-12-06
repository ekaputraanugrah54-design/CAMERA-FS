camera.fs — project awal Android Native
======================================

TARGET
- Android 6.0+ (minSdk 23); targetSdk 28 untuk kompatibilitas perangkat lama.
- Dirancang sebagai fondasi ringan untuk diuji pada Realme 3 Android 10.

CARA MEMBUAT APK TANPA KOMPUTER
1. Buat/login akun GitHub melalui browser HP.
2. Buat repository baru bernama camera-fs.
3. Upload seluruh isi ZIP ini ke repository (bukan folder ZIP-nya).
4. Buka tab Actions, pilih workflow "Build camera.fs APK".
5. Tekan Run workflow dan tunggu sampai selesai.
6. Buka hasil workflow yang berhasil, unduh artifact camera-fs-debug-apk.
7. Ekstrak artifact ZIP, lalu instal app-debug.apk. Izinkan instalasi dari sumber tersebut bila Android meminta.

CATATAN FITUR VERSI 0.1.0
- Foto dan preview kamera memakai CameraX.
- Video HD memakai CameraX Recorder.
- Live mode versi awal menyimpan foto lalu merekam klip pendek SETELAH tombol ditekan.
  Ini belum setara Live Photo iPhone yang memiliki buffer gerakan sebelum dan sesudah shutter.
  Implementasi pre-roll memerlukan pipeline frame-buffer/encoder khusus dan pengujian perangkat.
- "Sinematik" saat ini menggunakan jalur rekam video HD biasa; belum ada depth blur sinematik.
- LUD versi awal hanya mengimpor dan memvalidasi JSON, belum menerapkan preset ke pipeline gambar.
- HDR, Night mode, Portrait, 4K/60fps, dan stabilisasi tidak dijanjikan karena tergantung dukungan sensor/API perangkat.

KEAMANAN
- Aplikasi tidak memiliki INTERNET permission dan tidak mengirim media ke server.
- LUD hanya dibaca sebagai JSON, tidak dieksekusi sebagai kode.
- Ini debug build, belum ditandatangani sebagai rilis produksi.
- Periksa izin kamera/mikrofon sebelum digunakan. Rekaman video versi awal tidak mengaktifkan audio.

PENTING
Ini starter project untuk build dan pengujian, bukan APK yang sudah diuji pada Realme 3.
Jangan menganggap bebas bug sebelum diuji. Laporkan log error/build untuk diperbaiki.
