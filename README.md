<div align="center">
  <img src="assets/logo.svg" alt="Logo Meshly" width="120">

  # Meshly

  **Viewer model 3D .glb / .gltf untuk Android**

  [![Build](https://github.com/Aswhalen82/cloner-/actions/workflows/build-apk.yml/badge.svg)](https://github.com/Aswhalen82/cloner-/actions/workflows/build-apk.yml)
  [![Rilis](https://img.shields.io/badge/rilis-v1.9-38BDF8)](https://github.com/Aswhalen82/cloner-/releases/latest)
  [![Lisensi](https://img.shields.io/badge/lisensi-MIT-9FB3C8)](LICENSE)
</div>

---

Meshly membuka file model 3D **GLB/glTF** langsung di HP dengan inspektur bergaya Blender:
pohon node, daftar animasi, explode view, sampai preset kamera. Semua dalam satu APK ringan,
tanpa iklan dan tanpa izin yang tidak perlu.

## Unduh APK

1. Buka [halaman Releases](https://github.com/Aswhalen82/cloner-/releases/latest) di repo ini
2. Download file `Meshly-v1.9.apk` dari rilis terbaru
3. Pasang di HP (Android 8.0 ke atas). Izinkan "install unknown apps" bila diminta

APK ditandatangani dengan kunci tetap, jadi pembaruan bisa dipasang menimpa versi lama tanpa uninstall.

## Fitur

| Fitur | Keterangan |
|---|---|
| Buka GLB/glTF | Dari penyimpanan atau dari aplikasi lain lewat "Open with" |
| Inspektur 4 tab | Info, Node, Animasi, dan Karakter, mirip panel Blender |
| Statistik model | Jumlah nodes, mesh, triangle, vertex, material, dan tekstur dihitung dari JSON GLB |
| Bongkar (explode view) | Slider untuk menjauhkan tiap mesh dari pusat model |
| Sembunyikan / isolate | Sembunyikan bagian tertentu atau tampilkan hanya satu bagian |
| Preset kamera | Bebas, Depan, Atas, Samping |
| Slider cahaya | Atur kecerahan scene dari 0.2x sampai 2x |
| Turntable | Putar otomatis model dengan slider kecepatan |
| File terakhir | Daftar 5 file terakhir, klik untuk membuka lagi |
| Mode Rakit | Bikin kubus, bola, silinder, dan plane langsung dari app |
| Editor objek | Atur posisi, rotasi, skala, warna lewat bottom sheet yang bisa ditutup; duplikat, reset, hapus objek |
| Lantai & grid | Mode Rakit langsung punya lantai dan grid, bisa dihapus kapan saja |
| Preset kamera Rakit | Empat sudut pandang cepat: Bebas, Depan, Atas, Samping |
| Sorotan seleksi | Objek yang dipilih dapet glow transparan di bawahnya |
| Export GLB | Simpan hasil rakitan sebagai file .glb untuk Blender atau game engine |

## Cara pakai

1. Buka Meshly, tekan **Buka** lalu pilih file .glb atau .gltf
2. Atau dari file manager, tekan file lalu pilih **Open with** dan pilih Meshly
3. Geser model dengan satu jari, zoom dengan dua jari
4. Buka panel inspektur untuk menggali lebih detail

## Format file

- GLB / glTF: didukung penuh
- STL / OBJ: belum didukung, konversi dulu ke GLB (misalnya via Blender: File, Export, glTF 2.0)

## Teknologi

- Kotlin 2.3.21 + Jetpack Compose (BOM 2026.05.01)
- [SceneView 4.18.0](https://github.com/sceneview/sceneview) di atas Filament
- minSdk 26 (Android 8.0), target SDK 36, arm64-v8a, R8
- Build otomatis via GitHub Actions: setiap push ke main menghasilkan APK baru dan GitHub Release

## Build manual

Buka di Android Studio (JDK 21) lalu Run, atau biarkan GitHub Actions membangun secara otomatis.

## Riwayat versi

Lihat [CHANGELOG.md](CHANGELOG.md).

## Lisensi

[MIT](LICENSE)