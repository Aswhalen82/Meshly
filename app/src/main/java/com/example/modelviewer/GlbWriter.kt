package com.example.modelviewer

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.sin
import org.json.JSONArray
import org.json.JSONObject

/**
 * Data geometri mentah: posisi (3 float per titik), normal (3 float per titik),
 * dan indeks triangle. Satuan meter, ukuran sudah termasuk skala objek.
 */
data class GeomData(
    val positions: FloatArray,
    val normals: FloatArray,
    val indices: IntArray
)

/**
 * Satu objek dalam mode Rakit. Posisi/rotasi hidup di state Compose,
 * skala dan warna "dibakar" ke geometri (renderKey berubah saat keduanya diganti).
 */
data class SceneObject(
    val id: Long,
    val name: String,
    val type: String,
    val px: Float = 0f,
    val py: Float = 0.5f,
    val pz: Float = 0f,
    val rx: Float = 0f,
    val ry: Float = 0f,
    val rz: Float = 0f,
    val scale: Float = 1f,
    val color: Int = 0x38BDF8
) {
    val renderKey: String get() = "$type|$color|$scale"
}

/**
 * Penulis file GLB (glTF biner) tanpa library tambahan.
 * Dipakai dua arah: membuat primitif di dalam app (GLB kecil di memori)
 * dan mengekspor seluruh scene hasil rakitan ke file .glb asli.
 */
object GlbWriter {

    fun buildObject(obj: SceneObject): ByteArray = buildGlb(listOf(obj))

    fun buildGlb(objects: List<SceneObject>): ByteArray {
        val bin = ByteArrayOutputStream()
        val nodes = JSONArray()
        val meshes = JSONArray()
        val materials = JSONArray()
        val accessors = JSONArray()
        val views = JSONArray()

        objects.forEach { obj ->
            val g = geometryFor(obj)

            val posIdx = addFloatAccessor(bin, views, accessors, floatToBytes(g.positions), g.positions.size / 3, true)
            val normIdx = addFloatAccessor(bin, views, accessors, floatToBytes(g.normals), g.normals.size / 3, false)
            val idxIdx = addIndexAccessor(bin, views, accessors, intToUint32Bytes(g.indices), g.indices.size)

            val rgb = colorToRgb(obj.color)
            val matIdx = materials.length()
            materials.put(
                JSONObject()
                    .put(
                        "pbrMetallicRoughness",
                        JSONObject()
                            .put(
                                "baseColorFactor",
                                JSONArray().put(rgb[0]).put(rgb[1]).put(rgb[2]).put(alphaFor(obj.type))
                            )
                            .put("metallicFactor", 0.05)
                            .put("roughnessFactor", 0.6)
                    )
                    .put("doubleSided", true)
            )

            val meshIdx = meshes.length()
            meshes.put(
                JSONObject().put(
                    "primitives",
                    JSONArray().put(
                        JSONObject()
                            .put(
                                "attributes",
                                JSONObject().put("POSITION", posIdx).put("NORMAL", normIdx)
                            )
                            .put("indices", idxIdx)
                            .put("material", matIdx)
                    )
                )
            )

            val node = JSONObject()
                .put("name", obj.name)
                .put("mesh", meshIdx)
                .put(
                    "translation",
                    JSONArray().put(obj.px.toDouble()).put(obj.py.toDouble()).put(obj.pz.toDouble())
                )
            val q = quatFromEulerDeg(obj.rx, obj.ry, obj.rz)
            if (q != null) node.put("rotation", q)
            nodes.put(node)
        }

        val sceneNodes = JSONArray()
        for (i in objects.indices) sceneNodes.put(i)

        val json = JSONObject()
            .put("asset", JSONObject().put("version", "2.0").put("generator", "Meshly"))
            .put("scene", 0)
            .put("scenes", JSONArray().put(JSONObject().put("nodes", sceneNodes)))
            .put("nodes", nodes)
            .put("meshes", meshes)
            .put("materials", materials)
            .put("accessors", accessors)
            .put("bufferViews", views)
            .put("buffers", JSONArray().put(JSONObject().put("byteLength", bin.size())))

        return packGlb(json, bin)
    }

    fun geometryFor(obj: SceneObject): GeomData = when (obj.type) {
        "bola" -> sphere(obj.scale)
        "silinder" -> cylinder(obj.scale)
        "plane" -> plane(obj.scale)
        "lantai" -> lantai(obj.scale)
        "grid" -> grid(obj.scale)
        "glow" -> disc(obj.scale)
        else -> cube(obj.scale)
    }

    // ------------------------------------------------------------------
    // Generator geometri (ukuran objek = s meter)
    // ------------------------------------------------------------------

