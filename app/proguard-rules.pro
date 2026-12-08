# SceneView + Filament memakai JNI dan state internal yang tidak boleh di-strip R8.
-keep class com.google.filament.** { *; }
-keep class com.google.android.filament.** { *; }
-keep class io.github.sceneview.** { *; }
-dontwarn com.google.android.filament.**
-dontwarn io.github.sceneview.**
