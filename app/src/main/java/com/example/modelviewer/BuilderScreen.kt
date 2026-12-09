package com.example.modelviewer

import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.sceneview.SceneView
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.node.ModelNode
import io.github.sceneview.rememberCameraManipulator
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberModelLoader
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val BuilderBg = Color(0xFF0B1220)
private val BuilderCard = Color(0xFF111A2C)
private val BuilderAccent = Color(0xFF38BDF8)
private val BuilderMuted = Color(0xFF9FB3C8)
private val BuilderLine = Color(0x26FFFFFF)

private val PaletWarna = listOf(
    0xFF38BDF8.toInt(), 0xFFF87171.toInt(), 0xFF4ADE80.toInt(), 0xFFFBBF24.toInt(),
    0xFFA78BFA.toInt(), 0xFFF472B6.toInt(), 0xFFE2E8F0.toInt(), 0xFF94A3B8.toInt()
)

/**
 * Mode Rakit: bikin objek 3D primitif, atur posisi/rotasi/skala/warna,
 * lalu simpan seluruh scene sebagai file .glb asli.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuilderScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var objects by remember { mutableStateOf<List<SceneObject>>(emptyList()) }
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var nextId by remember { mutableStateOf(1L) }
    var toast by remember { mutableStateOf<String?>(null) }
    var editorOpen by remember { mutableStateOf(false) }

    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)

    // Sinkronisasi transformasi tiap objek ke node 3D (posisi/rotasi live).
    val nodeMap = remember { mutableStateOf<Map<Long, ModelNode>>(emptyMap()) }
    LaunchedEffect(objects) {
        objects.forEach { obj ->
            nodeMap.value[obj.id]?.let { n ->
                n.position = Position(obj.px, obj.py, obj.pz)
                n.rotation = Rotation(obj.rx, obj.ry, obj.rz)
            }
        }
    }

    LaunchedEffect(toast) {
        toast?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            toast = null
        }
    }

    val selected = objects.firstOrNull { it.id == selectedId }

    fun tambah(type: String, label: String) {
        val id = nextId
        nextId += 1
        val nomor = objects.count { it.type == type } + 1
        val defY = if (type == "plane") 0f else 0.5f
        objects = objects + SceneObject(id = id, name = "$label $nomor", type = type, py = defY)
        selectedId = id
        editorOpen = true
    }

    fun ubahTerpilih(transform: (SceneObject) -> SceneObject) {
        val id = selectedId ?: return
        objects = objects.map { if (it.id == id) transform(it) else it }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("model/gltf-binary")
    ) { uri ->
        if (uri != null) {
            val snapshot = objects
            if (snapshot.isEmpty()) {
                toast = "Belum ada objek untuk disimpan"
            } else {
                scope.launch {
                    try {
                        val bytes = withContext(Dispatchers.IO) { GlbWriter.buildGlb(snapshot) }
                        withContext(Dispatchers.IO) {
                            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                                ?: throw IllegalStateException("Tidak bisa membuka file tujuan")
                        }
                        toast = "Tersimpan sebagai GLB"
                    } catch (e: Exception) {
                        toast = "Gagal menyimpan: " + (e.message ?: e.javaClass.simpleName)
                    }
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = BuilderAccent,
            background = BuilderBg,
            surface = BuilderCard
        )
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Rakit", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Color.White)
                            Text(
                                "Bikin objek 3D, atur, lalu simpan jadi GLB",
                                color = BuilderMuted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    actions = {
                        Button(
                            onClick = { exportLauncher.launch("adegan-meshly.glb") },
                            enabled = objects.isNotEmpty(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BuilderAccent.copy(alpha = 0.30f),
                                contentColor = Color.White,
                                disabledContainerColor = BuilderCard.copy(alpha = 0.5f),
                                disabledContentColor = BuilderMuted
                            ),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Text("Simpan GLB", fontSize = 13.sp)
                        }
                    }
                )
            }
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
                    cameraNode = rememberCameraNode(engine) { position = Position(1.8f, 1.7f, 2.8f) },
                    cameraManipulator = rememberCameraManipulator(
                        orbitHomePosition = Position(1.8f, 1.7f, 2.8f),
                        targetPosition = Position(0f, 0.4f, 0f)
                    )
                ) {
                    objects.forEach { obj ->
                        key(obj.id) {
                            // Skala dan warna dibakar ke geometri, jadi instance
                            // hanya dibuat ulang kalau renderKey berubah.
                            val instance = remember(obj.renderKey) {
                                modelLoader.createModelInstance(
                                    ByteBuffer.wrap(GlbWriter.buildObject(obj))
                                )
                            }
                            ModelNode(
                                modelInstance = instance,
                                autoAnimate = false,
                                apply = {
                                    nodeMap.value = nodeMap.value + (obj.id to this)
                                    position = Position(obj.px, obj.py, obj.pz)
                                    rotation = Rotation(obj.rx, obj.ry, obj.rz)
                                }
                            )
                        }
                    }
                }

                if (objects.isEmpty()) {
                    Text(
                        "Belum ada objek. Tekan tombol di bawah untuk mulai.",
                        color = BuilderMuted,
                        fontSize = 14.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    LazyRow(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(objects, key = { it.id }) { obj ->
                            ChipObjek(
                                name = obj.name,
                                selected = obj.id == selectedId,
                                onClick = { selectedId = obj.id; editorOpen = true }
                            )
                        }
                    }
                }

                // Panel bawah: tambah objek + editor objek terpilih
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    PanelKaca(fill = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TombolKecil("Kubus", Modifier.weight(1f)) { tambah("kubus", "Kubus") }
                                TombolKecil("Bola", Modifier.weight(1f)) { tambah("bola", "Bola") }
                                TombolKecil("Silinder", Modifier.weight(1f)) { tambah("silinder", "Silinder") }
                                TombolKecil("Plane", Modifier.weight(1f)) { tambah("plane", "Plane") }
                            }

                            selected?.let { sel ->
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        sel.name,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        if (editorOpen) "Tutup" else "Atur",
                                        color = BuilderAccent,
                                        fontSize = 12.sp,
                                        modifier = Modifier.clickable { editorOpen = !editorOpen }
                                    )
                                }
                                if (editorOpen) {
                                Column(
                                    Modifier
                                        .heightIn(max = 260.dp)
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    Spacer(Modifier.height(6.dp))

                                    SliderRow("Posisi X", sel.px, -2f..2f) { v -> ubahTerpilih { it.copy(px = v) } }
                                    SliderRow("Posisi Y", sel.py, 0f..3f) { v -> ubahTerpilih { it.copy(py = v) } }
                                    SliderRow("Posisi Z", sel.pz, -2f..2f) { v -> ubahTerpilih { it.copy(pz = v) } }
                                    SliderRow("Putar X", sel.rx, -180f..180f) { v -> ubahTerpilih { it.copy(rx = v) } }
                                    SliderRow("Putar Y", sel.ry, -180f..180f) { v -> ubahTerpilih { it.copy(ry = v) } }
                                    SliderRow("Putar Z", sel.rz, -180f..180f) { v -> ubahTerpilih { it.copy(rz = v) } }
                                    SliderRow("Skala", sel.scale, 0.2f..3f) { v -> ubahTerpilih { it.copy(scale = v) } }

                                    Spacer(Modifier.height(6.dp))
                                    Text("Warna", color = BuilderMuted, fontSize = 12.sp)
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        PaletWarna.forEach { c ->
                                            val isAktif = sel.color == c
                                            Box(
                                                Modifier
                                                    .size(26.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(c))
                                                    .border(
                                                        width = if (isAktif) 2.dp else 1.dp,
                                                        color = if (isAktif) Color.White else BuilderLine,
                                                        shape = CircleShape
                                                    )
                                                    .clickable { ubahTerpilih { it.copy(color = c) } }
                                            )
                                        }
                                    }

                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TombolKecil("Duplikat", Modifier.weight(1f)) {
                                            val id = nextId
                                            nextId += 1
                                            objects = objects + sel.copy(
                                                id = id,
                                                name = sel.name + " salinan",
                                                px = sel.px + 0.4f
                                            )
                                            selectedId = id
                                        }
                                        TombolHapus(Modifier.weight(1f)) {
                                            objects = objects.filter { it.id != sel.id }
                                            if (selectedId == sel.id) selectedId = null
                                        }
                                    }
                                }
                                }
                            }
                        }
                    }
                }

                // Tombol simpan sudah pindah ke kanan atas top bar
            }
        }
    }
}

@Composable
private fun ChipObjek(name: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        name,
        color = if (selected) Color.White else BuilderMuted,
        fontSize = 12.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) BuilderAccent.copy(alpha = 0.35f) else BuilderCard)
            .border(1.dp, if (selected) BuilderAccent else BuilderLine, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

@Composable
private fun PanelKaca(fill: Modifier, content: @Composable () -> Unit) {
    Box(
        fill
            .clip(RoundedCornerShape(18.dp))
            .background(BuilderCard.copy(alpha = 0.92f))
            .border(1.dp, BuilderLine, RoundedCornerShape(18.dp))
    ) { content() }
}

@Composable
private fun TombolKecil(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = BuilderAccent.copy(alpha = 0.22f),
            contentColor = Color.White
        ),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        modifier = modifier
    ) {
        Text(label, fontSize = 12.sp)
    }
}

@Composable
private fun TombolHapus(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color(0x33F87171),
            contentColor = Color(0xFFF87171)
        ),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        modifier = modifier
    ) {
        Text("Hapus", fontSize = 12.sp)
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = BuilderMuted, fontSize = 12.sp, modifier = Modifier.width(62.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f)
        )
    }
}
