package com.example.modelviewer

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.sceneview.SceneView
import io.github.sceneview.math.Position
import io.github.sceneview.model.ModelInstance
import io.github.sceneview.rememberCameraManipulator
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberModelLoader
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val BgColor = Color(0xFF0B1220)
private val CardBg = Color(0xFF152238)
private val Accent = Color(0xFF38BDF8)
private val AccentDark = Color(0xFF06283D)
private val Muted = Color(0xFF9FB3C8)

private sealed interface UiState {
    data object Empty : UiState
    data object Loading : UiState
    data class Failed(val message: String) : UiState
    data object Ready : UiState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(initialUri: Uri?) {
    val context = LocalContext.current
    var modelUri by remember { mutableStateOf<Uri?>(initialUri) }
    var uiState by remember { mutableStateOf<UiState>(UiState.Empty) }
    var modelInstance by remember { mutableStateOf<ModelInstance?>(null) }

    val scope = rememberCoroutineScope()
    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)

    fun open(uri: Uri) {
        modelUri = uri
        uiState = UiState.Loading
        modelInstance = null
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Tidak bisa membaca file (izin akses ditolak?)")
                }
                if (bytes.size < 12) throw IllegalArgumentException("File terlalu kecil atau kosong.")

                // Cek isi file: GLB biner diawali teks "glTF", sedangkan .gltf berupa JSON.
                val magic = bytes.copyOfRange(0, 4).toString(Charsets.US_ASCII)
                val firstChar = bytes.firstOrNull {
                    it != ' '.code.toByte() && it != '\n'.code.toByte() &&
                        it != '\r'.code.toByte() && it != '\t'.code.toByte()
                }
                val isJson = firstChar != null && firstChar == '{'.code.toByte()
                if (magic != "glTF" && !isJson) {
                    throw IllegalArgumentException(
                        "File ini bukan GLB/glTF (kemungkinan STL/OBJ atau format lain). " +
                            "Konversi dulu ke GLB, misalnya dengan Blender: File > Export > glTF 2.0."
                    )
                }

                // createModelInstance wajib jalan di thread utama (Filament).
                modelInstance = modelLoader.createModelInstance(ByteBuffer.wrap(bytes))
                uiState = UiState.Ready
            } catch (e: Exception) {
                modelInstance = null
                uiState = UiState.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    val openDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) open(uri)
    }

    // Kalau dibuka lewat "Open with" dari file manager, langsung proses filenya.
    LaunchedEffect(Unit) {
        initialUri?.let { open(it) }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            background = BgColor,
            surface = CardBg,
        )
    ) {
        Scaffold(
            containerColor = BgColor,
            topBar = {
                TopAppBar(
                    title = { Text("3D Viewer", fontWeight = FontWeight.SemiBold) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = BgColor),
                    actions = {
                        if (uiState is UiState.Ready || uiState is UiState.Failed) {
                            TextButton(onClick = { openDocument.launch(arrayOf("*/*")) }) {
                                Text("Ganti file", color = Accent)
                            }
                        }
                    },
                )
            },
        ) { padding ->
            Box(
                Modifier
                    .padding(padding)
                    .fillMaxSize()
            ) {
                SceneView(
                    modifier = Modifier.fillMaxSize(),
                    engine = engine,
                    modelLoader = modelLoader,
                    // Kamera eksplisit: model berukuran 1 unit tampil utuh di tengah layar.
                    cameraNode = rememberCameraNode(engine) { position = Position(0f, 0.6f, 2.8f) },
                    cameraManipulator = rememberCameraManipulator(
                        orbitHomePosition = Position(0f, 0.6f, 2.8f),
                        targetPosition = Position(0f, 0f, 0f),
                    ),
                ) {
                    // ModelNode adalah member dari blok ini; tidak perlu import.
                    modelInstance?.let { inst ->
                        ModelNode(modelInstance = inst, scaleToUnits = 1f, autoAnimate = true)
                    }
                }

                when (val s = uiState) {
                    UiState.Empty -> OverlayCard(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        title = "Belum ada model",
                        message = "Tekan tombol di bawah untuk membuka file .glb, " +
                            "atau buka dari file manager lewat 'Open with'.",
                    )

                    UiState.Loading -> Card(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = CardBg),
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CircularProgressIndicator(color = Accent)
                            Spacer(Modifier.height(16.dp))
                            Text("Memuat model…", fontWeight = FontWeight.Medium)
                            modelUri?.lastPathSegment?.let {
                                Text(
                                    it.substringAfterLast('/'),
                                    color = Muted,
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }

                    is UiState.Failed -> Card(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = CardBg),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("Gagal memuat model", fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                s.message,
                                color = Muted,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { openDocument.launch(arrayOf("*/*")) },
                                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = AccentDark),
                            ) { Text("Coba file lain") }
                            Text(
                                "Catatan: STL/OBJ belum didukung, konversi dulu ke GLB.",
                                color = Muted,
                                style = MaterialTheme.typography.labelSmall,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    UiState.Ready -> Unit
                }

                Button(
                    onClick = { openDocument.launch(arrayOf("*/*")) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(16.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = AccentDark),
                ) {
                    Text(
                        if (modelUri == null) "Buka file .glb" else "Buka file lain",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun OverlayCard(modifier: Modifier, title: String, message: String) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardBg),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                message,
                color = Muted,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
        }
    }
}