    private fun cube(s: Float): GeomData {
        val h = s / 2f
        val positions = ArrayList<Float>()
        val normals = ArrayList<Float>()
        val indices = ArrayList<Int>()

        // Tiap sisi: normal + 4 titik sudut
        val faces = listOf(
            listOf(floatArrayOf(0f, 0f, 1f), floatArrayOf(-h, -h, h), floatArrayOf(h, -h, h), floatArrayOf(h, h, h), floatArrayOf(-h, h, h)),
            listOf(floatArrayOf(0f, 0f, -1f), floatArrayOf(h, -h, -h), floatArrayOf(-h, -h, -h), floatArrayOf(-h, h, -h), floatArrayOf(h, h, -h)),
            listOf(floatArrayOf(1f, 0f, 0f), floatArrayOf(h, -h, h), floatArrayOf(h, -h, -h), floatArrayOf(h, h, -h), floatArrayOf(h, h, h)),
            listOf(floatArrayOf(-1f, 0f, 0f), floatArrayOf(-h, -h, -h), floatArrayOf(-h, -h, h), floatArrayOf(-h, h, h), floatArrayOf(-h, h, -h)),
            listOf(floatArrayOf(0f, 1f, 0f), floatArrayOf(-h, h, h), floatArrayOf(h, h, h), floatArrayOf(h, h, -h), floatArrayOf(-h, h, -h)),
            listOf(floatArrayOf(0f, -1f, 0f), floatArrayOf(-h, -h, -h), floatArrayOf(h, -h, -h), floatArrayOf(h, -h, h), floatArrayOf(-h, -h, h))
        )

        faces.forEach { f ->
            val base = positions.size / 3
            val n = f[0]
            for (k in 1..4) {
                positions.add(f[k][0]); positions.add(f[k][1]); positions.add(f[k][2])
                normals.add(n[0]); normals.add(n[1]); normals.add(n[2])
            }
            indices.add(base); indices.add(base + 1); indices.add(base + 2)
            indices.add(base); indices.add(base + 2); indices.add(base + 3)
        }
        return GeomData(positions.toFloatArray(), normals.toFloatArray(), indices.toIntArray())
    }

