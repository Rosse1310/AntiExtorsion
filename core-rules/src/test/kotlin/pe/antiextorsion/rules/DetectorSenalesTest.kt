package pe.antiextorsion.rules

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Las siete senales del SPEC F2, cada una con un mensaje que la enciende y
 * uno parecido que no deberia encenderla. El segundo caso es el que importa:
 * es el que mide C2, los falsos positivos.
 */
class DetectorSenalesTest {
    private val detector = DetectorSenales(Lexico.porDefecto())

    private fun senales(texto: String): Set<Senal> =
        detector.detectar(NormalizadorTexto.normalizar(texto))

    @Test
    fun `AMENAZA se enciende con una amenaza explicita`() {
        assertTrue(Senal.AMENAZA in senales("Sabemos dónde vives y dónde estudia tu hija"))
        assertTrue(Senal.AMENAZA in senales("Si no pagas te vamos a matar"))
    }

    @Test
    fun `AMENAZA no se enciende por mencionar a la familia`() {
        assertFalse(Senal.AMENAZA in senales("Saludos a tu familia, nos vemos el domingo"))
    }

    @Test
    fun `PLAZO se enciende con un plazo corto`() {
        assertTrue(Senal.PLAZO in senales("Tienes 24 horas para responder"))
        assertTrue(Senal.PLAZO in senales("Paga hoy mismo"))
    }

    @Test
    fun `PLAZO no se enciende con una fecha cualquiera`() {
        assertFalse(Senal.PLAZO in senales("La reunión es el 24 de marzo"))
    }

    @Test
    fun `DINERO se enciende con un monto o un canal de pago`() {
        assertTrue(Senal.DINERO in senales("Deposita S/ 500"))
        assertTrue(Senal.DINERO in senales("Envíame 300 soles por Yape"))
        assertTrue(Senal.DINERO in senales("Paga en USDT a esta billetera"))
    }

    @Test
    fun `DINERO no se enciende con un numero suelto`() {
        assertFalse(Senal.DINERO in senales("Tu código de verificación es 500"))
    }

    @Test
    fun `SILENCIO se enciende con la orden de no avisar`() {
        assertTrue(Senal.SILENCIO in senales("No avises a la policía"))
        assertTrue(Senal.SILENCIO in senales("No le digas a nadie de esto"))
    }

    @Test
    fun `SUPLANTACION se enciende con el nombre de una entidad`() {
        assertTrue(Senal.SUPLANTACION in senales("BCP: su cuenta fue bloqueada"))
        assertTrue(Senal.SUPLANTACION in senales("Comunicado de la SUNAT"))
    }

    @Test
    fun `ENLACE se enciende con una direccion web`() {
        assertTrue(Senal.ENLACE in senales("Ingresa a http://bcp-seguro.xyz/validar"))
        assertTrue(Senal.ENLACE in senales("Valida en www.interbank-peru.click"))
    }

    @Test
    fun `ENLACE no se enciende con un texto sin direccion`() {
        assertFalse(Senal.ENLACE in senales("Visita nuestra agencia más cercana"))
    }

    @Test
    fun `PREMIO se enciende con un premio no solicitado`() {
        assertTrue(Senal.PREMIO in senales("¡Felicidades! Has sido seleccionado"))
        assertTrue(Senal.PREMIO in senales("Ganaste un sorteo de S/ 5000"))
    }

    @Test
    fun `un mensaje normal no enciende ninguna senal`() {
        assertEquals(emptySet(), senales("Hola, ¿nos vemos mañana en la biblioteca?"))
    }

    @Test
    fun `un mensaje vacio no enciende ninguna senal`() {
        assertEquals(emptySet(), senales(""))
    }

    @Test
    fun `un codigo de verificacion no enciende ninguna senal`() {
        // Es el falso positivo mas probable y mas molesto: todo el mundo
        // recibe estos mensajes varias veces al dia.
        assertEquals(
            emptySet(),
            senales("Tu codigo de verificacion es 847392. No lo compartas con nadie."),
        )
    }

    @Test
    fun `un mensaje de extorsion enciende varias senales a la vez`() {
        val s = senales(
            "Sabemos donde vives. Tienes 24 horas para depositar S/ 2000 por Yape " +
                "o le pasa algo a tu familia. No avises a la policia.",
        )
        assertTrue(Senal.AMENAZA in s)
        assertTrue(Senal.PLAZO in s)
        assertTrue(Senal.DINERO in s)
        assertTrue(Senal.SILENCIO in s)
    }
}
