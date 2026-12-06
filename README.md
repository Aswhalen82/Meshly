# cloner- — 3D Model Viewer APK

Aplikasi Android untuk membuka file 3D model (GLB, glTF, STL, OBJ) langsung di HP.
Stack: Kotlin + Jetpack Compose + SceneView 4.x (Google Filament).

## Build APK

APK di-build otomatis oleh GitHub Actions setiap push ke branch `main`
(workflow: `.github/workflows/build-apk.yml`). Download APK hasil build dari tab
**Actions** → run workflow terbaru → bagian **Artifacts** → `app-debug-apk`.

## Build lokal

1. Buka di Android Studio, tunggu Gradle sync.
2. Run di device/emulator, atau: `gradle :app:assembleDebug`
3. APK ada di `app/build/outputs/apk/debug/`.