    private fun sphere(s: Float): GeomData {
        val r = s / 2f
        val stacks = 12
        val slices = 18
        val positions = ArrayList<Float>()
        val normals = ArrayList<Float>()
        val indices = ArrayList<Int>()

        for (i in 0..stacks) {
            val phi = Math.PI.toFloat() * i.toFloat() / stacks.toFloat()
            val y = cos(phi)
            val rad = sin(phi)
            for (j in 0..slices) {
                val theta = 2f * Math.PI.toFloat() * j.toFloat() / slices.toFloat()
                val x = rad * sin(theta)
                val z = rad * cos(theta)
                positions.add(x * r); positions.add(y * r); positions.add(z * r)
                normals.add(x); normals.add(y); normals.add(z)
            }
        }
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val a = i * (slices + 1) + j
                val b = a + 1
                val c = a + slices + 1
                val d = c + 1
                indices.add(a); indices.add(c); indices.add(b)
                indices.add(b); indices.add(c); indices.add(d)
            }
        }
        return GeomData(positions.toFloatArray(), normals.toFloatArray(), indices.toIntArray())
    }

    private fun cylinder(s: Float): GeomData {
        val r = s / 2f
        val h = s / 2f
        val slices = 24
        val positions = ArrayList<Float>()
        val normals = ArrayList<Float>()
        val indices = ArrayList<Int>()

        // Sisi tabung: dua ring verteks
        for (j in 0..slices) {
            val theta = 2f * Math.PI.toFloat() * j.toFloat() / slices.toFloat()
            val x = r * sin(theta)
            val z = r * cos(theta)
            // atas
            positions.add(x); positions.add(h); positions.add(z)
            normals.add(sin(theta)); normals.add(0f); normals.add(cos(theta))
            // bawah
            positions.add(x); positions.add(-h); positions.add(z)
            normals.add(sin(theta)); normals.add(0f); normals.add(cos(theta))
        }
        for (j in 0 until slices) {
            val t0 = j * 2
            val b0 = j * 2 + 1
            val t1 = (j + 1) * 2
            val b1 = (j + 1) * 2 + 1
            indices.add(t0); indices.add(t1); indices.add(b0)
            indices.add(b0); indices.add(t1); indices.add(b1)
        }

        // Tutup atas: kipas dari pusat
        val topCenter = positions.size / 3
        positions.add(0f); positions.add(h); positions.add(0f)
        normals.add(0f); normals.add(1f); normals.add(0f)
        for (j in 0..slices) {
            val theta = 2f * Math.PI.toFloat() * j.toFloat() / slices.toFloat()
            positions.add(r * sin(theta)); positions.add(h); positions.add(r * cos(theta))
            normals.add(0f); normals.add(1f); normals.add(0f)
        }
        for (j in 0 until slices) {
            indices.add(topCenter); indices.add(topCenter + 1 + j); indices.add(topCenter + 2 + j)
        }

        // Tutup bawah
        val botCenter = positions.size / 3
        positions.add(0f); positions.add(-h); positions.add(0f)
        normals.add(0f); normals.add(-1f); normals.add(0f)
        for (j in 0..slices) {
            val theta = 2f * Math.PI.toFloat() * j.toFloat() / slices.toFloat()
            positions.add(r * sin(theta)); positions.add(-h); positions.add(r * cos(theta))
            normals.add(0f); normals.add(-1f); normals.add(0f)
        }
        for (j in 0 until slices) {
            indices.add(botCenter); indices.add(botCenter + 2 + j); indices.add(botCenter + 1 + j)
        }

        return GeomData(positions.toFloatArray(), normals.toFloatArray(), indices.toIntArray())
    }

    /** Lantai datar di Y=0. */
    private fun lantai(s: Float): GeomData {
        val h = s / 2f
        val positions = floatArrayOf(-h, 0f, -h, h, 0f, -h, h, 0f, h, -h, 0f, h)
        val normals = floatArrayOf(0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f)
        return GeomData(positions, normals, intArrayOf(0, 1, 2, 0, 2, 3))
    }

    /** Grid: garis-garis tipis di bidang XZ. */
    private fun grid(s: Float): GeomData {
        val half = s / 2f
        val step = s / 8f
        val t = step * 0.04f
        val positions = ArrayList<Float>()
        val normals = ArrayList<Float>()
        val indices = ArrayList<Int>()
        for (i in 0..8) {
            val p = -half + i * step
            positions.addAll(listOf(-half, 0f, p, half, 0f, p, half, 0f, p + t, -half, 0f, p + t))
            normals.addAll(listOf(0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f))
            positions.addAll(listOf(p, 0f, -half, p, 0f, half, p + t, 0f, half, p + t, 0f, -half))
            normals.addAll(listOf(0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f))
        }
        for (q in 0 until 18) {
            val b = q * 4
            indices.add(b); indices.add(b + 1); indices.add(b + 2)
            indices.add(b); indices.add(b + 2); indices.add(b + 3)
        }
        return GeomData(positions.toFloatArray(), normals.toFloatArray(), indices.toIntArray())
    }

    /** Cakram pipih untuk sorotan seleksi (glow BLEND). */
    private fun disc(s: Float): GeomData {
        val r = s / 2f
        val positions = ArrayList<Float>()
        val normals = ArrayList<Float>()
        val indices = ArrayList<Int>()
        val seg = 32
        positions.addAll(listOf(0f, 0f, 0f))
        normals.addAll(listOf(0f, 1f, 0f))
        for (j in 0..seg) {
            val a = 2f * Math.PI.toFloat() * j / seg
            positions.add(r * sin(a)); positions.add(0f); positions.add(r * cos(a))
            normals.add(0f); normals.add(1f); normals.add(0f)
        }
        for (j in 0 until seg) {
            indices.add(0); indices.add(j + 2); indices.add(j + 1)
        }
        return GeomData(positions.toFloatArray(), normals.toFloatArray(), indices.toIntArray())
    }

        private fun plane(s: Float): GeomData {
        val h = s / 2f
        val positions = floatArrayOf(-h, 0f, -h, h, 0f, -h, h, 0f, h, -h, 0f, h)
        val normals = floatArrayOf(0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f)
        val indices = intArrayOf(0, 1, 2, 0, 2, 3)
        return GeomData(positions, normals, indices)
    }

    // ------------------------------------------------------------------
    // Penulisan biner GLB
    // ------------------------------------------------------------------

    /** Transparansi per tipe: grid dan glow tembus pandang. */
    fun alphaFor(type: String): Float = if (type == "grid" || type == "glow") 0.35f else 1f

        private fun pad4(bin: ByteArrayOutputStream) {
        while (bin.size() % 4 != 0) bin.write(0)
    }

    private fun addView(bin: ByteArrayOutputStream, views: JSONArray, data: ByteArray): Int {
        pad4(bin)
        val offset = bin.size()
        bin.write(data, 0, data.size)
        views.put(
            JSONObject()
                .put("buffer", 0)
                .put("byteOffset", offset)
                .put("byteLength", data.size)
        )
        return views.length() - 1
    }

    private fun addFloatAccessor(
        bin: ByteArrayOutputStream,
        views: JSONArray,
        accessors: JSONArray,
        data: ByteArray,
        count: Int,
        withMinMax: Boolean
    ): Int {
        val v = addView(bin, views, data)
        val acc = JSONObject()
            .put("bufferView", v)
            .put("componentType", 5126)
            .put("count", count)
            .put("type", "VEC3")
        if (withMinMax) {
            val fb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            val min = JSONArray()
            val max = JSONArray()
            for (k in 0..2) { min.put(Double.MAX_VALUE); max.put(-Double.MAX_VALUE) }
            while (fb.remaining() >= 3) {
                for (k in 0..2) {
                    val value = fb.get().toDouble()
                    if (value < min.getDouble(k)) min.put(k, value)
                    if (value > max.getDouble(k)) max.put(k, value)
                }
            }
            acc.put("min", min).put("max", max)
        }
        accessors.put(acc)
        return accessors.length() - 1
    }

    private fun addIndexAccessor(
        bin: ByteArrayOutputStream,
        views: JSONArray,
        accessors: JSONArray,
        data: ByteArray,
        count: Int
    ): Int {
        val v = addView(bin, views, data)
        accessors.put(
            JSONObject()
                .put("bufferView", v)
                .put("componentType", 5125)
                .put("count", count)
                .put("type", "SCALAR")
        )
        return accessors.length() - 1
    }

    private fun floatToBytes(arr: FloatArray): ByteArray {
        val bb = ByteBuffer.allocate(arr.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        bb.asFloatBuffer().put(arr)
        return bb.array()
    }

    private fun intToUint32Bytes(arr: IntArray): ByteArray {
        val bb = ByteBuffer.allocate(arr.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        bb.asIntBuffer().put(arr)
        return bb.array()
    }

    private fun colorToRgb(color: Int): DoubleArray = doubleArrayOf(
        ((color shr 16) and 0xFF) / 255.0,
        ((color shr 8) and 0xFF) / 255.0,
        (color and 0xFF) / 255.0
    )

    /** Euler XYZ (derajat) ke kuaternion glTF [x, y, z, w]; null jika nol semua. */
    private fun quatFromEulerDeg(xd: Float, yd: Float, zd: Float): JSONArray? {
        if (xd == 0f && yd == 0f && zd == 0f) return null
        val qx = axisQuat(1, xd)
        val qy = axisQuat(2, yd)
        val qz = axisQuat(3, zd)
        val q = quatMul(quatMul(qx, qy), qz)
        return JSONArray().put(q[1].toDouble()).put(q[2].toDouble()).put(q[3].toDouble()).put(q[0].toDouble())
    }

    private fun axisQuat(axis: Int, deg: Float): FloatArray {
        val half = Math.toRadians(deg.toDouble()) / 2.0
        val s = sin(half).toFloat()
        val c = cos(half).toFloat()
        return when (axis) {
            1 -> floatArrayOf(c, s, 0f, 0f)
            2 -> floatArrayOf(c, 0f, s, 0f)
            else -> floatArrayOf(c, 0f, 0f, s)
        }
    }

    private fun quatMul(a: FloatArray, b: FloatArray): FloatArray {
        val aw = a[0]; val ax = a[1]; val ay = a[2]; val az = a[3]
        val bw = b[0]; val bx = b[1]; val by = b[2]; val bz = b[3]
        return floatArrayOf(
            aw * bw - ax * bx - ay * by - az * bz,
            aw * bx + ax * bw + ay * bz - az * by,
            aw * by - ax * bz + ay * bw + az * bx,
            aw * bz + ax * by - ay * bx + az * bw
        )
    }

    private fun packGlb(json: JSONObject, bin: ByteArrayOutputStream): ByteArray {
        val jsonBytes = json.toString().toByteArray(Charsets.UTF_8)
        val jsonPad = (4 - (jsonBytes.size % 4)) % 4
        val binBytes = bin.toByteArray()
        val binPad = (4 - (binBytes.size % 4)) % 4
        val total = 12 + 8 + jsonBytes.size + jsonPad + 8 + binBytes.size + binPad

        val buf = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(0x46546C67) // "glTF"
        buf.putInt(2)
        buf.putInt(total)
        buf.putInt(jsonBytes.size + jsonPad)
        buf.putInt(0x4E4F534A) // "JSON"
        buf.put(jsonBytes)
        repeat(jsonPad) { buf.put(0x20.toByte()) }
        buf.putInt(binBytes.size + binPad)
        buf.putInt(0x004E4942) // "BIN"
        buf.put(binBytes)
        repeat(binPad) { buf.put(0.toByte()) }
        return buf.array()
    }
}
