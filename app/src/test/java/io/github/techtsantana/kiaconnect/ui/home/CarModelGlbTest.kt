package io.github.techtsantana.kiaconnect.ui.home

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * CA27-CA29 de #27 (S10): el modelo `res/raw/car_v1.glb` es autocontenido (nada externo que cargar), con la forma del
 * contrato (nodos, un material por pieza), dentro del presupuesto, y los anclajes de los marcadores caen sobre su pieza.
 * CA2-CA7 y CA12b de #30: límites y piezas del SUV genérico, y la geometría leída del BIN (el motor no la valida).
 */
class CarModelGlbTest {

    private val bytes: ByteArray by lazy { glbFile().readBytes() }
    private val gltf: JsonObject by lazy { parse().first }

    @Test
    fun noExternalReferences() {
        for (key in listOf("images", "textures") + listOf("samplers", "cameras") + "animations") {
            assertTrue("El modelo tiene $key", key !in gltf)
        }
        assertTrue("extensionsRequired", "extensionsRequired" !in gltf)
        val used = gltf["extensionsUsed"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty().toSet()
        assertTrue("extensionsUsed: $used", ALLOWED_EXTENSIONS.containsAll(used))
        assertEquals(emptyList<String>(), keyPaths(gltf, "", "uri"))
        val buffers = gltf.getValue("buffers").jsonArray
        assertEquals(1, buffers.size)
        assertEquals(setOf("byteLength"), buffers[0].jsonObject.keys)
        val text = String(bytes, Charsets.ISO_8859_1)
        assertTrue("El modelo contiene «http»", !text.contains("http", ignoreCase = true))
    }

    /** S10: todo objeto `extensions` cuelga de `materials[*]` y solo nombra extensiones permitidas. */
    @Test
    fun extensionsOnlyInMaterials() {
        val paths = keyPaths(gltf, "", "extensions")
        assertTrue("Sin extensiones en materiales", paths.isNotEmpty())
        for (path in paths) assertTrue("extensions fuera de materiales: $path", Regex("""^/materials/\d+$""").matches(path))
        for (material in gltf.getValue("materials").jsonArray) {
            val extensions = material.jsonObject["extensions"]?.jsonObject ?: continue
            assertTrue("Extensiones: ${extensions.keys}", ALLOWED_EXTENSIONS.containsAll(extensions.keys))
        }
    }

    @Test
    fun noExtrasAndFixedAsset() {
        assertEquals(emptyList<String>(), keyPaths(gltf, "", "extras"))
        val asset = gltf.getValue("asset").jsonObject
        assertEquals(setOf("version", "generator"), asset.keys)
        assertEquals("2.0", asset.getValue("version").jsonPrimitive.content)
        assertEquals("kia-connect car-model v2", asset.getValue("generator").jsonPrimitive.content)
    }

    @Test
    fun singleBinChunk() {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(GLB_MAGIC, buffer.getInt(0))
        assertEquals(2, buffer.getInt(4))
        assertEquals(bytes.size, buffer.getInt(8))
        val jsonLength = buffer.getInt(12)
        assertEquals(CHUNK_JSON, buffer.getInt(16))
        val binStart = 20 + jsonLength
        val binLength = buffer.getInt(binStart)
        assertEquals(CHUNK_BIN, buffer.getInt(binStart + 4))
        assertEquals("Trozos de más tras el BIN", bytes.size, binStart + 8 + binLength)
        val declared = gltf.getValue("buffers").jsonArray[0].jsonObject.getValue("byteLength").jsonPrimitive.intOrNull
        assertEquals(binLength, declared)
    }

    @Test
    fun exactNodeNames() {
        val names = nodes().map { it.getValue("name").jsonPrimitive.content }
        val expected = CarPart.entries.map { it.name } + DECORATIVE
        assertEquals(expected.sorted(), names.sorted())
        assertEquals(names.size, names.toSet().size)
    }

    @Test
    fun budget() {
        assertTrue("Tamaño ${bytes.size}", bytes.size <= MAX_BYTES)
        val accessors = gltf.getValue("accessors").jsonArray
        val triangles = gltf.getValue("meshes").jsonArray.sumOf { mesh ->
            mesh.jsonObject.getValue("primitives").jsonArray.sumOf { primitive ->
                val p = primitive.jsonObject
                val mode = p["mode"]?.jsonPrimitive?.intOrNull ?: TRIANGLES
                assertEquals("Solo triángulos", TRIANGLES, mode)
                val index = p.getValue("indices").jsonPrimitive.intOrNull ?: error("indices")
                accessors[index].jsonObject.getValue("count").jsonPrimitive.intOrNull!! / 3
            }
        }
        assertTrue("Triángulos: $triangles", triangles in 1..MAX_TRIANGLES)
    }

    /** gltfio crea una instancia de material por primitiva: cada pieza con material propio, sin compartir. */
    @Test
    fun onePartOneMaterial() {
        val used = mutableMapOf<Int, String>()
        for (node in nodes()) {
            val name = node.getValue("name").jsonPrimitive.content
            assertTrue("$name sin transformación", (listOf("matrix", "translation") + listOf("rotation", "scale") + "children").none { it in node })
            val mesh = node.getValue("mesh").jsonPrimitive.intOrNull ?: error("mesh")
            val primitives = gltf.getValue("meshes").jsonArray[mesh].jsonObject.getValue("primitives").jsonArray
            assertEquals("$name: primitivas", 1, primitives.size)
            val material = primitives[0].jsonObject.getValue("material").jsonPrimitive.intOrNull ?: error("material")
            val previous = used.put(material, name)
            assertTrue("Material $material compartido por $previous y $name", previous == null)
        }
    }

    @Test
    fun anchorsOnTheirParts() {
        val boxes = boxes()
        for ((part, anchor) in CarSceneModel.anchors) {
            val (min, max) = boxes.getValue(part.name)
            val p = anchor.first
            val coords = listOf(p.x, p.y, p.z)
            for (axis in 0..2) {
                assertTrue(
                    "$part eje $axis: ${coords[axis]} fuera de ${min[axis]}..${max[axis]}",
                    coords[axis] >= min[axis] - TOLERANCE && coords[axis] <= max[axis] + TOLERANCE,
                )
            }
        }
    }

    @Test
    fun sidesMatch() {
        // Sin la sombra, que es más larga que el coche a propósito (shadowUnderCar).
        val boxes = boxes() - "SHADOW"
        for ((name, box) in boxes) {
            if (name.endsWith("_LEFT")) assertTrue("$name no está en x > 0", box.first[0] > 0.0)
            if (name.endsWith("_RIGHT")) assertTrue("$name no está en x < 0", box.second[0] < 0.0)
        }
        val min = DoubleArray(3) { axis -> boxes.values.minOf { it.first[axis] } }
        val max = DoubleArray(3) { axis -> boxes.values.maxOf { it.second[axis] } }
        // Ancho con retrovisores (x) 2,05, alto (y) 1,62 y largo (z) 4,30 m.
        val limits = doubleArrayOf(2.05, 1.62, 4.30)
        for (axis in 0..2) {
            assertTrue("Eje $axis: ${max[axis] - min[axis]} > ${limits[axis]}", max[axis] - min[axis] <= limits[axis] + 1e-4)
        }
        assertTrue("El coche no apoya en el suelo", min[1] >= -1e-4)
    }

    /** CA5 de #30: la sombra, casi a ras de suelo y algo mayor que la planta del coche. */
    @Test
    fun shadowUnderCar() {
        val boxes = boxes()
        val (low, high) = boxes.getValue("SHADOW")
        assertTrue("Altura ${low[1]}..${high[1]}", low[1] >= 0.002 && high[1] <= 0.006)
        val car = (boxes - "SHADOW").values
        for (axis in listOf(0, 2)) {
            val size = car.maxOf { it.second[axis] } - car.minOf { it.first[axis] }
            val ratio = (high[axis] - low[axis]) / size
            assertTrue("Eje $axis: $ratio", ratio in 1.0..1.15)
        }
    }

    /** CA3 de #30: gltfio crea una entidad y una instancia de material por nodo; 30 es el tope acordado. */
    @Test
    fun nodeLimit() {
        assertTrue("Nodos: ${nodes().size}", nodes().size <= MAX_NODES)
    }

    /** CA4 de #30. */
    @Test
    fun normalsAreUnit() {
        for ((name, mesh) in geometry()) {
            for (i in 0 until mesh.count) {
                val n = mesh.normal(i)
                val length = sqrt(dot(n, n))
                assertTrue("$name, normal $i: $length", length in 0.98..1.02)
            }
        }
    }

    /** CA4 de #30: el orden de los vértices y las normales dicen lo mismo; si no, el motor descarta la cara buena. */
    @Test
    fun facesPointOutward() {
        for ((name, mesh) in geometry()) {
            if (name == "SHADOW" || name == "INTERIOR") continue
            val out = mesh.triangles().count { (a, b, c) ->
                val mean = DoubleArray(3) { k -> mesh.normal(a)[k] + mesh.normal(b)[k] + mesh.normal(c)[k] }
                dot(mesh.faceNormal(a, b, c), mean) > 0
            }
            val total = mesh.indices.size / 3
            assertTrue("$name: $out de $total", out >= total * 0.99)
        }
    }

    /** CA4 de #30. */
    @Test
    fun noDegenerateTriangles() {
        for ((name, mesh) in geometry()) {
            val bad = mesh.triangles().count { (a, b, c) ->
                val n = mesh.faceNormal(a, b, c)
                sqrt(dot(n, n)) / 2 <= 1e-8
            }
            assertEquals("$name: triángulos sin área", 0, bad)
        }
    }

    /** CA6 de #30. */
    @Test
    fun vertexColorsAreBytes() {
        for (node in nodes()) {
            val name = node.name()
            val color = accessor(attributes(node)["COLOR_0"] ?: error("$name sin COLOR_0"))
            assertEquals("$name: tipo", UNSIGNED_BYTE, color.int("componentType"))
            assertEquals("$name: VEC4", "VEC4", color.getValue("type").jsonPrimitive.content)
            assertEquals("$name: normalizado", "true", color["normalized"]?.jsonPrimitive?.content)
        }
    }

    /** CA6 de #30. */
    @Test
    fun paintAndTiresOpaque() {
        val materials = gltf.getValue("materials").jsonArray
        for (node in nodes()) {
            val name = node.name()
            val mode = materials[primitive(node).int("material")].jsonObject["alphaMode"]?.jsonPrimitive?.content ?: "OPAQUE"
            val blend = name in BLENDED || name.startsWith("WINDOW_")
            assertEquals(name, if (blend) "BLEND" else "OPAQUE", mode)
        }
    }

    /** CA5 de #30. */
    @Test
    fun wheelsTouchGround() {
        val tires = boxes().filterKeys { it.startsWith("TIRE_") }
        assertEquals(4, tires.size)
        for ((name, box) in tires) assertTrue("$name: ${box.first[1]}", box.first[1] in 0.0..0.005)
    }

    /** CA5 de #30: cada caja izquierda es la derecha reflejada en x. */
    @Test
    fun mirrorSymmetry() {
        val boxes = boxes()
        val left = boxes.keys.filter { it.endsWith("_LEFT") }
        assertTrue("Piezas izquierdas: $left", left.size >= 9)
        for (name in left) {
            val (min, max) = boxes.getValue(name)
            val (otherMin, otherMax) = boxes.getValue(name.removeSuffix("_LEFT") + "_RIGHT")
            assertEquals("$name: x", min[0], -otherMax[0], 0.001)
            assertEquals("$name: x", max[0], -otherMin[0], 0.001)
            for (axis in 1..2) {
                assertEquals("$name: eje $axis", min[axis], otherMin[axis], 0.001)
                assertEquals("$name: eje $axis", max[axis], otherMax[axis], 0.001)
            }
        }
    }

    /** CA5 de #30: alto, ruedas y altura libre de un SUV compacto genérico. */
    @Test
    fun bodyIsSuv() {
        val boxes = boxes() - "SHADOW"
        val height = boxes.values.maxOf { it.second[1] } - boxes.values.minOf { it.first[1] }
        assertTrue("Alto $height", height >= 1.55)
        val tires = boxes.filterKeys { it.startsWith("TIRE_") }.values
        for (box in tires) assertTrue("Radio de rueda", (box.second[1] - box.first[1]) / 2 >= 0.36)
        // Entre ejes: de detrás de las ruedas delanteras a delante de las traseras.
        val front = tires.filter { it.first[2] > 0 }.minOf { it.first[2] }
        val rear = tires.filter { it.first[2] < 0 }.maxOf { it.second[2] }
        val meshes = geometry()
        for (name in listOf("BODY", "TRIM")) {
            val mesh = meshes.getValue(name)
            val between = (0 until mesh.count).map { mesh.position(it) }.filter { it[2] in rear..front }
            assertTrue("$name sin vértices entre ejes", between.isNotEmpty())
            assertTrue("$name: altura libre", between.minOf { it[1] } >= 0.15)
        }
    }

    /**
     * CA12b de #30 (S6): el cargador del motor no valida los accesores; un error del generador llegaría al driver. Cada
     * accesor cabe en su bufferView y este en el BIN, los índices están en rango y no hay NaN ni infinitos.
     */
    @Test
    fun accessorsInBounds() {
        val binLength = bin().remaining()
        val views = gltf.getValue("bufferViews").jsonArray.map { it.jsonObject }
        for ((i, view) in views.withIndex()) {
            val start = view["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0
            assertTrue("bufferView $i", start >= 0 && start + view.int("byteLength") <= binLength)
        }
        for ((i, element) in gltf.getValue("accessors").jsonArray.withIndex()) {
            val accessor = element.jsonObject
            val size = accessor.int("count") * componentSize(accessor) * components(accessor)
            val start = accessor["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0
            val view = views[accessor.int("bufferView")]
            assertTrue("Sin entrelazar: accesor $i", "byteStride" !in view)
            assertTrue("Accesor $i", start >= 0 && start + size <= view.int("byteLength"))
            for (key in listOf("min", "max")) {
                val limits = accessor[key]?.let { vector(it) } ?: continue
                assertTrue("Accesor $i: $key", limits.all { it.isFinite() })
            }
        }
        for (node in nodes()) {
            val name = node.name()
            val counts = attributes(node).values.map { accessor(it).int("count") }.toSet()
            assertEquals("$name: vértices por atributo", 1, counts.size)
        }
        for ((name, mesh) in geometry()) {
            assertTrue("$name: índices", mesh.indices.isNotEmpty() && mesh.indices.all { it in 0 until mesh.count })
            assertEquals("$name: índices de tres en tres", 0, mesh.indices.size % 3)
            assertTrue("$name: números", mesh.positions.all { it.isFinite() } && mesh.normals.all { it.isFinite() })
        }
    }

    /** Las cajas de los demás casos salen del `min`/`max` declarado: tiene que ser el de los vértices de verdad. */
    @Test
    fun declaredBoxesMatchVertices() {
        val declared = boxes()
        val meshes = geometry()
        assertEquals(meshes.keys, declared.keys)
        for ((name, mesh) in meshes) {
            val (min, max) = declared.getValue(name)
            for (axis in 0..2) {
                val values = (0 until mesh.count).map { mesh.position(it)[axis] }
                assertEquals("$name: mínimo del eje $axis", values.min(), min[axis], 1e-6)
                assertEquals("$name: máximo del eje $axis", values.max(), max[axis], 1e-6)
            }
        }
    }

    /** Malla de una pieza leída del BIN. */
    private class Geometry(val positions: FloatArray, val normals: FloatArray, val indices: IntArray) {
        val count = positions.size / 3

        fun position(i: Int): DoubleArray = DoubleArray(3) { positions[3 * i + it].toDouble() }

        fun normal(i: Int): DoubleArray = DoubleArray(3) { normals[3 * i + it].toDouble() }

        fun triangles(): List<Triple<Int, Int, Int>> =
            (indices.indices step 3).map { Triple(indices[it], indices[it + 1], indices[it + 2]) }

        /** Producto vectorial de dos lados: el doble del área, hacia fuera si el orden es antihorario. */
        fun faceNormal(a: Int, b: Int, c: Int): DoubleArray {
            val (pa, pb) = position(a) to position(b)
            val pc = position(c)
            val u = DoubleArray(3) { pb[it] - pa[it] }
            val v = DoubleArray(3) { pc[it] - pa[it] }
            return doubleArrayOf(u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0])
        }
    }

    private val meshes: Map<String, Geometry> by lazy {
        nodes().associate { node ->
            val attributes = attributes(node)
            node.name() to Geometry(
                floats(attributes.getValue("POSITION")),
                floats(attributes.getValue("NORMAL")),
                shorts(primitive(node).int("indices")),
            )
        }
    }

    private fun geometry(): Map<String, Geometry> = meshes

    private fun dot(a: DoubleArray, b: DoubleArray): Double = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

    private fun JsonObject.int(key: String): Int = getValue(key).jsonPrimitive.intOrNull ?: error(key)

    private fun JsonObject.name(): String = getValue("name").jsonPrimitive.content

    private fun accessor(index: Int): JsonObject = gltf.getValue("accessors").jsonArray[index].jsonObject

    private fun primitive(node: JsonObject): JsonObject =
        gltf.getValue("meshes").jsonArray[node.int("mesh")].jsonObject.getValue("primitives").jsonArray[0].jsonObject

    private fun attributes(node: JsonObject): Map<String, Int> =
        primitive(node).getValue("attributes").jsonObject.mapValues { (key, v) -> v.jsonPrimitive.intOrNull ?: error(key) }

    private fun components(accessor: JsonObject): Int = when (val type = accessor.getValue("type").jsonPrimitive.content) {
        "SCALAR" -> 1
        "VEC3" -> 3
        "VEC4" -> 4
        else -> error("Tipo $type")
    }

    private fun componentSize(accessor: JsonObject): Int = when (val type = accessor.int("componentType")) {
        UNSIGNED_BYTE -> 1
        UNSIGNED_SHORT -> 2
        FLOAT -> 4
        else -> error("Componente $type")
    }

    /** El trozo BIN, desde su primer byte. */
    private fun bin(): ByteBuffer {
        val header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val start = 20 + header.getInt(12)
        return ByteBuffer.wrap(bytes, start + 8, header.getInt(start)).slice().order(ByteOrder.LITTLE_ENDIAN)
    }

    private fun start(accessor: JsonObject): Int {
        val view = gltf.getValue("bufferViews").jsonArray[accessor.int("bufferView")].jsonObject
        return (view["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0) + (accessor["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0)
    }

    private fun floats(index: Int): FloatArray {
        val accessor = accessor(index)
        assertEquals("Accesor $index", FLOAT, accessor.int("componentType"))
        val (buffer, from) = bin() to start(accessor)
        return FloatArray(accessor.int("count") * components(accessor)) { buffer.getFloat(from + 4 * it) }
    }

    private fun shorts(index: Int): IntArray {
        val accessor = accessor(index)
        assertEquals("Accesor $index", UNSIGNED_SHORT, accessor.int("componentType"))
        val (buffer, from) = bin() to start(accessor)
        return IntArray(accessor.int("count")) { buffer.getShort(from + 2 * it).toInt() and 0xFFFF }
    }

    private fun nodes(): List<JsonObject> = gltf.getValue("nodes").jsonArray.map { it.jsonObject }

    /** Caja de la malla de cada nodo, por el min/max de su POSITION (los nodos no tienen transformación). */
    private fun boxes(): Map<String, Pair<DoubleArray, DoubleArray>> {
        val accessors = gltf.getValue("accessors").jsonArray
        return nodes().associate { node ->
            val mesh = node.getValue("mesh").jsonPrimitive.intOrNull ?: error("mesh")
            val primitive = gltf.getValue("meshes").jsonArray[mesh].jsonObject.getValue("primitives").jsonArray[0].jsonObject
            val position = primitive.getValue("attributes").jsonObject.getValue("POSITION").jsonPrimitive.intOrNull ?: error("POSITION")
            val accessor = accessors[position].jsonObject
            node.getValue("name").jsonPrimitive.content to (vector(accessor.getValue("min")) to vector(accessor.getValue("max")))
        }
    }

    private fun vector(element: JsonElement): DoubleArray =
        element.jsonArray.map { it.jsonPrimitive.doubleOrNull ?: error("número") }.toDoubleArray()

    /** Rutas (`/a/0/b`) de los objetos que tienen la clave [key], en todo el árbol. */
    private fun keyPaths(element: JsonElement, path: String, key: String): List<String> = when (element) {
        is JsonObject -> (if (key in element) listOf(path) else emptyList()) +
            element.flatMap { (k, v) -> keyPaths(v, "$path/$k", key) }
        is JsonArray -> element.flatMapIndexed { i, v -> keyPaths(v, "$path/$i", key) }
        is JsonPrimitive -> emptyList()
    }

    private fun parse(): Pair<JsonObject, Int> {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val length = buffer.getInt(12)
        val text = String(bytes, 20, length, Charsets.UTF_8).trimEnd()
        return Json.parseToJsonElement(text).jsonObject to length
    }

    private fun glbFile(): File {
        val path = System.getProperty("kia.mainDir")
            ?: throw AssertionError("Falta la propiedad de sistema kia.mainDir (la fija app/build.gradle.kts)")
        val file = File(path, "res/raw/car_v1.glb")
        assertTrue("No existe res/raw/car_v1.glb", file.isFile)
        return file
    }

    private companion object {
        const val GLB_MAGIC = 0x46546C67
        const val CHUNK_JSON = 0x4E4F534A
        const val CHUNK_BIN = 0x004E4942
        const val TRIANGLES = 4
        const val UNSIGNED_BYTE = 5121
        const val UNSIGNED_SHORT = 5123
        const val FLOAT = 5126
        const val MAX_BYTES = 1_048_576
        const val MAX_TRIANGLES = 40_000
        const val MAX_NODES = 30
        const val TOLERANCE = 0.05
        val ALLOWED_EXTENSIONS = setOf("KHR_materials_clearcoat", "KHR_materials_unlit")
        val DECORATIVE = listOf("BODY", "ROOF") + listOf("WINDSHIELD", "REAR_WINDOW") +
            listOf("RIM_FRONT_LEFT", "RIM_FRONT_RIGHT") + listOf("RIM_REAR_LEFT", "RIM_REAR_RIGHT") +
            listOf("LAMP_FRONT", "LAMP_REAR") + "SHADOW" + listOf("TRIM", "INTERIOR") + listOf("MIRROR_LEFT", "MIRROR_RIGHT")
        val BLENDED = setOf("WINDSHIELD", "REAR_WINDOW") + setOf("SUNROOF", "SHADOW")
    }
}
