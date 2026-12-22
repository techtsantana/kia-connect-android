package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.VehicleDetails

/** Tarjeta «Ficha del coche» de Ajustes (#36). Kotlin puro. Sale de la ficha guardada: no pide nada a Kia. */
object VehicleDetailsFormat {
    const val TITLE = "Ficha del coche"
    const val MISSING = "Kia no lo da, o no se entiende"
    const val NOTE = "Es la que dio Kia al elegir el coche. La fecha puede ser la del alta en el servicio, no la de matriculación."
    const val NOT_SAVED = "La ficha todavía no está guardada. Para verla, pulsa «Cambiar de vehículo» y elige el coche otra vez " +
        "(1 petición)."

    /** null (coche elegido antes de que existiera la ficha): sin filas y con [NOT_SAVED]. */
    fun block(details: VehicleDetails?): InfoBlock {
        if (details == null) return InfoBlock(TITLE, emptyList(), note = NOT_SAVED)
        return InfoBlock(
            TITLE,
            listOf(
                InfoRow("Año del modelo", details.modelYear ?: MISSING),
                InfoRow("Fecha de alta", details.registeredOn?.let(::dayMonthYear) ?: MISSING),
            ),
            note = NOTE,
        )
    }

    /** «aaaa-mm-dd» (ya validada en `core/`) → «dd/mm/aaaa». */
    private fun dayMonthYear(isoDate: String): String = isoDate.split('-').asReversed().joinToString("/")
}
