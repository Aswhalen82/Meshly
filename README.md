# cloner- — 3D Model Viewer APK

Aplikasi Android untuk membuka file 3D model (GLB, glTF, STL, OBJ) langsung di HP.
Stack: Kotlin + Jetpack Compose + SceneView 4.18.0 (Google Filament).

## Build APK

APK di-build otomatis oleh GitHub Actions setiap push ke branch `main`
(workflow: `.github/workflows/build-apk.yml`). Download APK hasil build dari tab
**Actions** → run workflow terbaru → bagian **Artifacts** → `app-debug-apk`.

## Catatan versi

- SceneView **4.18.0** dipilih karena rilis 4.19+ mensyaratkan compileSdk 37,
  AGP 9.4+, Kotlin 2.3+, dan JVM target 21. Project ini memakai compileSdk 36,
  AGP 8.13.0, Kotlin 2.2.21, JVM 17.
- Untuk upgrade ke SceneView terbaru (4.79.0), naikkan `compileSdk` ke 37,
  AGP ke 9.4.0+, Kotlin ke 2.3+, dan JVM target ke 21, lalu ganti dependency
  menjadi `io.github.sceneview:sceneview:4.79.0`.

## Build lokal

1. Buka di Android Studio, tunggu Gradle sync.
2. Run di device/emulator, atau: `gradle :app:assembleDebug`
3. APK ada di `app/build/outputs/apk/debug/`.
