package io.github.techtsantana.kiaconnect.core.api

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Grupos de campos sin usar, por su primer tramo: `Green` → ELECTRIC, `Location` → LOCATION, el resto → UNKNOWN. */
enum class FieldGroup { UNKNOWN, ELECTRIC, LOCATION }

/**
 * Nombres de los campos que ha mandado el coche y la app no usa (#36): ninguno de [StatusPath]. **Nunca lleva valores.**
 *
 * [names]: rutas por grupo, sin duplicados, en orden alfabético y sin grupos vacíos. [hidden]: campos cuyo nombre no pasa
 * [FieldVocabulary] (podría llevar un dato) o que están demasiado hondos; solo se cuentan. [truncated]: se llegó al límite
 * y la lista está incompleta.
 */
data class UnusedFields(val names: Map<FieldGroup, List<String>>, val hidden: Int, val truncated: Boolean) {

    /** Solo cantidades. */
    override fun toString(): String =
        "UnusedFields(names=${names.values.sumOf { it.size }}, hidden=$hidden, truncated=$truncated)"

    internal companion object {
        /** Niveles de objetos y arrays; cada array anidado cuenta como uno. `state.Vehicle` es el primero. */
        const val MAX_LEVELS = 12

        /** Nombres, y también ocultos, a los que se detiene el recorrido. */
        const val MAX_FIELDS = 400

        private val USED: Set<String> = StatusPath.entries.map { it.path }.toSet()

        /** Recorre [state] (`state.Vehicle`). Nunca lanza. */
        fun of(state: JsonObject): UnusedFields {
            val walk = Walk()
            walk.visitObject(state, path = "", group = null, level = 1)
            val names = FieldGroup.entries.mapNotNull { group ->
                walk.names[group]?.let { group to it.sorted() }
            }.toMap()
            return UnusedFields(names, walk.hidden.size, walk.full)
        }

        private fun groupOf(segment: String): FieldGroup = when (segment) {
            "Green" -> FieldGroup.ELECTRIC
            "Location" -> FieldGroup.LOCATION
            else -> FieldGroup.UNKNOWN
        }
    }

    /** Un recorrido. Las hojas usadas, nulas o repetidas no suman: el coste es lineal en el tamaño del estado. */
    private class Walk {
        val names = mutableMapOf<FieldGroup, MutableSet<String>>()

        /** Rutas ocultas, solo para no contar dos veces la misma: no salen de aquí. */
        val hidden = mutableSetOf<String>()

        val full: Boolean get() = hidden.size >= MAX_FIELDS || names.values.sumOf { it.size } >= MAX_FIELDS

        /** [group] es null solo en la raíz: lo decide el primer tramo. */
        fun visitObject(element: JsonObject, path: String, group: FieldGroup?, level: Int) {
            for ((segment, value) in element) {
                if (full) return
                if (value is JsonNull) continue
                val child = if (path.isEmpty()) segment else "$path.$segment"
                if (FieldVocabulary.isKnown(segment)) {
                    visit(value, child, group ?: groupOf(segment), level + 1)
                } else {
                    hidden.add(child)
                }
            }
        }

        /** [level] es el nivel que ocuparía [element] si es un objeto o un array. */
        private fun visit(element: JsonElement, path: String, group: FieldGroup, level: Int) {
            when (element) {
                is JsonNull -> Unit
                is JsonPrimitive -> addName(path, group)
                is JsonObject -> when {
                    element.isEmpty() -> addName(path, group)
                    level > MAX_LEVELS -> hidden.add(path)
                    else -> visitObject(element, path, group, level)
                }
                is JsonArray -> when {
                    element.isEmpty() -> addName(path, group)
                    level > MAX_LEVELS -> hidden.add(path)
                    else -> for (item in element) {
                        if (full) return
                        visit(item, "$path[]", group, level + 1)
                    }
                }
            }
        }

        private fun addName(path: String, group: FieldGroup) {
            if (path !in USED) names.getOrPut(group) { mutableSetOf() }.add(path)
        }
    }
}
