package pe.antiextorsion.rules.entrada

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ResumenDeRecepcionTest {

    private val minuto = 60_000L
    private val hora = 60 * minuto
    private val dia = 24 * hora

    @Test
    fun `sin ninguna emision lo dice, y no finge que todo va bien`() {
        assertEquals(
            ResumenDeRecepcion.SIN_NADA,
            ResumenDeRecepcion.texto(emisiones = 0, haceMillis = null, ultimo = null),
        )
    }

    @Test
    fun `con emisiones pero sin resultado avisa de que algo quedo a medias`() {
        val texto = ResumenDeRecepcion.texto(emisiones = 2, haceMillis = null, ultimo = null)

        assertTrue(texto.contains("2"), texto)
        assertTrue(texto.contains("sin terminar"), texto)
    }

    @Test
    fun `con un resultado dice cuantos van, cuando fue y que paso`() {
        val texto = ResumenDeRecepcion.texto(
            emisiones = 5,
            haceMillis = 3 * minuto,
            ultimo = "clase=OTRO",
        )

        assertTrue(texto.contains("5"), texto)
        assertTrue(texto.contains("hace 3 minutos"), texto)
        assertTrue(texto.contains("clase=OTRO"), texto)
    }

    @Test
    fun `menos de un minuto no se cuenta en minutos`() {
        assertEquals("hace un momento", ResumenDeRecepcion.hace(0))
        assertEquals("hace un momento", ResumenDeRecepcion.hace(59_999))
    }

    @Test
    fun `el singular y el plural estan bien en cada unidad`() {
        assertEquals("hace 1 minuto", ResumenDeRecepcion.hace(minuto))
        assertEquals("hace 2 minutos", ResumenDeRecepcion.hace(2 * minuto))
        assertEquals("hace 1 hora", ResumenDeRecepcion.hace(hora))
        assertEquals("hace 2 horas", ResumenDeRecepcion.hace(2 * hora))
        assertEquals("hace 1 dia", ResumenDeRecepcion.hace(dia))
        assertEquals("hace 3 dias", ResumenDeRecepcion.hace(3 * dia))
    }

    @Test
    fun `cada unidad cede a la siguiente justo al completarse`() {
        assertEquals("hace 59 minutos", ResumenDeRecepcion.hace(hora - 1))
        assertEquals("hace 23 horas", ResumenDeRecepcion.hace(dia - 1))
    }
}
