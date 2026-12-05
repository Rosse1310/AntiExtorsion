package pe.antiextorsion.rules.entrada

import pe.antiextorsion.rules.Remitente
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Las pruebas de la decision pura: que sale del telefono y que no.
 *
 * El triaje completo, con el clasificador de por medio, se prueba en
 * `AnalizadorDeMensajeTest`. Aqui solo esta la tabla de decision, incluido su
 * orden, que es parte de la regla.
 */
class FiltroDeEntradaTest {

    private val movil = Remitente.desde("+51987654321")
    private val codigoCorto = Remitente.desde("12345")
    private val alfanumerico = Remitente.desde("BCP")
    private val internacional = Remitente.desde("+34600112233")

    @Test
    fun `un mensaje de un movil se clasifica`() {
        assertEquals(
            DecisionDeEntrada.Clasificar,
            FiltroDeEntrada.decidir(movil, textoEnBlanco = false, yaVisto = false),
        )
    }

    @Test
    fun `un codigo corto no se clasifica`() {
        assertEquals(
            DecisionDeEntrada.Descartar(MotivoDeDescarte.REMITENTE_NO_CLASIFICABLE),
            FiltroDeEntrada.decidir(codigoCorto, textoEnBlanco = false, yaVisto = false),
        )
    }

    /**
     * Cambio del 2026-11-28: antes **si** se clasificaba, porque un remitente
     * con nombre de banco es justo la forma de una estafa por suplantacion. Se
     * dejo de clasificar porque de ahi vienen las claves de un solo uso del
     * banco, y mandarlas fuera del telefono es peor que la estafa que se deja
     * pasar. La prueba invertida queda como registro de que fue una decision,
     * no un descuido.
     */
    @Test
    fun `un remitente alfanumerico no se clasifica`() {
        assertEquals(
            DecisionDeEntrada.Descartar(MotivoDeDescarte.REMITENTE_NO_CLASIFICABLE),
            FiltroDeEntrada.decidir(alfanumerico, textoEnBlanco = false, yaVisto = false),
        )
    }

    /**
     * La regla es estrecha a proposito: excluye los remitentes cortos y los
     * alfanumericos, no "todo lo que no sea un movil peruano". De un numero
     * internacional o de un fijo si puede venir una extorsion.
     */
    @Test
    fun `un numero internacional si se clasifica`() {
        assertEquals(
            DecisionDeEntrada.Clasificar,
            FiltroDeEntrada.decidir(internacional, textoEnBlanco = false, yaVisto = false),
        )
    }

    @Test
    fun `un mensaje sin texto no se clasifica`() {
        assertEquals(
            DecisionDeEntrada.Descartar(MotivoDeDescarte.SIN_TEXTO),
            FiltroDeEntrada.decidir(movil, textoEnBlanco = true, yaVisto = false),
        )
    }

    @Test
    fun `un mensaje ya visto no se vuelve a clasificar`() {
        assertEquals(
            DecisionDeEntrada.Descartar(MotivoDeDescarte.YA_VISTO),
            FiltroDeEntrada.decidir(movil, textoEnBlanco = false, yaVisto = true),
        )
    }

    /**
     * El orden de los descartes esta fijado a proposito: lo mas barato y lo
     * mas seguro primero. Que un codigo corto venga repetido no cambia que no
     * se pueda clasificar, y si el orden fuera el contrario el diario diria
     * que la regla de remitentes no hizo nada.
     */
    @Test
    fun `el remitente manda sobre el texto y sobre el historial`() {
        assertEquals(
            DecisionDeEntrada.Descartar(MotivoDeDescarte.REMITENTE_NO_CLASIFICABLE),
            FiltroDeEntrada.decidir(codigoCorto, textoEnBlanco = true, yaVisto = true),
        )
    }

    @Test
    fun `el texto manda sobre el historial`() {
        assertEquals(
            DecisionDeEntrada.Descartar(MotivoDeDescarte.SIN_TEXTO),
            FiltroDeEntrada.decidir(movil, textoEnBlanco = true, yaVisto = true),
        )
    }

    /**
     * La exclusion por agenda se quito el 2026-11-28, y esta prueba es lo que
     * impide que vuelva sin que nadie lo note: si alguien agrega un motivo de
     * descarte por agenda, falla.
     */
    @Test
    fun `no hay ningun descarte por agenda`() {
        assertEquals(
            listOf("REMITENTE_NO_CLASIFICABLE", "SIN_TEXTO", "YA_VISTO"),
            MotivoDeDescarte.entries.map { it.name },
        )
    }

    @Test
    fun `cada motivo de descarte tiene una explicacion para el registro`() {
        MotivoDeDescarte.entries.forEach { motivo ->
            assertEquals(
                true,
                motivo.explicacion.isNotBlank(),
                "el motivo $motivo quedo sin explicacion",
            )
        }
    }
}
