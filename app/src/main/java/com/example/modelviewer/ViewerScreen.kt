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
import io.github.sceneview.node.LightNode
import io.github.sceneview.node.ModelNode
import io.github.sceneview.node.Node
import io.github.sceneview.node.RenderableNode as SvRenderableNode
import io.github.sceneview.rememberCameraManipulator
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberMainLightNode
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.rememberOnGestureListener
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

private const val APP_VERSION = "1.5"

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
    is LightNode -> "Lampu"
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
    var animState by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var animSpeed by remember { mutableStateOf(1f) }
    var autoPlay by remember { mutableStateOf(true) }

    // Bongkar bagian (explode view)
    var explode by remember { mutableStateOf(0f) }
    var explodePanelOpen by remember { mutableStateOf(false) }
    var basePositions by remember { mutableStateOf<Map<Int, Position>>(emptyMap()) }

    // Kamera dan pencahayaan
    var cameraPreset by remember { mutableIntStateOf(0) } // 0 bebas, 1 depan, 2 atas, 3 samping
    var lightFactor by remember { mutableStateOf(1f) }

    val scope = rememberCoroutineScope()
    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)
    val mainLightNode = rememberMainLightNode(engine) { intensity = 100_000f * lightFactor }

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
                // Izin baca permanen supaya file bisa dibuka lagi dari daftar "File