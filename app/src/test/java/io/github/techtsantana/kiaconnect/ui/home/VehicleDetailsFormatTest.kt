package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.VehicleDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** CA15 de #36: «Ficha del coche» distingue la ficha completa, el dato que falta y la que no está guardada. */
class VehicleDetailsFormatTest {

    @Test
    fun threeCases() {
        val complete = VehicleDetailsFormat.block(VehicleDetails("2021", "2022-02-28"))
        assertEquals("Ficha del coche", complete.title)
        assertEquals(listOf(InfoRow("Año del modelo", "2021"), InfoRow("Fecha de alta", "28/02/2022")), complete.rows)
        assertEquals(VehicleDetailsFormat.NOTE, complete.note)

        val missing = VehicleDetailsFormat.block(VehicleDetails(null, null))
        assertEquals(listOf("Año del modelo", "Fecha de alta"), missing.rows.map { it.label })
        assertEquals(setOf("Kia no lo da, o no se entiende"), missing.rows.map { it.value }.toSet())
        assertEquals(VehicleDetailsFormat.NOTE, missing.note)

        val notSaved = VehicleDetailsFormat.block(null)
        assertEquals(emptyList<InfoRow>(), notSaved.rows)
        assertEquals(
            "La ficha todavía no está guardada. Para verla, pulsa «Cambiar de vehículo» y elige el coche otra vez (1 petición).",
            notSaved.note,
        )

        for (block in listOf(complete, missing, notSaved)) assertFalse(block.rows.any { it.warning })
        assertEquals("InfoBlock(title=Ficha del coche, kind=null, rows=2)", complete.toString())
    }
}
