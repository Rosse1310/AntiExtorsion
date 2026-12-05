package pe.antiextorsion.rules.remoto

import pe.antiextorsion.rules.Clase
import pe.antiextorsion.rules.Remitente
import pe.antiextorsion.rules.entrada.MotivoDeDescarte
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Las pruebas del triaje: que sale del telefono y que no.
 *
 * Todas usan un clasificador falso que **cuenta cuantas veces se le llamo**.
 * Ese contador es lo que de verdad se esta probando: los criterios C9 y C14 del
 * SPEC no dicen "no alerta", dicen que el mensaje **nunca llega al
 * clasificador**. Comprobar solo el resultado dejaria pasar una version que
 * manda el texto fuera del telefono y luego descarta la respuesta.
 */
class AnalizadorDeMensajeTest {

    private val movil = Remitente.desde("+51987654321")
    private val codigoCorto = Remitente.desde("12345")
    private val alfanumerico = Remitente.desde("BCP")
    private val internacional = Remitente.desde("+34600112233")

    private class ClasificadorFalso(
        private val respuesta: RespuestaRemota = RespuestaRemota.Exito(
            Veredicto(Clase.EXTORSION, confianza = 0.9, motivo = "amenaza con un plazo"),
        ),
    ) : ClasificadorRemoto {
        var llamadas: Int = 0
            private set

        var ultimoTexto: String? = null
            private set

        override fun clasificar(texto: String): RespuestaRemota {
            llamadas++
            ultimoTexto = texto
            return respuesta
        }
    }

    private class ClasificadorQueExplota : ClasificadorRemoto {
        var llamadas: Int = 0
            private set

        override fun clasificar(texto: String): RespuestaRemota {
            llamadas++
            error("la implementacion tiene un error que no se previo")
        }
    }

    @Test
    fun `un mensaje de un movil se manda al clasificador`() {
        val falso = ClasificadorFalso()

        val resultado = AnalizadorDeMensaje(falso).analizar(movil, "paga hoy", yaVisto = false)

        assertEquals(1, falso.llamadas)
        assertEquals("paga hoy", falso.ultimoTexto)
        assertEquals(
            ResultadoDelAnalisis.Clasificado(
                Veredicto(Clase.EXTORSION, confianza = 0.9, motivo = "amenaza con un plazo"),
            ),
            resultado,
        )
    }

    /**
     * C9. De los codigos cortos vienen las claves de un solo uso de los bancos,
     * y un codigo corto no se puede vetear porque no es un numero al que se le
     * pueda bloquear una llamada. Asi que no sale del telefono.
     */
    @Test
    fun `un codigo corto nunca llega al clasificador`() {
        val falso = ClasificadorFalso()

        val resultado = AnalizadorDeMensaje(falso)
            .analizar(codigoCorto, "tu codigo es 483921", yaVisto = false)

        assertEquals(0, falso.llamadas)
        assertEquals(
            ResultadoDelAnalisis.Omitido(MotivoDeDescarte.REMITENTE_NO_CLASIFICABLE),
            resultado,
        )
    }

    /** C9. Un remitente con letras, como "BCP", tampoco: misma razon. */
    @Test
    fun `un remitente alfanumerico nunca llega al clasificador`() {
        val falso = ClasificadorFalso()

        val resultado = AnalizadorDeMensaje(falso)
            .analizar(alfanumerico, "su clave temporal es 11223", yaVisto = false)

        assertEquals(0, falso.llamadas)
        assertEquals(
            ResultadoDelAnalisis.Omitido(MotivoDeDescarte.REMITENTE_NO_CLASIFICABLE),
            resultado,
        )
    }

    /**
     * La regla se escribio estrecha a proposito: excluye los remitentes cortos y
     * los alfanumericos, no "todo lo que no sea un movil peruano". De un numero
     * internacional o de un fijo si puede venir una extorsion, y escribirla
     * ancha habria tirado esos casos en silencio.
     */
    @Test
    fun `un numero internacional si llega al clasificador`() {
        val falso = ClasificadorFalso()

        AnalizadorDeMensaje(falso).analizar(internacional, "paga hoy", yaVisto = false)

        assertEquals(1, falso.llamadas)
    }

