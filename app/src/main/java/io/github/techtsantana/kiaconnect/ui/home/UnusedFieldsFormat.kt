package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.FieldGroup
import io.github.techtsantana.kiaconnect.core.api.UnusedFields

/** Un grupo de «Campos sin interpretar». `toString`: título y número de nombres. */
class NameSection(val title: String, val help: String?, val names: List<String>) {
    override fun toString(): String = "NameSection(title=$title, names=${names.size})"
}

/** Textos de «Campos sin interpretar» (#36). Kotlin puro. Solo nombres de campo ya filtrados en `core/`, nunca valores. */
object UnusedFieldsFormat {
    const val TRUNCATED = "Hay demasiados campos: la lista está incompleta."

    const val NOT_READ = "Todavía no se ha leído el estado en esta visita. Abre «Estado» para leerlo: esta pantalla no pide nada a Kia."
    const val READING = "Se está leyendo el estado. Si la lectura sale bien, la lista aparecerá aquí."
    const val READ_FAILED = "La última lectura del estado ha fallado, y la lista sale de ella. Abre «Estado» para ver el motivo."
    const val NO_DATA = "Kia no ha dado el estado de este coche en la última lectura, y la lista sale de él."

    /** Por qué no hay lista, según la lectura de «Estado»; null si la hay. */
    fun noListLine(status: Load<*>): String? = when (status) {
        is Load.Loaded -> null
        Load.Idle -> NOT_READ
        Load.Loading -> READING
        Load.NoData -> NO_DATA
        is Load.Failed -> READ_FAILED
    }

    /** Un apartado por grupo con nombres, en el orden de [FieldGroup]. */
    fun sections(fields: UnusedFields): List<NameSection> = FieldGroup.entries.mapNotNull { group ->
        val names = fields.names[group].orEmpty()
        if (names.isEmpty()) null else NameSection(title(group), help(group), names)
    }

    /** Cuántos campos no enseñan su nombre; null si ninguno. */
    fun hiddenLine(fields: UnusedFields): String? = when (fields.hidden) {
        0 -> null
        1 -> "1 campo más tiene un nombre que la app no reconoce. No se enseña, por si llevara algún dato."
        else -> "${fields.hidden} campos más tienen un nombre que la app no reconoce. No se enseña, por si llevara algún dato."
    }

    /** [TRUNCATED] si se llegó al límite; null si la lista está completa. */
    fun truncatedLine(fields: UnusedFields): String? = if (fields.truncated) TRUNCATED else null

    /** Si la app usa todo lo recibido: solo sin nombres, sin ocultos y con la lista completa. */
    fun allUsed(fields: UnusedFields): Boolean =
        sections(fields).isEmpty() && hiddenLine(fields) == null && truncatedLine(fields) == null

    private fun title(group: FieldGroup): String = when (group) {
        FieldGroup.UNKNOWN -> "Sin interpretar"
        FieldGroup.ELECTRIC -> "Batería de tracción y carga"
        FieldGroup.LOCATION -> "Posición"
    }

    private fun help(group: FieldGroup): String? = when (group) {
        FieldGroup.UNKNOWN -> null
        FieldGroup.ELECTRIC -> "La app los reconoce, pero todavía no los enseña."
        FieldGroup.LOCATION -> "La app usa la de la pestaña Ubicación, no esta."
    }
}
