package pe.antiextorsion.rules.eventos

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DespachadorTest {
    private val unEvento: EventoDominio = EventoDominio.ListaSincronizada(numeros = 3)

    @Test
    fun `entrega el evento a todos los manejadores registrados`() {
        val vistos = mutableListOf<String>()
        val despachador = Despachador()
        despachador.registrar("uno") { vistos.add("uno") }
        despachador.registrar("dos") { vistos.add("dos") }

        despachador.publicar(unEvento)

        assertEquals(listOf("uno", "dos"), vistos)
    }

    @Test
    fun `los entrega en el orden en que se registraron`() {
        // El orden es parte del contrato: el SPEC exige que la alerta local no
        // dependa del servidor, asi que el manejador que alerta se registra
        // antes que el que reporta, y eso solo sirve si el orden es estable.
        val vistos = mutableListOf<Int>()
        val despachador = Despachador()
        repeat(5) { i -> despachador.registrar("m$i") { vistos.add(i) } }

        despachador.publicar(unEvento)

        assertEquals(listOf(0, 1, 2, 3, 4), vistos)
    }

    @Test
    fun `un manejador que falla no impide que corran los demas`() {
        // Si el reporte al servidor falla, la alerta ya ocurrio y el filtrado
        // de llamadas sigue funcionando.
        val vistos = mutableListOf<String>()
        val despachador = Despachador()
        despachador.registrar("antes") { vistos.add("antes") }
        despachador.registrar("roto") { error("fallo a proposito") }
        despachador.registrar("despues") { vistos.add("despues") }

        assertFailsWith<FalloAlDespachar> { despachador.publicar(unEvento) }

        assertEquals(listOf("antes", "despues"), vistos)
    }

    @Test
    fun `el fallo se reporta y no se traga`() {
        // Un despachador que silencia excepciones convierte un error en una
        // senal que nunca se detecta. El fallo se agrega y se lanza al final,
        // con el nombre del manejador culpable.
        val despachador = Despachador()
        despachador.registrar("roto") { error("fallo a proposito") }

        val fallo = assertFailsWith<FalloAlDespachar> { despachador.publicar(unEvento) }

        assertTrue(fallo.message!!.contains("roto"))
        assertEquals(1, fallo.fallos.size)
    }

    @Test
    fun `acumula los fallos de varios manejadores`() {
        val despachador = Despachador()
        despachador.registrar("roto1") { error("uno") }
        despachador.registrar("roto2") { error("dos") }

        val fallo = assertFailsWith<FalloAlDespachar> { despachador.publicar(unEvento) }

        assertEquals(2, fallo.fallos.size)
    }

    @Test
    fun `sin manejadores no pasa nada`() {
        Despachador().publicar(unEvento)
    }
}
