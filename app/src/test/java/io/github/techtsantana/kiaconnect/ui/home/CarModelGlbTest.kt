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

/**
 * CA27-CA29 de #27 (S10): el modelo `res/raw/car_v1.glb` es autocontenido (nada externo que cargar), con la forma del
 * contrato (nodos, un material por pieza), dentro del presupuesto, y los anclajes de los marcadores caen sobre su pieza.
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
        assertEquals("kia-connect car-model v1", asset.getValue("generator").jsonPrimitive.content)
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
        val boxes = boxes()
        for ((name, box) in boxes) {
            if (name.endsWith("_LEFT")) assertTrue("$name no está en x > 0", box.first[0] > 0.0)
            if (name.endsWith("_RIGHT")) assertTrue("$name no está en x < 0", box.second[0] < 0.0)
        }
        val min = DoubleArray(3) { axis -> boxes.values.minOf { it.first[axis] } }
        val max = DoubleArray(3) { axis -> boxes.values.maxOf { it.second[axis] } }
        // Ancho (x) 1,80, alto (y) 1,50 y largo (z) 4,30 m.
        val limits = doubleArrayOf(1.80, 1.50, 4.30)
        for (axis in 0..2) {
            assertTrue("Eje $axis: ${max[axis] - min[axis]} > ${limits[axis]}", max[axis] - min[axis] <= limits[axis] + 1e-4)
        }
        assertTrue("El coche no apoya en el suelo", min[1] >= -1e-4)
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
        const val MAX_BYTES = 400 * 1024
        const val MAX_TRIANGLES = 20_000
        const val TOLERANCE = 0.05
        val ALLOWED_EXTENSIONS = setOf("KHR_materials_clearcoat", "KHR_materials_unlit")
        val DECORATIVE = listOf("BODY", "ROOF") + listOf("WINDSHIELD", "REAR_WINDOW") +
            listOf("RIM_FRONT_LEFT", "RIM_FRONT_RIGHT") + listOf("RIM_REAR_LEFT", "RIM_REAR_RIGHT") +
            listOf("LAMP_FRONT", "LAMP_REAR") + "SHADOW"
    }
}
