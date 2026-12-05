package pe.antiextorsion.rules.reporte

import pe.antiextorsion.rules.Clase
import pe.antiextorsion.rules.Clasificacion
import pe.antiextorsion.rules.Remitente
import pe.antiextorsion.rules.Senal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ReporteTest {

    private val movil = Remitente.desde("+51987654321")
    private val codigoCorto = Remitente.desde("12345")
    private val alfanumerico = Remitente.desde("BCP")

    private val esteDispositivo = "11111111-1111-1111-1111-111111111111"
    private val otroDispositivo = "22222222-2222-2222-2222-222222222222"

    private val texto = "tienes hasta hoy, sabemos donde vives, paga 500 soles"

    private fun extorsion(confianza: Double) = Clasificacion(
        clase = Clase.EXTORSION,
        confianza = confianza,
        senales = setOf(Senal.AMENAZA, Senal.DINERO, Senal.PLAZO, Senal.SILENCIO),
    )

    @Test
    fun `un mensaje normal no se reporta`() {
        val normal = Clasificacion(Clase.OTRO, 1.0, emptySet())
        assertNull(Reporte.de(movil, texto, normal, esteDispositivo))
    }

    @Test
    fun `por debajo del umbral no se reporta`() {
        assertNull(Reporte.de(movil, texto, extorsion(0.5), esteDispositivo))
    }

    @Test
    fun `justo en el umbral se reporta`() {
        assertNotNull(Reporte.de(movil, texto, extorsion(Reporte.UMBRAL_POR_DEFECTO), esteDispositivo))
    }

    /**
     * Un codigo corto no se reporta aunque su mensaje parezca fraude: no se
     * puede bloquear ni vetar un numero de servicio (SPEC seccion 5).
     */
    @Test
    fun `un codigo corto no se reporta`() {
        assertNull(Reporte.de(codigoCorto, texto, extorsion(1.0), esteDispositivo))
    }

    @Test
    fun `un remitente alfanumerico no se reporta`() {
        assertNull(Reporte.de(alfanumerico, texto, extorsion(1.0), esteDispositivo))
    }

    @Test
    fun `el reporte lleva el numero en forma canonica`() {
        val reporte = assertNotNull(Reporte.de(movil, texto, extorsion(1.0), esteDispositivo))
        assertEquals("+51987654321", reporte.numero)
    }

    /**
     * Idempotencia: el mismo mensaje del mismo telefono da el mismo
     * identificador, asi que un reintento no cuenta dos veces. El servidor
     * descarta por identificador repetido.
     */
    @Test
    fun `el mismo mensaje desde el mismo dispositivo da el mismo identificador`() {
        val primero = assertNotNull(Reporte.de(movil, texto, extorsion(1.0), esteDispositivo))
        val segundo = assertNotNull(Reporte.de(movil, texto, extorsion(1.0), esteDispositivo))
        assertEquals(primero.idReporte, segundo.idReporte)
    }

    /**
     * La otra cara, y es la que importa para el veto: dos telefonos distintos
     * que reciben el mismo mensaje tienen que producir identificadores
     * distintos. Si no, el servidor descartaria el segundo como duplicado y
     * un numero nunca juntaria los 3 votos que exige C6.
     */
    @Test
    fun `el mismo mensaje desde dos dispositivos da identificadores distintos`() {
        val aqui = assertNotNull(Reporte.de(movil, texto, extorsion(1.0), esteDispositivo))
        val alla = assertNotNull(Reporte.de(movil, texto, extorsion(1.0), otroDispositivo))
        assertNotEquals(
            aqui.idReporte,
            alla.idReporte,
            "dos dispositivos con el mismo mensaje son dos votos, no uno",
        )
    }

    @Test
    fun `dos mensajes distintos dan identificadores distintos`() {
        val uno = assertNotNull(Reporte.de(movil, texto, extorsion(1.0), esteDispositivo))
        val otro = assertNotNull(
            Reporte.de(movil, "paga 800 soles hoy mismo o te buscamos", extorsion(1.0), esteDispositivo),
        )
        assertNotEquals(uno.idReporte, otro.idReporte)
    }

    @Test
    fun `el identificador tiene forma de uuid`() {
        val reporte = assertNotNull(Reporte.de(movil, texto, extorsion(1.0), esteDispositivo))
        assertEquals(
            true,
            reporte.idReporte.matches(Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")),
            "el servidor lo recibe como uuid: ${reporte.idReporte}",
        )
    }
}
