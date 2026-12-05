package pe.antiextorsion.rules.entrada

import pe.antiextorsion.rules.Remitente
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class HuellaDeMensajeTest {

    private val numero = Remitente.desde("+51987654321")
    private val otroNumero = Remitente.desde("+51912345678")

    @Test
    fun `el mismo mensaje del mismo numero da la misma huella`() {
        val texto = "tienes hasta hoy para pagar 500 soles"
        assertEquals(
            HuellaDeMensaje.de(numero, texto),
            HuellaDeMensaje.de(numero, texto),
        )
    }

    @Test
    fun `el mismo texto de otro numero da otra huella`() {
        val texto = "tienes hasta hoy para pagar 500 soles"
        assertNotEquals(
            HuellaDeMensaje.de(numero, texto),
            HuellaDeMensaje.de(otroNumero, texto),
        )
    }

    /**
     * La huella se calcula sobre el texto normalizado a proposito: el mismo
     * mensaje reenviado con tildes distintas o en mayusculas es el mismo
     * mensaje, y el SPEC pide no alertar dos veces por lo mismo.
     */
    @Test
    fun `las diferencias de tildes y mayusculas no cambian la huella`() {
        assertEquals(
            HuellaDeMensaje.de(numero, "TIENES HASTA HOY"),
            HuellaDeMensaje.de(numero, "tienes hásta hoy"),
        )
    }

    @Test
    fun `dos mensajes distintos dan huellas distintas`() {
        assertNotEquals(
            HuellaDeMensaje.de(numero, "tienes hasta hoy"),
            HuellaDeMensaje.de(numero, "tienes hasta manana"),
        )
    }

    /**
     * La huella se guarda en el telefono para no alertar dos veces. Si
     * llevara el texto dentro, guardarla seria guardar el mensaje.
     */
    @Test
    fun `la huella no contiene el texto ni el numero`() {
        val huella = HuellaDeMensaje.de(numero, "tienes hasta hoy para pagar 500 soles")
        assertFalse(huella.contains("hoy"), "la huella no puede llevar el texto: $huella")
        assertFalse(huella.contains("987654321"), "la huella no puede llevar el numero: $huella")
        assertTrue(huella.matches(Regex("[0-9a-f]{64}")), "se esperaba un resumen hexadecimal: $huella")
    }
}
