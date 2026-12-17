# Panduan Build APK MultCam di GitHub

1. Buat repository GitHub baru.
2. Ekstrak ZIP siap-GitHub ini dan unggah semua isinya ke root repository, termasuk folder tersembunyi `.github`.
3. Buka tab **Actions**.
4. Jalankan workflow **Build MultCam APK** dengan tombol **Run workflow**.
5. Setelah proses berstatus **Success**, buka halaman run dan unduh artifact **MultCam-debug-apk** di bagian Artifacts.
6. Ekstrak artifact untuk mendapatkan `MultCam-v1.1-debug.apk`.

Workflow otomatis juga berjalan ketika ada perubahan yang di-push ke branch `main` atau `master`.

**Penting:** APK baru dibuat di server GitHub Actions ketika workflow dijalankan. ZIP ini berisi source code dan konfigurasi build, bukan APK yang sudah dikompilasi.
