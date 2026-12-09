package com.example.modelviewer

import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.romainguy.kotlin.math.Float3
import io.github.sceneview.SceneView
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.model.ModelInstance
import io.github.sceneview.node.CameraNode as SvCameraNode
import io.github.sceneview.node.LightNode as SvLightNode
import io.github.sceneview.node.ModelNode
import io.github.sceneview.node.Node
import io.github.sceneview.node.RenderableNode as SvRenderableNode
import io.github.sceneview.rememberCameraManipulator
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberModelLoader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// ---------------------------------------------------------------------------
// Palet warna (biru gelap + aksen cyan/ungu)
// ---------------------------------------------------------------------------
private val BgColor = Color(0xFF0A101E)
private val BgColorTop = Color(0xFF101B30)
private val CardBg = Color(0xFF152238)
private val CardBgSoft = Color(0xFF132036)
private val Accent = Color(0xFF38BDF8)
private val Accent2 = Color(0xFFA78BFA)
private val AccentDark = Color(0xFF06283D)
private val Muted = Color(0xFF9FB3C8)
private val LineColor = Color(0x26FFFFFF)

private const val APP_VERSION = "1.7.1"

private sealed interface UiState {
    data object Empty : UiState
    data object Loading : UiState
    data class Failed(val message: String) : UiState
    data object Ready : UiState
}

private data class RecentEntry(val uri: String, val name: String, val size: Long, val ts: Long)

// ---------------------------------------------------------------------------
// Statistik model hasil parse JSON glTF
// ---------------------------------------------------------------------------
private data class ModelStats(
    val generator: String?,
    val nodeCount: Int,
    val meshCount: Int,
    val primitiveCount: Int,
    val vertices: Long,
    val triangles: Long,
    val materialCount: Int,
    val textureCount: Int,
    val animationCount: Int,
    val skinCount: Int
)

private fun parseModelStats(bytes: ByteArray): ModelStats? = try {
    val json: JSONObject = if (
        bytes.size >= 12 && bytes.copyOfRange(0, 4).toString(Charsets.US_ASCII) == "glTF"
    ) {
        // GLB biner: chunk JSON disimpan setelah 12 byte header.
        val buf = ByteBuffer.wrap(bytes, 12, bytes.size - 12).order(ByteOrder.LITTLE_ENDIAN)
        val chunkLen = buf.int
        val chunkType = ByteArray(4)
        buf.get(chunkType)
        val type = String(chunkType, Charsets.US_ASCII)
        require(type == "JSON") { "chunk bukan JSON" }
        val take = minOf(chunkLen, buf.remaining())
        val chunkData = ByteArray(take)
        buf.get(chunkData)
        JSONObject(String(chunkData, Charsets.UTF_8))
    } else {
        JSONObject(String(bytes, Charsets.UTF_8))
    }

    val accessors = json.optJSONArray("accessors")
    var vertices = 0L
    var triangles = 0L
    var primitives = 0
    val meshes = json.optJSONArray("meshes")
    if (meshes != null) {
        for (m in 0 until meshes.length()) {
            val mesh = meshes.optJSONObject(m) ?: continue
            val prims = mesh.optJSONArray("primitives") ?: continue
            for (p in 0 until prims.length()) {
                val prim = prims.optJSONObject(p) ?: continue
                primitives++
                val attrs = prim.optJSONObject("attributes")
                val posIdx = attrs?.optInt("POSITION", -1) ?: -1
                if (posIdx in 0 until (accessors?.length() ?: 0)) {
                    vertices += accessors!!.optJSONObject(posIdx)?.optLong("count", 0L) ?: 0L
                }
                val mode = prim.optInt("mode", 4)
                if (mode == 4) {
                    val idxAccessor = prim.optInt("indices", -1)
                    if (idxAccessor in 0 until (accessors?.length() ?: 0)) {
                        val c = accessors!!.optJSONObject(idxAccessor)?.optLong("count", 0L) ?: 0L
                        triangles += c / 3
                    }
                }
            }
        }
    }

    val asset = json.optJSONObject("asset")
    ModelStats(
        generator = asset?.optString("generator")?.takeIf { it.isNotBlank() },
        nodeCount = json.optJSONArray("nodes")?.length() ?: 0,
        meshCount = meshes?.length() ?: 0,
        primitiveCount = primitives,
        vertices = vertices,
        triangles = triangles,
        materialCount = json.optJSONArray("materials")?.length() ?: 0,
        textureCount = json.optJSONArray("textures")?.length() ?: 0,
        animationCount = json.optJSONArray("animations")?.length() ?: 0,
        skinCount = json.optJSONArray("skins")?.length() ?: 0
    )
} catch (e: Exception) {
    null
}

