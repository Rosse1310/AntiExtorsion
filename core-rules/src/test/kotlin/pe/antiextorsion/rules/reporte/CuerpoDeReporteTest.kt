package pe.antiextorsion.rules.reporte

import pe.antiextorsion.rules.Clasificador
import pe.antiextorsion.rules.DetectorSenales
import pe.antiextorsion.rules.Lexico
import pe.antiextorsion.rules.Remitente
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CuerpoDeReporteTest {

    private val clasificador = Clasificador(DetectorSenales(Lexico.porDefecto()))
    private val movil = Remitente.desde("+51987654321")
    private val dispositivo = "11111111-1111-1111-1111-111111111111"

    /**
     * El criterio C8 del SPEC: el texto de un SMS no sale del telefono salvo
     * que la persona pulse una correccion. Esta es la mitad que se puede
     * probar sin red: lo que se envia se arma aqui, y aqui no esta el texto.
     * La otra mitad es la prueba que inspecciona la peticion real, en T10.
     */
    @Test
    fun `el cuerpo del reporte no contiene ni una palabra del mensaje`() {
        val texto = "tienes hasta hoy, sabemos donde vives, paga 500 soles a este yape"
        val reporte = assertNotNull(
            Reporte.de(movil, texto, clasificador.clasificar(texto), dispositivo, umbral = 0.5),
        )
        val cuerpo = CuerpoDeReporte.json(reporte, dispositivo)

        texto.split(" ", ",").filter { it.length > 3 }.forEach { palabra ->
            assertFalse(
                cuerpo.contains(palabra, ignoreCase = true),
                "el cuerpo del reporte lleva \"$palabra\" del mensaje: $cuerpo",
            )
        }
    }

    @Test
    fun `el cuerpo lleva los cinco campos que espera el servidor`() {
        val texto = "sabemos donde vives, paga 500 soles hoy mismo y no avises"
        val reporte = assertNotNull(
            Reporte.de(movil, texto, clasificador.clasificar(texto), dispositivo, umbral = 0.5),
        )
        val cuerpo = CuerpoDeReporte.json(reporte, dispositivo)

        listOf("p_id", "p_numero", "p_clase", "p_confianza", "p_dispositivo").forEach { campo ->
            assertTrue(cuerpo.contains("\"$campo\""), "falta $campo en $cuerpo")
        }
    }

    @Test
    fun `las comillas y las barras se escapan`() {
        assertTrue(CuerpoDeReporte.escapar("di \"hola\"").contains("\\\""))
        assertTrue(CuerpoDeReporte.escapar("c:\\ruta").contains("\\\\"))
        assertTrue(CuerpoDeReporte.escapar("una\nlinea").contains("\\n"))
    }
}
