package pe.antiextorsion.rules.llamadas

import pe.antiextorsion.rules.Remitente
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FiltroDeLlamadasTest {

    private val movil = Remitente.desde("+51987654321")
    private val codigoCorto = Remitente.desde("12345")
    private val desconocido = Remitente.desde("+34600112233")

    @Test
    fun `una llamada de un numero vetado se silencia`() {
        assertEquals(
            DecisionDeLlamada.Silenciar(MotivoDeLaLlamada.NUMERO_VETADO),
            FiltroDeLlamadas.decidir(movil, estaEnLaAgenda = false, estaVetado = true),
        )
    }

    @Test
    fun `una llamada de un numero que no esta vetado pasa`() {
        assertEquals(
            DecisionDeLlamada.Permitir(MotivoDeLaLlamada.NO_ESTA_VETADO),
            FiltroDeLlamadas.decidir(movil, estaEnLaAgenda = false, estaVetado = false),
        )
    }

    /**
     * La regla que no se negocia, y es la del criterio C7: **la agenda manda
     * sobre la lista de vetados**. Si la persona tiene ese numero guardado,
     * la llamada pasa, aunque tres dispositivos lo hayan reportado.
     *
     * Hay dos razones y las dos pesan. Una es del SPEC: silenciar la llamada
     * de alguien que la persona conoce es peor que dejar pasar la de un
     * extorsionador, porque la persona no se entera de lo que perdio. La otra
     * es de Android: el filtro de llamadas no ve los numeros de la agenda, asi
     * que esta regla ademas describe lo que el sistema ya hace.
     */
    @Test
    fun `un numero vetado que esta en la agenda no se silencia`() {
        assertEquals(
            DecisionDeLlamada.Permitir(MotivoDeLaLlamada.ESTA_EN_LA_AGENDA),
            FiltroDeLlamadas.decidir(movil, estaEnLaAgenda = true, estaVetado = true),
        )
    }

    @Test
    fun `un numero de la agenda que no esta vetado tampoco se silencia`() {
        assertEquals(
            DecisionDeLlamada.Permitir(MotivoDeLaLlamada.ESTA_EN_LA_AGENDA),
            FiltroDeLlamadas.decidir(movil, estaEnLaAgenda = true, estaVetado = false),
        )
    }

    /**
     * Un codigo corto no se puede vetar, asi que tampoco se silencia. Si
     * apareciera marcado como vetado, el dato estaria mal y la llamada pasa:
     * ante un dato que no deberia existir, la app no silencia.
     */
    @Test
    fun `un codigo corto no se silencia ni marcado como vetado`() {
        assertEquals(
            DecisionDeLlamada.Permitir(MotivoDeLaLlamada.NO_SE_PUEDE_VETAR),
            FiltroDeLlamadas.decidir(codigoCorto, estaEnLaAgenda = false, estaVetado = true),
        )
    }

    @Test
    fun `un numero que no es un movil peruano no se silencia`() {
        assertEquals(
            DecisionDeLlamada.Permitir(MotivoDeLaLlamada.NO_SE_PUEDE_VETAR),
            FiltroDeLlamadas.decidir(desconocido, estaEnLaAgenda = false, estaVetado = true),
        )
    }

    @Test
    fun `solo se silencia en un caso de los doce posibles`() {
        val silenciadas = listOf(movil, codigoCorto, desconocido).flatMap { remitente ->
            listOf(true, false).flatMap { agenda ->
                listOf(true, false).map { vetado ->
                    FiltroDeLlamadas.decidir(remitente, agenda, vetado)
                }
            }
        }.count { it is DecisionDeLlamada.Silenciar }

        assertEquals(
            1,
            silenciadas,
            "de las 12 combinaciones solo una silencia: movil vetado y fuera de la agenda",
        )
    }

    @Test
    fun `cada motivo tiene una explicacion para el registro`() {
        MotivoDeLaLlamada.entries.forEach { motivo ->
            assertTrue(motivo.explicacion.isNotBlank(), "el motivo $motivo quedo sin explicacion")
        }
    }
}
