# MultCam

Aplikasi kamera Android native berbasis Kotlin dan CameraX. Nama aplikasi/launcher adalah **MultCam**.

## Fitur

- Pratinjau kamera langsung.
- Ambil foto dan simpan ke `Pictures/MultCam`.
- Rekam video MP4 dan simpan ke `Movies/MultCam`.
- Kamera depan dan belakang.
- Flash foto: OFF, AUTO, dan ON (bergantung dukungan perangkat).
- Senter/torch.
- Filter foto: Asli, Hangat, Hitam-Putih, Vintage, dan Dingin.
- Foto Hidup: menyimpan satu foto dan satu klip MP4 singkat tanpa suara sebagai dua file terpisah.
- Timer foto OFF, 3 detik, dan 10 detik.
- Garis bantu komposisi 3×3.
- Zoom digital dan buka galeri.

## Build APK melalui GitHub Actions

Workflow sudah disertakan di `.github/workflows/build-apk.yml`.

1. Buat repository baru di GitHub. Contoh nama: `MultCam-Android`.
2. Unggah **seluruh isi ZIP ini ke bagian paling atas/root repository**. Pastikan folder `.github` ikut terunggah; jangan hanya mengunggah folder `app`.
3. Pastikan file `settings.gradle`, `build.gradle`, folder `app`, dan folder `.github` terlihat di halaman utama repository.
4. Buka tab **Actions**. Jika GitHub meminta izin menjalankan workflow, pilih **I understand my workflows, go ahead and enable them**.
5. Pilih workflow **Build MultCam APK**, lalu tekan **Run workflow**. Workflow juga berjalan otomatis setiap kali ada push ke branch `main` atau `master`.
6. Tunggu sampai run berstatus hijau **Success**. Buka run tersebut, gulir ke bagian **Artifacts**, lalu unduh `MultCam-debug-apk`.
7. Ekstrak file artifact. APK yang bisa dipasang bernama `MultCam-v1.1-debug.apk`.

File `.sha256` di artifact berisi checksum untuk memeriksa integritas APK.

## Catatan

- GitHub Actions mengompilasi APK ketika workflow dijalankan; ZIP ini adalah source project siap unggah, bukan file APK hasil kompilasi.
- APK yang dihasilkan adalah **debug APK** untuk pengujian/pemasangan manual. Ini belum merupakan APK release yang ditandatangani dengan kunci pribadi untuk distribusi produksi.
- Build memakai JDK 17, Gradle 8.9, Android SDK Platform 35, dan Build Tools 35.0.0.
- Minimum Android aplikasi: Android 8.0 (API 26).
- Fitur seperti flash, zoom, FHD, dan pemrosesan preview bergantung pada kemampuan perangkat.
