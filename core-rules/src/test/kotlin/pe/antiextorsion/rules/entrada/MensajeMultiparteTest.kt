package pe.antiextorsion.rules.entrada

import pe.antiextorsion.rules.Clase
import pe.antiextorsion.rules.Clasificador
import pe.antiextorsion.rules.DetectorSenales
import pe.antiextorsion.rules.Lexico
import pe.antiextorsion.rules.Senal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MensajeMultiparteTest {

    private val clasificador = Clasificador(DetectorSenales(Lexico.porDefecto()))

    @Test
    fun `las partes se unen en orden y sin separador`() {
        assertEquals(
            "sabemos donde vives",
            MensajeMultiparte.unir(listOf("sabemos ", "donde ", "vives")),
        )
    }

    @Test
    fun `una sola parte se devuelve igual`() {
        assertEquals("hola", MensajeMultiparte.unir(listOf("hola")))
    }

    @Test
    fun `sin partes el texto es vacio`() {
        assertEquals("", MensajeMultiparte.unir(emptyList()))
    }

    /**
     * La razon de ser de esta clase. Un SMS de mas de 160 caracteres llega
     * partido, y el corte puede caer en medio de una palabra. Si se clasifica
     * cada parte por separado, la senal desaparece de las dos.
     */
    @Test
    fun `una senal partida por la mitad se detecta en el mensaje completo`() {
        val primera = "tienes hasta hoy para pagar 500 soles. sabemos donde vi"
        val segunda = "ves, y no le digas a nadie"

        val sueltas = clasificador.clasificar(primera).senales + clasificador.clasificar(segunda).senales
        val completo = clasificador.clasificar(MensajeMultiparte.unir(listOf(primera, segunda)))

        assertTrue(
            Senal.AMENAZA in completo.senales,
            "la amenaza esta partida entre las dos partes y debe verse en el mensaje unido",
        )
        assertTrue(
            Senal.AMENAZA !in sueltas,
            "si esta prueba falla, el ejemplo ya no parte la senal y no prueba nada",
        )
        assertEquals(Clase.EXTORSION, completo.clase)
    }
}
