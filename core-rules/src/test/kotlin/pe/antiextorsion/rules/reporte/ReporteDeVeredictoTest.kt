package pe.antiextorsion.rules.reporte

import pe.antiextorsion.rules.Clase
import pe.antiextorsion.rules.Clasificacion
import pe.antiextorsion.rules.Remitente
import pe.antiextorsion.rules.Senal
import pe.antiextorsion.rules.entrada.HuellaDeMensaje
import pe.antiextorsion.rules.remoto.Veredicto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * T10, revisado el 2026-11-28: el reporte sale del veredicto del modelo, no de
 * la clasificacion de las reglas (PLAN, cambios de T10).
 */
class ReporteDeVeredictoTest {

    private val movil = Remitente.desde("+51987654321")
    private val alfanumerico = Remitente.desde("BCP")
    private val texto = "tienes hasta hoy, sabemos donde vives, paga 500 soles"
    private val huella = HuellaDeMensaje.de(movil, texto)

    private val esteDispositivo = "11111111-1111-1111-1111-111111111111"
    private val otroDispositivo = "22222222-2222-2222-2222-222222222222"

    private fun veredicto(clase: Clase, confianza: Double) = Veredicto(clase, confianza, "motivo")

    @Test
    fun `un veredicto OTRO no se reporta aunque el modelo este seguro`() {
        assertNull(Reporte.deVeredicto(movil, huella, veredicto(Clase.OTRO, 1.0), esteDispositivo))
    }

    @Test
    fun `por debajo del umbral no se reporta`() {
        assertNull(Reporte.deVeredicto(movil, huella, veredicto(Clase.ESTAFA, 0.89), esteDispositivo))
    }

    @Test
    fun `un remitente alfanumerico no se reporta`() {
        val suHuella = HuellaDeMensaje.de(alfanumerico, texto)
        assertNull(
            Reporte.deVeredicto(alfanumerico, suHuella, veredicto(Clase.EXTORSION, 1.0), esteDispositivo),
        )
    }

    @Test
    fun `una extorsion segura de un movil se reporta con su clase y confianza`() {
        val reporte = assertNotNull(
            Reporte.deVeredicto(movil, huella, veredicto(Clase.EXTORSION, 0.95), esteDispositivo),
        )
        assertEquals("+51987654321", reporte.numero)
        assertEquals(Clase.EXTORSION, reporte.clase)
        assertEquals(0.95, reporte.confianza)
    }

    /**
     * El identificador tiene que ser el mismo que daba el camino de las reglas
     * para el mismo mensaje: si cambiara, un reporte que ya salio por un camino
     * contaria dos veces al salir por el otro.
     */
    @Test
    fun `el identificador es el mismo que da el reporte de las reglas`() {
        val reglas = Clasificacion(Clase.EXTORSION, 1.0, setOf(Senal.AMENAZA))
        val porReglas = assertNotNull(Reporte.de(movil, texto, reglas, esteDispositivo))
        val porModelo = assertNotNull(
            Reporte.deVeredicto(movil, huella, veredicto(Clase.EXTORSION, 1.0), esteDispositivo),
        )
        assertEquals(porReglas.idReporte, porModelo.idReporte)
    }

    @Test
    fun `dos dispositivos con el mismo mensaje son dos votos`() {
        val aqui = assertNotNull(
            Reporte.deVeredicto(movil, huella, veredicto(Clase.ESTAFA, 1.0), esteDispositivo),
        )
        val alla = assertNotNull(
            Reporte.deVeredicto(movil, huella, veredicto(Clase.ESTAFA, 1.0), otroDispositivo),
        )
        assertNotEquals(aqui.idReporte, alla.idReporte)
    }
}
