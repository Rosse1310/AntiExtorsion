package pe.antiextorsion.rules.remoto

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** El tope de consultas por dia que cuenta el propio telefono (SPEC F2). */
class TopeDiarioTest {

    @Test
    fun `la primera consulta del dia se permite y queda contada`() {
        val estado = TopeDiario.pedir(diaGuardado = HOY, consultasGuardadas = 0, hoy = HOY, tope = 3)

        assertEquals(EstadoDelTope(permitida = true, dia = HOY, consultas = 1), estado)
    }

    @Test
    fun `la consulta que iguala el tope se permite`() {
        val estado = TopeDiario.pedir(HOY, consultasGuardadas = 2, hoy = HOY, tope = 3)

        assertTrue(estado.permitida, "la tercera de tres es la del tope y se permite")
        assertEquals(3, estado.consultas)
    }

    @Test
    fun `la consulta que pasa del tope se rechaza`() {
        val estado = TopeDiario.pedir(HOY, consultasGuardadas = 3, hoy = HOY, tope = 3)

        assertFalse(estado.permitida)
    }

    /**
     * La cuenta sube aunque se rechace. Si no subiera, no habria forma de ver
     * cuanto insiste un telefono que ya gasto su cuota.
     */
    @Test
    fun `la cuenta sigue subiendo despues del tope`() {
        val estado = TopeDiario.pedir(HOY, consultasGuardadas = 7, hoy = HOY, tope = 3)

        assertFalse(estado.permitida)
        assertEquals(8, estado.consultas)
    }

    @Test
    fun `al dia siguiente se empieza de cero`() {
        val estado = TopeDiario.pedir(diaGuardado = HOY, consultasGuardadas = 500, hoy = HOY + 1, tope = 3)

        assertEquals(EstadoDelTope(permitida = true, dia = HOY + 1, consultas = 1), estado)
    }

    /**
     * Si alguien corrige la fecha del telefono hacia atras, se vuelve a contar
     * en vez de quedarse bloqueado hasta que el reloj alcance el dia guardado.
     */
    @Test
    fun `un dia anterior al guardado tambien empieza de cero`() {
        val estado = TopeDiario.pedir(diaGuardado = HOY, consultasGuardadas = 500, hoy = HOY - 30, tope = 3)

        assertEquals(EstadoDelTope(permitida = true, dia = HOY - 30, consultas = 1), estado)
    }

    @Test
    fun `un contador vacio se comporta como un dia nuevo`() {
        val estado = TopeDiario.pedir(diaGuardado = 0, consultasGuardadas = 0, hoy = HOY, tope = 3)

        assertEquals(EstadoDelTope(permitida = true, dia = HOY, consultas = 1), estado)
    }

    @Test
    fun `un tope de cero o negativo es un error de programacion`() {
        assertFailsWith<IllegalArgumentException> { TopeDiario.pedir(HOY, 0, HOY, 0) }
        assertFailsWith<IllegalArgumentException> { TopeDiario.pedir(HOY, 0, HOY, -1) }
    }

    /**
     * El tope de la app y el del servidor tienen que ser el mismo numero. Si el
     * de aqui fuera mas alto, la app gastaria llamadas que el servidor va a
     * rechazar; si fuera mas bajo, el del servidor no se alcanzaria nunca y
     * nadie se enteraria de que esta mal puesto.
     */
    @Test
    fun `el tope por defecto es el mismo que dice la migracion 0003`() {
        assertEquals(200, TopeDiario.POR_DEFECTO)
    }

    private companion object {
        /** 2026-11-28 en dias desde la epoca. Da igual cual sea, solo importa que sea fijo. */
        const val HOY = 20_785L
    }
}
