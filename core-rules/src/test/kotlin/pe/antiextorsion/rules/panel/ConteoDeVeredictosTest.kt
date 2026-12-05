package pe.antiextorsion.rules.panel

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import pe.antiextorsion.rules.Clase

class ConteoDeVeredictosTest {

    @Test
    fun `un conteo nuevo esta en cero y no inventa porcentajes`() {
        val conteo = ConteoDeVeredictos()

        assertEquals(0, conteo.total)
        Clase.entries.forEach { assertEquals(0, conteo.porcentaje(it), it.name) }
    }

    @Test
    fun `sumar cuenta solo la clase que llego`() {
        val conteo = ConteoDeVeredictos()
            .sumar(Clase.EXTORSION)
            .sumar(Clase.ESTAFA)
            .sumar(Clase.ESTAFA)
            .sumar(Clase.OTRO)

        assertEquals(1, conteo.de(Clase.EXTORSION))
        assertEquals(2, conteo.de(Clase.ESTAFA))
        assertEquals(1, conteo.de(Clase.OTRO))
        assertEquals(4, conteo.total)
    }

    @Test
    fun `los porcentajes se redondean y suman cien`() {
        val conteo = ConteoDeVeredictos(extorsion = 1, estafa = 1, otro = 1)

        assertEquals(100, Clase.entries.sumOf { conteo.porcentaje(it) })
    }

    @Test
    fun `los porcentajes de un caso tipico son los esperados`() {
        val conteo = ConteoDeVeredictos(extorsion = 3, estafa = 7, otro = 32)

        assertEquals(7, conteo.porcentaje(Clase.EXTORSION))
        assertEquals(17, conteo.porcentaje(Clase.ESTAFA))
        assertEquals(76, conteo.porcentaje(Clase.OTRO))
    }

    @Test
    fun `una cuenta negativa es un error, no un dato`() {
        assertFailsWith<IllegalArgumentException> { ConteoDeVeredictos(extorsion = -1) }
    }
}
