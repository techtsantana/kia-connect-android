package io.github.techtsantana.kiaconnect.ui.home

import io.github.techtsantana.kiaconnect.core.api.FieldGroup
import io.github.techtsantana.kiaconnect.core.api.UnusedFields
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA12b de #36: textos de «Campos sin interpretar». */
class UnusedFieldsFormatTest {

    @Test
    fun sectionsInOrderWithoutEmptyGroups() {
        val fields = UnusedFields(
            mapOf(
                FieldGroup.LOCATION to listOf("Location.GeoCoord.Altitude"),
                FieldGroup.ELECTRIC to emptyList(),
                FieldGroup.UNKNOWN to listOf("Body.Trailer", "Cabin.FineDust.Level"),
            ),
            hidden = 0,
            truncated = false,
        )
        val sections = UnusedFieldsFormat.sections(fields)
        assertEquals(listOf("Sin interpretar", "Posición"), sections.map { it.title })
        assertEquals(listOf("Body.Trailer", "Cabin.FineDust.Level"), sections[0].names)
        assertNull(sections[0].help)
        assertEquals("La app usa la de la pestaña Ubicación, no esta.", sections[1].help)
        assertEquals("NameSection(title=Sin interpretar, names=2)", sections[0].toString())
        assertFalse(UnusedFieldsFormat.allUsed(fields))

        val electric = UnusedFieldsFormat.sections(UnusedFields(mapOf(FieldGroup.ELECTRIC to listOf("Green.Range")), 0, false)).single()
        assertEquals("Batería de tracción y carga", electric.title)
        assertEquals("La app los reconoce, pero todavía no los enseña.", electric.help)
    }

    @Test
    fun hiddenAndTruncatedAreTold() {
        val none = UnusedFields(emptyMap(), 0, false)
        assertNull(UnusedFieldsFormat.hiddenLine(none))
        assertNull(UnusedFieldsFormat.truncatedLine(none))
        assertTrue(UnusedFieldsFormat.allUsed(none))

        val one = none.copy(hidden = 1)
        assertEquals(
            "1 campo más tiene un nombre que la app no reconoce. No se enseña, por si llevara algún dato.",
            UnusedFieldsFormat.hiddenLine(one),
        )
        assertFalse(UnusedFieldsFormat.allUsed(one))

        val many = none.copy(hidden = 7)
        assertEquals(
            "7 campos más tienen un nombre que la app no reconoce. No se enseña, por si llevara algún dato.",
            UnusedFieldsFormat.hiddenLine(many),
        )
        assertFalse(UnusedFieldsFormat.allUsed(many))

        val cut = none.copy(truncated = true)
        assertEquals("Hay demasiados campos: la lista está incompleta.", UnusedFieldsFormat.truncatedLine(cut))
        assertFalse(UnusedFieldsFormat.allUsed(cut))
    }
}