// ---------------------------------------------------------------------------
// Util kecil
// ---------------------------------------------------------------------------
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

private fun fmtNum(n: Long): String = when {
    n >= 1_000_000 -> String.format("%.1f jt", n / 1_000_000.0)
    n >= 10_000 -> String.format("%.1f rb", n / 1_000.0)
    else -> n.toString()
}

private fun fmt3(v: Float3, unit: String = ""): String =
    "%.2f × %.2f × %.2f%s".format(
        (v.x * 100).roundToInt() / 100f,
        (v.y * 100).roundToInt() / 100f,
        (v.z * 100).roundToInt() / 100f,
        unit
    )

private data class NodeRow(val index: Int, val node: Node, val depth: Int, val type: String)

private fun nodeTypeLabel(node: Node): String = when (node) {
    is SvRenderableNode -> "Mesh"
    is SvLightNode -> "Lampu"
    is SvCameraNode -> "Kamera"
    else -> "Grup"
}

// ---------------------------------------------------------------------------
// Komponen UI kecil
// ---------------------------------------------------------------------------
@Composable
private fun GlassCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .background(CardBgSoft.copy(alpha = 0.88f), RoundedCornerShape(16.dp))
            .border(1.dp, LineColor, RoundedCornerShape(16.dp))
    ) { content() }
}

