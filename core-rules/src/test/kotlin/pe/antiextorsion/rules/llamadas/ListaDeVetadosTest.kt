package pe.antiextorsion.rules.llamadas

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Lo que entra en la copia local de la lista vetada (SPEC F7, T11).
 *
 * La copia local se compara con `Remitente.clave`, asi que todo lo que entre
 * tiene que estar en esa forma. Lo que no se pueda llevar a ella no sirve para
 * silenciar una llamada y no entra.
 */
class ListaDeVetadosTest {

    @Test
    fun `un movil en E164 entra tal cual`() {
        assertEquals(setOf("+51987654321"), ListaDeVetados.normalizar(listOf("+51987654321")))
    }

    @Test
    fun `un movil escrito de otra forma entra en forma canonica`() {
        assertEquals(setOf("+51987654321"), ListaDeVetados.normalizar(listOf("987 654 321")))
    }

    @Test
    fun `el mismo numero escrito dos veces entra una sola vez`() {
        assertEquals(
            setOf("+51987654321"),
            ListaDeVetados.normalizar(listOf("+51987654321", "987654321")),
        )
    }

    @Test
    fun `lo que no es un movil peruano no entra`() {
        assertEquals(
            emptySet(),
            ListaDeVetados.normalizar(listOf("BCP", "12345", "", "no es un numero")),
        )
    }

    /** Una lista vacia es valida: los vetos caducan y el servidor manda. */
    @Test
    fun `una lista vacia da una lista vacia`() {
        assertEquals(emptySet(), ListaDeVetados.normalizar(emptyList()))
    }
}
