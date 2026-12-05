package pe.antiextorsion.rules

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExplicacionTest {

    @Test
    fun `las siete senales tienen una explicacion propia y no vacia`() {
        val motivos = Senal.entries.map(Explicacion::motivo)
        motivos.forEach { assertTrue(it.isNotBlank(), "una senal quedo sin explicacion") }
        assertEquals(
            Senal.entries.size,
            motivos.toSet().size,
            "dos senales comparten la misma explicacion, asi la alerta no distingue",
        )
    }

    @Test
    fun `las etiquetas de fraude nunca afirman`() {
        listOf(Clase.EXTORSION, Clase.ESTAFA).forEach { clase ->
            val etiqueta = Explicacion.etiqueta(clase)
            assertTrue(
                etiqueta.startsWith("Posible"),
                "el SPEC F3 exige que la etiqueta no afirme: $etiqueta",
            )
        }
    }

    @Test
    fun `un mensaje normal no se etiqueta con una sospecha`() {
        val etiqueta = Explicacion.etiqueta(Clase.OTRO)
        assertFalse(etiqueta.contains("Posible"), "OTRO no es una sospecha: $etiqueta")
    }

    @Test
    fun `los motivos salen en el orden en que se declararon las senales`() {
        val clasificacion = Clasificacion(
            clase = Clase.EXTORSION,
            confianza = 1.0,
            senales = setOf(Senal.SILENCIO, Senal.AMENAZA, Senal.DINERO),
        )
        assertEquals(
            listOf(
                Explicacion.motivo(Senal.AMENAZA),
                Explicacion.motivo(Senal.DINERO),
                Explicacion.motivo(Senal.SILENCIO),
            ),
            Explicacion.motivos(clasificacion),
        )
    }

    @Test
    fun `un mensaje sin senales no tiene nada que explicar`() {
        val limpio = Clasificacion(Clase.OTRO, 1.0, emptySet())
        assertEquals(emptyList(), Explicacion.motivos(limpio))
    }

    @Test
    fun `la confianza se muestra como porcentaje entero`() {
        assertEquals("100%", Explicacion.confianzaEnPorcentaje(1.0))
        assertEquals("75%", Explicacion.confianzaEnPorcentaje(0.75))
        assertEquals("0%", Explicacion.confianzaEnPorcentaje(0.0))
        assertEquals("67%", Explicacion.confianzaEnPorcentaje(2.0 / 3.0))
    }
}