    /** C14. Un repetido exacto ya se clasifico: mandarlo otra vez solo cuesta. */
    @Test
    fun `un mensaje ya visto nunca llega al clasificador`() {
        val falso = ClasificadorFalso()

        val resultado = AnalizadorDeMensaje(falso).analizar(movil, "paga hoy", yaVisto = true)

        assertEquals(0, falso.llamadas)
        assertEquals(ResultadoDelAnalisis.Omitido(MotivoDeDescarte.YA_VISTO), resultado)
    }

    /**
     * El cambio del 2026-11-28, pedido por el usuario: la exclusion por agenda
     * desaparece. Daba por supuesto que un contacto no puede extorsionar, y un
     * numero guardado despues de un primer contacto si puede. El analizador ni
     * recibe esa informacion, que es la unica forma de garantizar que no la use.
     */
    @Test
    fun `el analizador no recibe si el numero esta en la agenda`() {
        val falso = ClasificadorFalso()

        AnalizadorDeMensaje(falso).analizar(movil, "paga hoy", yaVisto = false)

        assertEquals(1, falso.llamadas)
    }

    /**
     * El orden del triaje es parte de la regla: el remitente manda sobre el
     * historial. Importa porque si fuera al contrario, un codigo corto repetido
     * se omitiria por "ya visto" y el informe diria que la regla de remitentes
     * no hizo nada.
     */
    @Test
    fun `el remitente manda sobre el historial`() {
        val falso = ClasificadorFalso()

        val resultado = AnalizadorDeMensaje(falso)
            .analizar(codigoCorto, "tu codigo es 483921", yaVisto = true)

        assertEquals(0, falso.llamadas)
        assertEquals(
            ResultadoDelAnalisis.Omitido(MotivoDeDescarte.REMITENTE_NO_CLASIFICABLE),
            resultado,
        )
    }

    /**
     * Lo mas importante de este archivo. Un fallo del clasificador **no** es
     * `OTRO`: dar por normal un mensaje que no se pudo clasificar seria el peor
     * fallo posible de esta app, porque el usuario no se enteraria de nada.
     */
    @Test
    fun `un fallo del clasificador no se convierte en OTRO`() {
        val falso = ClasificadorFalso(RespuestaRemota.Fallo(MotivoDeFallo.SIN_RED))

        val resultado = AnalizadorDeMensaje(falso).analizar(movil, "paga hoy", yaVisto = false)

        assertEquals(ResultadoDelAnalisis.PendienteDeReintento(MotivoDeFallo.SIN_RED), resultado)
    }

    /**
     * Una implementacion del clasificador que lanza una excepcion no puede
     * tumbar la app: el receptor de SMS corre en un BroadcastReceiver, donde una
     * excepcion sin atrapar mata el proceso.
     */
    @Test
    fun `una excepcion del clasificador se convierte en reintento y no se propaga`() {
        val falso = ClasificadorQueExplota()

        val resultado = AnalizadorDeMensaje(falso).analizar(movil, "paga hoy", yaVisto = false)

        assertEquals(1, falso.llamadas)
        assertEquals(
            ResultadoDelAnalisis.PendienteDeReintento(MotivoDeFallo.ERROR_INESPERADO),
            resultado,
        )
    }

    /**
     * Un mensaje vacio no se manda: no hay nada que clasificar y gastaria una
     * llamada a la API. El SPEC seccion 5 dice que un SMS vacio es `OTRO` sin
     * alerta, y eso es lo que se devuelve sin salir del telefono.
     */
    @Test
    fun `un texto en blanco nunca llega al clasificador`() {
        val falso = ClasificadorFalso()

        val resultado = AnalizadorDeMensaje(falso).analizar(movil, "   ", yaVisto = false)

        assertEquals(0, falso.llamadas)
        assertEquals(ResultadoDelAnalisis.Omitido(MotivoDeDescarte.SIN_TEXTO), resultado)
    }
}
