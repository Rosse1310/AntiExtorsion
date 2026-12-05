package pe.antiextorsion.rules

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * SPEC seccion 5 y F6.5: el formato internacional y el nacional del mismo
 * abonado se normalizan al mismo numero; los codigos cortos no se clasifican
 * ni se reportan; un remitente alfanumerico no se reporta porque no se puede
 * bloquear ni vetar.
 */
class RemitenteTest {
    @Test
    fun `las formas del mismo movil peruano dan la misma clave`() {
        val esperada = "+51987654321"
        listOf(
            "987654321",
            "+51987654321",
            "0051987654321",
            "51987654321",
            "+51 987 654 321",
            "987-654-321",
            "(+51) 987 654 321",
        ).forEach { entrada ->
            assertEquals(esperada, Remitente.desde(entrada).clave, "entrada: $entrada")
        }
    }

    @Test
    fun `un movil peruano es clasificable y reportable`() {
        val r = Remitente.desde("987654321")
        assertTrue(r is Remitente.Movil)
        assertTrue(r.esClasificable)
        assertTrue(r.esReportable)
    }

    @Test
    fun `un codigo corto no se clasifica ni se reporta`() {
        // SPEC F1: no se clasifican los codigos cortos (longitud <= 6).
        listOf("1", "123", "12345", "123456").forEach { entrada ->
            val r = Remitente.desde(entrada)
            assertTrue(r is Remitente.CodigoCorto, "entrada: $entrada")
            assertFalse(r.esClasificable, "entrada: $entrada")
            assertFalse(r.esReportable, "entrada: $entrada")
        }
    }

    @Test
    fun `siete digitos ya no es codigo corto`() {
        assertFalse(Remitente.desde("1234567") is Remitente.CodigoCorto)
    }

    @Test
    fun `un remitente alfanumerico no se clasifica ni se reporta`() {
        // SPEC C9, cambiado el 2026-11-28: "BCP" tampoco se clasifica, porque
        // de estos remitentes vienen las claves de un solo uso del banco y el
        // texto sale del telefono. Y no se reporta: no se puede vetar.
        val r = Remitente.desde("BCP")
        assertTrue(r is Remitente.Alfanumerico)
        assertFalse(r.esClasificable)
        assertFalse(r.esReportable)
    }

    @Test
    fun `un numero que no se puede normalizar no se reporta`() {
        // Si no se puede llevar a una clave canonica, comparar y vetar seria
        // adivinar. Se clasifica para poder alertar, pero no se reporta.
        val r = Remitente.desde("+447700900123")
        assertTrue(r is Remitente.Desconocido)
        assertTrue(r.esClasificable)
        assertFalse(r.esReportable)
    }

    @Test
    fun `un remitente vacio es desconocido y no se reporta`() {
        val r = Remitente.desde("")
        assertTrue(r is Remitente.Desconocido)
        assertFalse(r.esReportable)
    }

    @Test
    fun `la clave de un no movil conserva el original`() {
        assertEquals("BCP", Remitente.desde("BCP").clave)
        assertEquals("12345", Remitente.desde("12345").clave)
    }
}
