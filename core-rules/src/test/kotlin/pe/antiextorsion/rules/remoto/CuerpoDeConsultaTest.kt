package pe.antiextorsion.rules.remoto

import pe.antiextorsion.rules.Remitente
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * Las pruebas del criterio C11: **que el cuerpo de la consulta no lleva el
 * numero del remitente ni el identificador del dispositivo.**
 *
 * El SPEC dice que C11 se verifica con "una prueba que inspecciona el JSON
 * construido", y esto es esa prueba. No comprueba que no se alerte: comprueba
 * lo que sale del telefono, byte a byte.
 */
class CuerpoDeConsultaTest {

    private val remitente = Remitente.desde("+51987654321")
    private val dispositivo = "7f3a9c21-4b8e-4d1a-9f52-61c0ab73e8d4"

    @Test
    fun `el cuerpo lleva el texto y nada mas`() {
        assertEquals("""{"texto":"paga hoy"}""", CuerpoDeConsulta.json("paga hoy"))
    }

    /**
     * Lo mas importante de este archivo. La firma de [CuerpoDeConsulta.json] ni
     * recibe el remitente ni el dispositivo, asi que esta prueba comprueba la
     * consecuencia: ni el numero ni el identificador pueden aparecer en el
     * cuerpo porque no hay forma de que lleguen hasta ahi.
     */
    @Test
    fun `el cuerpo no contiene el numero del remitente ni el identificador del dispositivo`() {
        val cuerpo = CuerpoDeConsulta.json("paga hoy o sabemos donde vives")

        assertFalse(cuerpo.contains(remitente.clave), "el cuerpo filtro el remitente: $cuerpo")
        assertFalse(cuerpo.contains("987654321"), "el cuerpo filtro el numero: $cuerpo")
        assertFalse(cuerpo.contains(dispositivo), "el cuerpo filtro el dispositivo: $cuerpo")
        assertFalse(cuerpo.contains("remitente"), "el cuerpo nombra al remitente: $cuerpo")
        assertFalse(cuerpo.contains("dispositivo"), "el cuerpo nombra al dispositivo: $cuerpo")
    }

    /** El cuerpo tiene exactamente una clave. Si alguien agrega otra, falla. */
    @Test
    fun `el cuerpo tiene una sola clave`() {
        val cuerpo = CuerpoDeConsulta.json("paga hoy")
        assertEquals(1, Regex("\"[a-z_]+\":").findAll(cuerpo).count(), "cuerpo: $cuerpo")
    }

    /**
     * Sin escapar, un mensaje con una comilla rompe el JSON, el proxy devuelve
     * 400 y ese mensaje nunca se clasifica. Seria un falso negativo causado por
     * el formato, y de los peores: silencioso.
     */
    @Test
    fun `las comillas y las barras del mensaje se escapan`() {
        assertEquals(
            """{"texto":"dice \"paga\" y una barra \\ aqui"}""",
            CuerpoDeConsulta.json("""dice "paga" y una barra \ aqui"""),
        )
    }

    @Test
    fun `los saltos de linea y las tabulaciones se escapan`() {
        assertEquals(
            """{"texto":"linea uno\nlinea dos\ty tab"}""",
            CuerpoDeConsulta.json("linea uno\nlinea dos\ty tab"),
        )
    }

    /** JSON no admite caracteres de control crudos, y un SMS puede traerlos. */
    @Test
    fun `los caracteres de control se escapan en forma unicode`() {
        assertEquals(
            """{"texto":"antes\u0007despues"}""",
            CuerpoDeConsulta.json("antes\u0007despues"),
        )
    }

    /** Las tildes y la eñe van crudas: son texto normal y JSON las admite. */
    @Test
    fun `las tildes y la enie no se tocan`() {
        assertEquals(
            """{"texto":"mañana pagarás"}""",
            CuerpoDeConsulta.json("mañana pagarás"),
        )
    }

    @Test
    fun `un texto vacio da un cuerpo valido`() {
        assertEquals("""{"texto":""}""", CuerpoDeConsulta.json(""))
    }
}