@Composable
private fun PillButton(
    label: String,
    active: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .background(
                if (active) Accent.copy(alpha = 0.22f) else CardBg.copy(alpha = 0.82f),
                RoundedCornerShape(50)
            )
            .border(
                1.dp,
                if (active) Accent.copy(alpha = 0.8f) else LineColor,
                RoundedCornerShape(50)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        Text(
            label,
            color = if (active) Accent else Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun StatCell(label: String, value: String) {
    GlassCard(Modifier.padding(4.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(value, color = Accent, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.height(2.dp))
            Text(label, color = Muted, fontSize = 11.sp)
        }
    }
}

// Posisi awal kamera untuk tiap preset (Bebas/Depan/Atas/Samping).
private fun presetPos(preset: Int): Position = when (preset) {
    1 -> Position(0f, 0f, 3f)
    2 -> Position(0.4f, 3f, 0.4f)
    3 -> Position(3f, 0.6f, 0f)
    else -> Position(0f, 0.6f, 2.8f)
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, color = Muted, fontSize = 13.sp, modifier = Modifier.width(130.dp))
        Text(value, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
    }
}

// ---------------------------------------------------------------------------
// Layar utama
// ---------------------------------------------------------------------------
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
    var modelStats by remember { mutableStateOf<ModelStats?>(null) }

    var modelNode by remember { mutableStateOf<ModelNode?>(null) }
    var spin by remember { mutableStateOf(false) }
    var spinSpeed by remember { mutableStateOf(45f) }
    var viewKey by remember { mutableIntStateOf(0) }
    val lastFrame = remember { longArrayOf(0L) }

    // Inspektur
    var inspectorOpen by remember { mutableStateOf(false) }
    var inspectorTab by remember { mutableIntStateOf(0) } // 0 Info, 1 Node, 2 Animasi, 3 Karakter
    var nodeRows by remember { mutableStateOf<List<NodeRow>>(emptyList()) }
    var selectedNodeIndex by remember { mutableIntStateOf(-1) }
    var hiddenIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var animList by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    var animState by remember { mutableStateOf<Map<Int, String>>(emptyMap()) } // "main"/"jeda"/"stop"
    var animSpeed by remember { mutableStateOf(1f) }
    var autoPlay by remember { mutableStateOf(true) }

    // v1.5: preset kamera + faktor cahaya
    var cameraPreset by remember { mutableIntStateOf(0) }
    var lightFactor by remember { mutableStateOf(1f) }

    // Bongkar bagian (explode view ala Blender Separate)
    var explode by remember { mutableStateOf(0f) }
    var explodePanelOpen by remember { mutableStateOf(false) }
    var basePositions by remember { mutableStateOf<Map<Int, Position>>(emptyMap()) }

    val scope = rememberCoroutineScope()
    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)

    fun stopAllAnims(node: ModelNode) {
        for (i in 0 until node.animationCount) node.stopAnimation(i)
    }

    fun playAllAnims(node: ModelNode) {
        for (i in 0 until node.animationCount) {
            node.playAnimation(i, speed = animSpeed, loop = true)
        }
        animState = (0 until node.animationCount).associateWith { "main" }
    }

    fun showAllMeshes() {
        nodeRows.forEach { r ->
            if (r.node is SvRenderableNode) (r.node as SvRenderableNode).setLayerVisible(true)
        }
        hiddenIndices = emptySet()
    }

    fun isolateMesh(rowIndex: Int) {
        nodeRows.forEach { r ->
            if (r.node is SvRenderableNode) {
                val vis = r.index == rowIndex
                (r.node as SvRenderableNode).setLayerVisible(vis)
            }
        }
        hiddenIndices = nodeRows
            .filter { it.node is SvRenderableNode && it.index != rowIndex }
            .map { it.index }
            .toSet()
        selectedNodeIndex = rowIndex
    }

    fun hideMesh(rowIndex: Int) {
        val row = nodeRows.firstOrNull { it.index == rowIndex } ?: return
        if (row.node is SvRenderableNode) {
            (row.node as SvRenderableNode).setLayerVisible(false)
            hiddenIndices = hiddenIndices + rowIndex
        }
    }

    fun open(uri: Uri) {
        modelUri = uri
        uiState = UiState.Loading
        modelInstance = null
        modelStats = null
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

                modelStats = withContext(Dispatchers.Default) { parseModelStats(bytes) }

                // createModelInstance wajib jalan di thread utama (Filament).
                modelInstance = modelLoader.createModelInstance(ByteBuffer.wrap(bytes))
                loadedName = uri.lastPathSegment?.substringAfterLast('/') ?: "model"
                loadedSize = bytes.size.toLong()
                viewKey++
                spin = false
                explode = 0f
                explodePanelOpen = false
                selectedNodeIndex = -1
                hiddenIndices = emptySet()
                animList = emptyList()
                animState = emptyMap()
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

    // Setelah node model siap: bangun pohon node, daftar animasi, posisi awal tiap mesh.
    LaunchedEffect(modelNode) {
        val node = modelNode ?: return@LaunchedEffect
        val rows = ArrayList<NodeRow>()
        fun walk(n: Node, depth: Int) {
            rows.add(NodeRow(rows.size, n, depth, nodeTypeLabel(n)))
            n.childNodes.forEach { child -> walk(child, depth + 1) }
        }
        node.childNodes.forEach { child -> walk(child, 0) }
        nodeRows = rows
        basePositions = rows
            .filter { it.node is SvRenderableNode }
            .associate { it.index to (it.node as SvRenderableNode).position }
        val names = ArrayList<Pair<Int, String>>()
        for (i in 0 until node.animationCount) {
            names.add(i to node.animator.getAnimationName(i))
        }
        animList = names
        if (autoPlay && names.isNotEmpty()) playAllAnims(node)
    }

    // Terapkan bongkar bagian: tiap mesh menjauh dari pusat model.
    LaunchedEffect(modelNode, explode) {
        val node = modelNode ?: return@LaunchedEffect
        if (basePositions.isEmpty()) return@LaunchedEffect
        val center = node.boundingBox.center
        nodeRows.forEach { row ->
            val rn = row.node as? SvRenderableNode ?: return@forEach
            val base = basePositions[row.index] ?: return@forEach
            val c = rn.axisAlignedBoundingBox.center
            rn.position = Position(
                base.x + (c[0] - center[0]) * explode,
                base.y + (c[1] - center[1]) * explode,
                base.z + (c[2] - center[2]) * explode
            )
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            background = BgColor,
            surface = CardBg,
        )
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Meshly", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Color.White)
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    Modifier
                                        .size(8.dp)
                                        .background(Accent, CircleShape)
                                )
                            }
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
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    actions = {
                        PillButton(
                            label = if (spin) "Stop" else "Putar",
                            active = spin,
                            onClick = { spin = !spin }
                        )
                        Spacer(Modifier.width(6.dp))
                        if (uiState is UiState.Ready) {
                            PillButton("Reset", onClick = { viewKey++ })
                            Spacer(Modifier.width(6.dp))
                        }
                        PillButton("Buka", onClick = { openDocument.launch(arrayOf("*/*")) })
                        Spacer(Modifier.width(4.dp))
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
                    cameraNode = key(viewKey * 10 + cameraPreset) {
                        rememberCameraNode(engine) { position = presetPos(cameraPreset) }
                    },
                    cameraManipulator = key(viewKey * 10 + cameraPreset) {
                        rememberCameraManipulator(
                            orbitHomePosition = presetPos(cameraPreset),
                            targetPosition = Position(0f, 0f, 0f),
                        )
                    },
                    onFrame = { frameTimeNanos ->
                        val node = modelNode
                        if (spin && node != null) {
                            val dt = if (lastFrame[0] == 0L) 0f else (frameTimeNanos - lastFrame[0]) / 1_000_000_000f
                            node.rotation = Rotation(0f, (node.rotation.y + dt * spinSpeed) % 360f, 0f)
                        }
                        lastFrame[0] = frameTimeNanos
                    },
                ) {
                    key(viewKey) {
                        modelInstance?.let { inst ->
                            ModelNode(
                                modelInstance = inst,
                                scaleToUnits = 1f,
                                autoAnimate = false,
                                apply = { modelNode = this },
                            )
                        }
                    }
                }

                // Gradasi lembut di atas & bawah supaya UI menyatu (efek kaca).
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(BgColorTop.copy(alpha = 0.9f), Color.Transparent)))
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, BgColor.copy(alpha = 0.95f))))
                )

                when (val s = uiState) {
                    UiState.Empty -> Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth()
                            .padding(24.dp)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .size(72.dp)
                                .background(
                                    Brush.linearGradient(listOf(Accent, Accent2)),
                                    RoundedCornerShape(22.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("M", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black)
                        }
                        Spacer(Modifier.height(14.dp))
                        Text("Meshly", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Inspektur dan viewer model 3D .glb di HP",
                            color = Muted,
                            textAlign = TextAlign.Center,
                        )
                        if (recents.isNotEmpty()) {
                            Spacer(Modifier.height(26.dp))
                            Text("File terakhir", color = Muted, style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.height(8.dp))
                            recents.forEach { entry ->
                                Card(
                                    onClick = { open(Uri.parse(entry.uri)) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = CardBg.copy(alpha = 0.9f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            Modifier
                                                .size(34.dp)
                                                .background(AccentDark, RoundedCornerShape(10.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                entry.name.removePrefix("file").trim()
                                                    .firstOrNull()?.uppercase() ?: "G",
                                                color = Accent,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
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
                        Spacer(Modifier.height(20.dp))
                        Text(
                            "Meshly v" + APP_VERSION,
                            color = Muted.copy(alpha = 0.6f),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                        )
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

                // Panel slider bongkar bagian (di atas baris tombol).
                if (explodePanelOpen && uiState is UiState.Ready) {
                    GlassCard(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 76.dp)
                    ) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Bongkar bagian",
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    (explode * 100).roundToInt().toString() + " %",
                                    color = Accent,
                                    fontSize = 13.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Slider(
                                value = explode,
                                onValueChange = { explode = it },
                                valueRange = 0f..1f,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Setiap mesh terpisah menjauh dari pusat model",
                                    color = Muted,
                                    fontSize = 11.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                PillButton("Rakit", active = explode > 0f, onClick = { explode = 0f })
                            }
                        }
                    }
                }

                // Baris tombol melayang di bawah.
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    PillButton(
                        label = if (modelUri == null) "Buka .glb" else "Buka file",
                        onClick = { openDocument.launch(arrayOf("*/*")) }
                    )
                    if (uiState is UiState.Ready) {
                        Spacer(Modifier.width(8.dp))
                        PillButton(
                            label = "Bongkar",
                            active = explodePanelOpen || explode > 0f,
                            onClick = { explodePanelOpen = !explodePanelOpen }
                        )
                        Spacer(Modifier.width(8.dp))
                        PillButton(
                            label = "Inspektur",
                            active = inspectorOpen,
                            onClick = { inspectorOpen = true }
                        )
                    }
                }
            }
        }

        // -------------------------------------------------------------------
        // Panel inspektur: info, node, animasi, karakter
        // -------------------------------------------------------------------
        if (inspectorOpen && uiState is UiState.Ready) {
            ModalBottomSheet(
                onDismissRequest = { inspectorOpen = false },
                containerColor = Color(0xFF0F1A2E),
            ) {
                val node = modelNode
                Column(Modifier.padding(horizontal = 16.dp)) {
                    // Tab
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Info", "Node", "Animasi", "Karakter").forEachIndexed { i, label ->
                            PillButton(label, active = inspectorTab == i, modifier = Modifier.weight(1f)) {
                                inspectorTab = i
                            }
                        }
                    }

                    when (inspectorTab) {
                        // ---------------- INFO ----------------
                        0 -> Column(
                            Modifier
                                .heightIn(max = 430.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            // v1.5: preset kamera + slider cahaya
                            GlassCard(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(14.dp)) {
                                    Text("Preset kamera", color = Muted, fontSize = 12.sp)
                                    Spacer(Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf("Bebas" to 0, "Depan" to 1, "Atas" to 2, "Samping" to 3).forEach { (label, preset) ->
                                            PillButton(
                                                label = label,
                                                active = cameraPreset == preset,
                                                onClick = { cameraPreset = preset }
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Text("Cahaya", color = Muted, fontSize = 12.sp)
                                    Slider(
                                        value = lightFactor,
                                        onValueChange = { lightFactor = it },
                                        valueRange = 0.2f..2f
                                    )
                                }
                            }
                            val stats = modelStats
                            if (stats != null) {
                                Row(Modifier.fillMaxWidth()) {
                                    Box(Modifier.weight(1f)) { StatCell("Nodes", stats.nodeCount.toString()) }
                                    Box(Modifier.weight(1f)) { StatCell("Meshes", stats.meshCount.toString()) }
                                    Box(Modifier.weight(1f)) { StatCell("Triangles", fmtNum(stats.triangles)) }
                                }
                                Row(Modifier.fillMaxWidth()) {
                                    Box(Modifier.weight(1f)) { StatCell("Vertices", fmtNum(stats.vertices)) }
                                    Box(Modifier.weight(1f)) { StatCell("Materials", stats.materialCount.toString()) }
                                    Box(Modifier.weight(1f)) { StatCell("Textures", stats.textureCount.toString()) }
                                }
                                Spacer(Modifier.height(6.dp))
                                GlassCard(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(14.dp)) {
                                        InfoLine("Nama", loadedName ?: "-")
                                        InfoLine("Ukuran file", fmtSize(loadedSize ?: 0))
                                        InfoLine("Primitives", stats.primitiveCount.toString())
                                        InfoLine("Dimensi", node?.let { fmt3(it.size, unit = " cm") } ?: "-")
                                        InfoLine("Generator", stats.generator ?: "tidak dicantumkan")
                                        if (node != null && node.materialVariantNames.isNotEmpty()) {
                                            InfoLine("Varian material", node.materialVariantNames.joinToString(", "))
                                        }
                                    }
                                }
                            } else {
                                GlassCard(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(14.dp)) {
                                        InfoLine("Nama", loadedName ?: "-")
                                        InfoLine("Ukuran file", fmtSize(loadedSize ?: 0))
                                        InfoLine("Dimensi", node?.let { fmt3(it.size, unit = " cm") } ?: "-")
                                        InfoLine("Animasi", (node?.animationCount ?: 0).toString())
                                        InfoLine("Skins", (node?.skinCount ?: 0).toString())
                                    }
                                }
                            }

                            Spacer(Modifier.height(12.dp))
                            Text("Putar otomatis (turntable)", color = Muted, fontSize = 13.sp)
                            Slider(
                                value = spinSpeed,
                                onValueChange = { spinSpeed = it },
                                valueRange = 0f..180f,
                            )
                            Text(
                                "Kecepatan: " + spinSpeed.roundToInt() + " derajat/detik",
                                color = Muted,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                            Spacer(Modifier.height(16.dp))
                        }

                        // ---------------- NODE ----------------
                        1 -> Column {
                            if (selectedNodeIndex >= 0) {
                                val row = nodeRows.firstOrNull { it.index == selectedNodeIndex }
                                if (row != null) {
                                    GlassCard(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text(
                                                row.node.name ?: "Node " + row.index,
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            InfoLine("Tipe", row.type)
                                            InfoLine("Anak", row.node.childNodes.size.toString() + " node")
                                            InfoLine("Posisi", fmt3(row.node.worldPosition))
                                            if (row.node is SvRenderableNode) {
                                                val mats = (row.node as SvRenderableNode).materialInstances
                                                InfoLine(
                                                    "Material",
                                                    mats.map { it.name.ifBlank { "(tanpa nama)" } }
                                                        .distinct().joinToString(", ").ifBlank { "-" }
                                                )
                                                val morphs = (row.node as? ModelNode.ChildNode)?.morphTargetNames ?: emptyList()
                                                if (morphs.isNotEmpty()) {
                                                    InfoLine("Morph targets", morphs.joinToString(", "))
                                                }
                                                Spacer(Modifier.height(6.dp))
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    PillButton("Sembunyikan", onClick = { hideMesh(row.index) })
                                                    PillButton(
                                                        "Tampilkan hanya ini",
                                                        active = true,
                                                        onClick = { isolateMesh(row.index) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                                items(nodeRows, key = { it.index }) { row ->
                                    val selected = row.index == selectedNodeIndex
                                    val hidden = row.index in hiddenIndices
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedNodeIndex = row.index }
                                            .background(
                                                if (selected) Accent.copy(alpha = 0.16f) else Color.Transparent,
                                                RoundedCornerShape(10.dp)
                                            )
                                            .padding(
                                                start = (10 + row.depth * 16).dp,
                                                end = 8.dp,
                                                top = 8.dp,
                                                bottom = 8.dp
                                            ),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "•",
                                            color = if (row.type == "Mesh") Accent else Muted,
                                            fontSize = 16.sp
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                row.node.name ?: "Node " + row.index,
                                                color = if (hidden) Muted else Color.White,
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(row.type, color = Muted, fontSize = 11.sp)
                                        }
                                        if (row.type == "Mesh") {
                                            Text(
                                                if (hidden) "Tampil" else "Sembunyi",
                                                color = if (hidden) Muted else Accent,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier
                                                    .clickable {
                                                        val rn = row.node as SvRenderableNode
                                                        val vis = row.index in hiddenIndices
                                                        rn.setLayerVisible(vis)
                                                        hiddenIndices =
                                                            if (vis) hiddenIndices - row.index else hiddenIndices + row.index
                                                    }
                                                    .padding(6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PillButton("Tampilkan semua", onClick = { showAllMeshes() })
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Ketuk node untuk detail. Untuk memisahkan bagian karakter, pakai tombol Bongkar di layar utama.",
                                color = Muted, fontSize = 11.sp
                            )
                            Spacer(Modifier.height(16.dp))
                        }

                        // ---------------- ANIMASI ----------------
                        2 -> Column(
                            Modifier
                                .heightIn(max = 430.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            val node = modelNode
                            if (node == null || animList.isEmpty()) {
                                Text(
                                    "Model ini tidak punya animasi.",
                                    color = Muted, fontSize = 14.sp
                                )
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Putar semua otomatis", color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                    Switch(
                                        checked = autoPlay,
                                        onCheckedChange = { checked ->
                                            autoPlay = checked
                                            if (checked) playAllAnims(node) else stopAllAnims(node)
                                        },
                                        colors = SwitchDefaults.colors(checkedTrackColor = Accent)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text("Kecepatan animasi", color = Muted, fontSize = 13.sp)
                                Row(
                                    modifier = Modifier.padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(0.5f, 1f, 2f).forEach { sp ->
                                        PillButton(
                                            label = if (sp == 0.5f) "0.5x" else if (sp == 1f) "1x" else "2x",
                                            active = animSpeed == sp,
                                            onClick = {
                                                animSpeed = sp
                                                animState.forEach { (idx, st) ->
                                                    if (st == "main") node.setAnimationSpeed(idx, sp)
                                                }
                                            }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                animList.forEach { (idx, name) ->
                                    val st = animState[idx] ?: "stop"
                                    GlassCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                        Row(
                                            Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    name,
                                                    color = Color.White,
                                                    fontSize = 14.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    when (st) {
                                                        "main" -> "memutar"
                                                        "jeda" -> "dijeda"
                                                        else -> "berhenti"
                                                    } + "  ·  " + fmtNum(
                                                        (node.animator.getAnimationDuration(idx) * 1000).toLong()
                                                    ) + " ms",
                                                    color = Muted, fontSize = 11.sp
                                                )
                                            }
                                            PillButton(
                                                "Main",
                                                active = st == "main",
                                                onClick = {
                                                    node.playAnimation(idx, speed = animSpeed, loop = true)
                                                    animState = animState + (idx to "main")
                                                }
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            PillButton(
                                                "Jeda",
                                                active = st == "jeda",
                                                onClick = {
                                                    node.setAnimationSpeed(idx, 0f)
                                                    animState = animState + (idx to "jeda")
                                                }
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            PillButton(
                                                "Stop",
                                                active = st == "stop",
                                                onClick = {
                                                    node.stopAnimation(idx)
                                                    animState = animState + (idx to "stop")
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                        }

                        // ---------------- KARAKTER / RIG ----------------
                        3 -> Column(
                            Modifier
                                .heightIn(max = 430.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            val node = modelNode
                            if (node == null || node.skinCount == 0) {
                                Text(
                                    "Model ini tidak punya rig/skin (bukan karakter bertulang). " +
                                        "Untuk melihat bagian-bagian terpisah, pakai tombol Bongkar di layar utama.",
                                    color = Muted, fontSize = 14.sp
                                )
                            } else {
                                for (i in 0 until node.skinCount) {
                                    GlassCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text(
                                                node.skinNames.getOrElse(i) { "Skin " + i },
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 14.sp,
                                            )
                                            InfoLine("Tulang (joints)", node.getJointCount(i).toString())
                                        }
                                    }
                                }
                            }
                            // Morph targets per submesh (ekspresi wajah dan sejenisnya)
                            val morphRows = nodeRows.filter { it.node is SvRenderableNode }
                                .mapNotNull { r ->
                                    val m = (r.node as? ModelNode.ChildNode)?.morphTargetNames ?: emptyList()
                                    if (m.isEmpty()) null else (r.node.name ?: "Mesh") to m
                                }
                            if (morphRows.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text("Morph targets", color = Muted, style = MaterialTheme.typography.labelLarge)
                                Spacer(Modifier.height(4.dp))
                                morphRows.forEach { (meshName, targets) ->
                                    GlassCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text(meshName, color = Color.White, fontSize = 14.sp)
                                            Text(
                                                targets.joinToString(", "),
                                                color = Muted, fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }
}
