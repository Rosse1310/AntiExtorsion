package pe.antiextorsion.rules.panel

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * La regla que este proyecto ya pago una vez: una pantalla no afirma lo que no
 * comprobo. Tener los permisos NO es estar activa; solo lo es cuando el
 * sistema ya entrego al menos un SMS y la app termino de procesarlo.
 */
class EstadoDeDeteccionTest {

    @Test
    fun `sin permisos no esta activa aunque haya recibido antes`() {
        assertEquals(
            EstadoDeDeteccion.SIN_PERMISOS,
            EstadoDeDeteccion.de(permisos = false, emisiones = 5, hayResultado = true),
        )
    }

    @Test
    fun `con permisos y sin ningun SMS todavia no dice activa`() {
        assertEquals(
            EstadoDeDeteccion.ESPERANDO_SMS,
            EstadoDeDeteccion.de(permisos = true, emisiones = 0, hayResultado = false),
        )
    }

    @Test
    fun `con SMS recibidos pero ninguno terminado avisa que algo falla`() {
        assertEquals(
            EstadoDeDeteccion.A_MEDIAS,
            EstadoDeDeteccion.de(permisos = true, emisiones = 2, hayResultado = false),
        )
    }

    @Test
    fun `solo con un SMS procesado de verdad esta activa`() {
        assertEquals(
            EstadoDeDeteccion.ACTIVA,
            EstadoDeDeteccion.de(permisos = true, emisiones = 1, hayResultado = true),
        )
    }
}
