package pe.antiextorsion.rules.reporte

import pe.antiextorsion.rules.Clase
import pe.antiextorsion.rules.Clasificador
import pe.antiextorsion.rules.DetectorSenales
import pe.antiextorsion.rules.Lexico
import pe.antiextorsion.rules.Remitente
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Lo que cuesta el umbral de 0,90 del SPEC F5, con un mensaje y no con
 * aritmetica.
 *
 * Esta clase existe para que la decision no se pueda olvidar: si alguien baja
 * el umbral, estas pruebas se caen y hay que venir a cambiarlas a mano, con
 * lo que la decision queda escrita donde se toma.
 */
class UmbralDeReporteTest {

    private val clasificador = Clasificador(DetectorSenales(Lexico.porDefecto()))
    private val movil = Remitente.desde("+51987654321")
    private val dispositivo = "11111111-1111-1111-1111-111111111111"

    /** Amenaza, plazo, monto y canal de pago. Falta la orden de no avisar. */
    private val extorsionDeManual =
        "tienes hasta hoy, sabemos donde vives, paga 500 soles a este yape"

    @Test
    fun `el mensaje se clasifica como extorsion sin ninguna duda`() {
        val clasificacion = clasificador.clasificar(extorsionDeManual)
        assertEquals(Clase.EXTORSION, clasificacion.clase)
        assertEquals(0.75, clasificacion.confianza, "tres de las cuatro senales de la clase")
    }

    /**
     * Y aun asi, con el umbral del SPEC, este mensaje **no se reporta**. Le
     * falta una sola senal de cuatro: la orden de no avisar a nadie.
     *
     * Es la consecuencia de 0,90 dicha con un ejemplo: para llegar al umbral
     * hace falta que se enciendan TODAS las senales de la clase. Un numero
     * que extorsiona sin decir "no avises" no juntaria nunca los 3 votos que
     * exige C6, y el veto no se podria demostrar.
     */
    @Test
    fun `con el umbral del SPEC una extorsion de manual no se reporta`() {
        val clasificacion = clasificador.clasificar(extorsionDeManual)
        assertFalse(
            Reporte.seDebeReportar(movil, clasificacion, Reporte.UMBRAL_POR_DEFECTO),
            "con 0,90 esta extorsion no llega al servidor",
        )
        assertEquals(
            null,
            Reporte.de(movil, extorsionDeManual, clasificacion, dispositivo),
        )
    }

    /** Con 0,70, el umbral propuesto, el mismo mensaje si se reporta. */
    @Test
    fun `con el umbral propuesto la misma extorsion si se reporta`() {
        val clasificacion = clasificador.clasificar(extorsionDeManual)
        assertTrue(Reporte.seDebeReportar(movil, clasificacion, UMBRAL_PROPUESTO))
    }

    private companion object {
        const val UMBRAL_PROPUESTO = 0.70
    }
}
