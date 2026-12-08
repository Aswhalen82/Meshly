# Meshly — 3D Model Viewer (Android)

Aplikasi Android untuk membuka file model 3D **.glb / .gltf** langsung di HP.
Dibangun dengan Kotlin + Jetpack Compose + [SceneView/Filament](https://github.com/sceneview/sceneview).

## Download APK

1. Buka halaman **Releases** di repo ini
2. Download file `Meshly-vX.Y.apk` dari rilis terbaru
3. Pasang di HP (Android 8.0 ke atas). Izinkan "install unknown apps" bila diminta.

APK ditandatangani dengan kunci tetap, jadi pembaruan bisa dipasang menimpa versi lama tanpa uninstall.

## Fitur

- Buka file GLB/glTF dari penyimpanan, atau dari aplikasi lain lewat "Open with"
- Daftar file terakhir dibuka (klik untuk membuka lagi)
- Putar otomatis (turntable) dan reset tampilan
- Info file (nama + ukuran)
- Build otomatis: setiap push ke main, GitHub Actions membuat APK baru + GitHub Release

## Format file

- GLB / glTF: didukung penuh
- STL / OBJ: belum didukung, konversi dulu ke GLB (misalnya via Blender: File → Export → glTF 2.0)

## Build manual

Buka di Android Studio (JDK 21) lalu Run, atau biarkan GitHub Actions membangun secara otomatis.
