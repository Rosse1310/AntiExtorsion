package pe.antiextorsion.rules

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Las pruebas del anonimizador: que se tapa antes de que el texto salga del
 * telefono, y sobre todo **que no se tapa**.
 *
 * Las dos mitades importan por igual, y la segunda mas de lo que parece. Un
 * anonimizador demasiado ancho tapa el monto y el plazo, que son justo lo que
 * hay que clasificar, y la extorsion se vuelve invisible para el modelo. Por
 * eso aqui hay tantas pruebas de que un monto sigue siendo un monto.
 */
class AnonimizadorTest {

    // --- Lo que si se tapa ---

    @Test
    fun `un movil peruano se tapa`() {
        assertEquals(
            "llamame al [TELEFONO] ahora",
            Anonimizador.anonimizar("llamame al 987654321 ahora"),
        )
    }

    @Test
    fun `un movil con prefijo del pais se tapa completo`() {
        listOf("+51987654321", "+51 987654321", "51987654321", "0051987654321").forEach { numero ->
            assertEquals(
                "escribe a [TELEFONO]",
                Anonimizador.anonimizar("escribe a $numero"),
                "numero: $numero",
            )
        }
    }

    @Test
    fun `un movil escrito en grupos de tres se tapa`() {
        listOf("987 654 321", "987-654-321", "987.654.321").forEach { numero ->
            assertEquals(
                "al [TELEFONO]",
                Anonimizador.anonimizar("al $numero"),
                "numero: $numero",
            )
        }
    }

    /**
     * Un numero internacional tambien es un telefono, no una cuenta. Importa
     * la etiqueta: si saliera como `[CUENTA]`, el modelo leeria que piden
     * depositar en vez de que piden llamar, y eso cambia la clase.
     */
    @Test
    fun `un numero internacional se tapa como telefono y no como cuenta`() {
        assertEquals(
            "contactame a [TELEFONO]",
            Anonimizador.anonimizar("contactame a +34 600 112 233"),
        )
    }

    @Test
    fun `una cuenta bancaria se tapa`() {
        assertEquals(
            "deposita a la cuenta [CUENTA]",
            Anonimizador.anonimizar("deposita a la cuenta 19112233445566"),
        )
    }

    /** Un CCI son 20 digitos, y casi siempre vienen en grupos de cuatro. */
    @Test
    fun `una cuenta interbancaria en grupos de cuatro se tapa`() {
        assertEquals(
            "cci [CUENTA]",
            Anonimizador.anonimizar("cci 0021 0123 4567 8901 2345"),
        )
    }

    @Test
    fun `una tarjeta en grupos de cuatro se tapa`() {
        assertEquals(
            "tarjeta [CUENTA]",
            Anonimizador.anonimizar("tarjeta 4111 1111 1111 1111"),
        )
    }

    @Test
    fun `varios numeros en el mismo mensaje se tapan todos`() {
        assertEquals(
            "paga 500 soles a [CUENTA] o llama al [TELEFONO] en 24 horas",
            Anonimizador.anonimizar("paga 500 soles a 19112233445566 o llama al 987654321 en 24 horas"),
        )
    }

    // --- Lo que NO se tapa, que es la mitad que puede arruinar la deteccion ---

    /**
     * El monto es una señal de extorsion. Si se tapara, el modelo recibiria
     * "paga [CUENTA] soles" y perderia justo el dato que hace que el mensaje
     * sea una exigencia.
     */
    @Test
    fun `un monto no se tapa`() {
        listOf("500", "1500", "2,000", "1.500", "S/ 3000", "1.500.000").forEach { monto ->
            val texto = "paga $monto soles hoy"
            assertEquals(texto, Anonimizador.anonimizar(texto), "monto: $monto")
        }
    }

    @Test
    fun `un plazo no se tapa`() {
        listOf("24 horas", "2 dias", "las 6 pm", "48 h").forEach { plazo ->
            val texto = "tienes $plazo para responder"
            assertEquals(texto, Anonimizador.anonimizar(texto), "plazo: $plazo")
        }
    }

    @Test
    fun `una fecha no se tapa`() {
        val texto = "el 28/11/2026 vence el plazo"
        assertEquals(texto, Anonimizador.anonimizar(texto))
    }

    /**
     * Una clave de un solo uso de seis digitos no se tapa, y no hace falta:
     * esos mensajes vienen de remitentes cortos y alfanumericos, que nunca
     * salen del telefono (C9). Esta prueba fija que la garantia esta en el
     * triaje y no aqui, para que nadie la de por puesta en el sitio
     * equivocado.
     */
    @Test
    fun `un codigo de seis digitos no se tapa aqui`() {
        val texto = "tu codigo es 483921"
        assertEquals(texto, Anonimizador.anonimizar(texto))
    }

    @Test
    fun `una amenaza no se toca`() {
        val texto = "sabemos donde vive tu familia, si no pagas lo lamentaras"
        assertEquals(texto, Anonimizador.anonimizar(texto))
    }

    @Test
    fun `un texto sin numeros queda igual`() {
        val texto = "hola, nos vemos manana"
        assertEquals(texto, Anonimizador.anonimizar(texto))
    }

    @Test
    fun `un texto vacio no explota`() {
        assertEquals("", Anonimizador.anonimizar(""))
    }

    /**
     * Un movil pegado dentro de una cuenta larga no se parte en dos: la cuenta
     * se tapa completa. Si se partiera saldria "[TELEFONO]4321", que filtra
     * cuatro digitos de la cuenta.
     */
    @Test
    fun `un movil dentro de una cuenta larga no se parte`() {
        assertEquals(
            "cuenta [CUENTA]",
            Anonimizador.anonimizar("cuenta 1234987654321"),
        )
    }

    /**
     * Esta es la prueba que de verdad cubre C12: **despues de anonimizar no
     * queda ninguna secuencia de nueve digitos o mas**. Las otras pruebas
     * comprueban formatos que alguien penso; esta comprueba la propiedad,
     * aunque el formato no se haya anticipado.
     */
    @Test
    fun `no queda ninguna secuencia larga de digitos despues de anonimizar`() {
        val mensajes = listOf(
            "llama al 987654321",
            "cci 0021 0123 4567 8901 2345",
            "deposita en 19112233445566 hoy",
            "mi numero es +51 987 654 321",
            "cuenta 1234-5678-9012-3456",
        )
        mensajes.forEach { mensaje ->
            val resultado = Anonimizador.anonimizar(mensaje)
            val digitosSeguidos = Regex("\\d(?:[\\s.\\-]?\\d){8,}")
            assertEquals(
                null,
                digitosSeguidos.find(resultado)?.value,
                "quedo un numero largo sin tapar en: $resultado",
            )
        }
    }
}
