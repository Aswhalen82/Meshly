package com.example.modelviewer

import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.sceneview.SceneView
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.model.ModelInstance
import io.github.sceneview.node.ModelNode
import io.github.sceneview.rememberCameraManipulator
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberModelLoader
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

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

private data class RecentEntry(val uri: String, val name: String, val size: Long, val ts: Long)

private fun loadRecents(prefs: SharedPreferences): List<RecentEntry> {
    return try {
        val arr = JSONArray(prefs.getString("recents", "[]") ?: "[]")
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            RecentEntry(o.getString("uri"), o.getString("name"), o.optLong("size"), o.optLong("ts"))
        }
    } catch (e: Exception) {
        emptyList()
    }
}

private fun saveRecents(prefs: SharedPreferences, list: List<RecentEntry>) {
    val arr = JSONArray()
    list.forEach { e ->
        arr.put(
            JSONObject()
                .put("uri", e.uri)
                .put("name", e.name)
                .put("size", e.size)
                .put("ts", e.ts)
        )
    }
    prefs.edit().putString("recents", arr.toString()).apply()
}

private fun fmtSize(bytes: Long): String = when {
    bytes >= 1_000_000 -> String.format("%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000 -> (bytes / 1_000).toString() + " KB"
    else -> bytes.toString() + " B"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(initialUri: Uri?) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("meshly", android.content.Context.MODE_PRIVATE) }

    var modelUri by remember { mutableStateOf<Uri?>(initialUri) }
    var uiState by remember { mutableStateOf<UiState>(UiState.Empty) }
    var modelInstance by remember { mutableStateOf<ModelInstance?>(null) }
    var loadedName by remember { mutableStateOf<String?>(null) }
    var loadedSize by remember { mutableStateOf<Long?>(null) }
    var recents by remember { mutableStateOf(loadRecents(prefs)) }

    // Turntable (putar otomatis) dan reset tampilan.
    var spin by remember { mutableStateOf(false) }
    var viewKey by remember { mutableIntStateOf(0) }
    var turntableNode by remember { mutableStateOf<ModelNode?>(null) }
    val lastFrame = remember { longArrayOf(0L) }

    val scope = rememberCoroutineScope()
    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)

    fun open(uri: Uri) {
        modelUri = uri
        uiState = UiState.Loading
        modelInstance = null
        scope.launch {
            try {
                // Izin baca permanen supaya file bisa dibuka lagi dari daftar "File terakhir".
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (e: Exception) {
                    // File dari "Open with" mungkin tidak bisa dipersistenkan; abaikan.
                }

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
                loadedName = uri.lastPathSegment?.substringAfterLast('/') ?: "model"
                loadedSize = bytes.size.toLong()
                viewKey++
                spin = false
                uiState = UiState.Ready

                // Simpan ke daftar file terakhir (maksimal 5).
                val entry = RecentEntry(uri.toString(), loadedName ?: "model", bytes.size.toLong(), System.currentTimeMillis())
                recents = (listOf(entry) + recents.filter { it.uri != entry.uri }).take(5)
                saveRecents(prefs, recents)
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
                    title = {
                        Column {
                            Text("Meshly", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                            if (loadedName != null) {
                                Text(
                                    (loadedName ?: "") + "  ·  " + fmtSize(loadedSize ?: 0),
                                    color = Muted,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = BgColor),
                    actions = {
                        TextButton(onClick = { spin = !spin }) {
                            Text(if (spin) "Stop putar" else "Putar", color = Accent)
                        }
                        if (uiState is UiState.Ready) {
                            TextButton(onClick = { viewKey++ }) {
                                Text("Reset", color = Accent)
                            }
                        }
                        TextButton(onClick = { openDocument.launch(arrayOf("*/*")) }) {
                            Text("Buka", color = Accent)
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
                    cameraNode = key(viewKey) {
                        rememberCameraNode(engine) { position = Position(0f, 0.6f, 2.8f) }
                    },
                    cameraManipulator = key(viewKey) {
                        rememberCameraManipulator(
                            orbitHomePosition = Position(0f, 0.6f, 2.8f),
                            targetPosition = Position(0f, 0f, 0f),
                        )
                    },
                    onFrame = { frameTimeNanos ->
                        val node = turntableNode
                        if (spin && node != null) {
                            val dt = if (lastFrame[0] == 0L) 0f else (frameTimeNanos - lastFrame[0]) / 1_000_000_000f
                            node.rotation = Rotation(0f, (node.rotation.y + dt * 45f) % 360f, 0f)
                        }
                        lastFrame[0] = frameTimeNanos
                    },
                ) {
                    // ModelNode adalah member dari blok ini; composablenya tidak perlu import.
                    key(viewKey) {
                        modelInstance?.let { inst ->
                            ModelNode(
                                modelInstance = inst,
                                scaleToUnits = 1f,
                                autoAnimate = true,
                                apply = { turntableNode = this },
                            )
                        }
                    }
                }

                when (val s = uiState) {
                    UiState.Empty -> Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth()
                            .padding(24.dp)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("Meshly", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Buka file model 3D .glb langsung di HP",
                            color = Muted,
                            textAlign = TextAlign.Center,
                        )
                        if (recents.isNotEmpty()) {
                            Spacer(Modifier.height(24.dp))
                            Text("File terakhir", color = Muted, style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.height(8.dp))
                            recents.forEach { entry ->
                                Card(
                                    onClick = { open(Uri.parse(entry.uri)) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = CardBg),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                entry.name,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                fmtSize(entry.size),
                                                color = Muted,
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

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
