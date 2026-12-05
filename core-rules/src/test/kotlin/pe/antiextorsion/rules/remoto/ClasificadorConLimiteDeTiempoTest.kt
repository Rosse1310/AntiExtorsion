package pe.antiextorsion.rules.remoto

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import pe.antiextorsion.rules.Clase
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Criterio C3b del SPEC: el tope de tiempo, con un clasificador falso lento. */
class ClasificadorConLimiteDeTiempoTest {

    private val hilos = Executors.newSingleThreadExecutor()

    @AfterEach
    fun cerrar() {
        hilos.shutdownNow()
    }

    @Test
    fun `un clasificador lento devuelve tiempo agotado`() {
        val lento = ClasificadorRemoto { _ ->
            Thread.sleep(LENTO_MILLIS)
            RespuestaRemota.Exito(Veredicto(Clase.EXTORSION, 0.9, "amenaza"))
        }

        val respuesta = ClasificadorConLimiteDeTiempo(lento, TOPE_MILLIS, hilos)
            .clasificar("paga hoy o te buscamos")

        val fallo = assertIs<RespuestaRemota.Fallo>(respuesta)
        assertEquals(MotivoDeFallo.TIEMPO_AGOTADO, fallo.motivo)
    }

    @Test
    fun `al expirar devuelve el control dentro del tope`() {
        val lento = ClasificadorRemoto { _ ->
            Thread.sleep(LENTO_MILLIS)
            RespuestaRemota.Exito(Veredicto(Clase.OTRO, 0.5, ""))
        }

        val inicio = System.nanoTime()
        ClasificadorConLimiteDeTiempo(lento, TOPE_MILLIS, hilos).clasificar("hola")
        val transcurrido = (System.nanoTime() - inicio) / NANOS_POR_MILLI

        // Holgura generosa: lo que se comprueba es que no espero los dos
        // segundos del falso, no el reloj de la maquina que corre el CI.
        assertTrue(
            transcurrido < LENTO_MILLIS,
            "espero $transcurrido ms, que no es menos que los $LENTO_MILLIS ms del falso",
        )
    }

    @Test
    fun `un clasificador rapido pasa su respuesta tal cual`() {
        val veredicto = Veredicto(Clase.ESTAFA, 0.8, "premio inexistente")
        val rapido = ClasificadorRemoto { RespuestaRemota.Exito(veredicto) }

        val respuesta = ClasificadorConLimiteDeTiempo(rapido, TOPE_MILLIS, hilos)
            .clasificar("ganaste un carro")

        assertEquals(RespuestaRemota.Exito(veredicto), respuesta)
    }

    @Test
    fun `un fallo del clasificador envuelto pasa tal cual`() {
        val sinRed = ClasificadorRemoto { RespuestaRemota.Fallo(MotivoDeFallo.SIN_RED) }

        val respuesta = ClasificadorConLimiteDeTiempo(sinRed, TOPE_MILLIS, hilos)
            .clasificar("hola")

        assertEquals(RespuestaRemota.Fallo(MotivoDeFallo.SIN_RED), respuesta)
    }

    @Test
    fun `una excepcion del clasificador envuelto no se propaga`() {
        val roto = ClasificadorRemoto { error("se cayo la conexion con 987654321 dentro") }

        val respuesta = ClasificadorConLimiteDeTiempo(roto, TOPE_MILLIS, hilos).clasificar("hola")

        val fallo = assertIs<RespuestaRemota.Fallo>(respuesta)
        assertEquals(MotivoDeFallo.ERROR_INESPERADO, fallo.motivo)
    }

    @Test
    fun `el texto llega entero al clasificador envuelto`() {
        var recibido: String? = null
        val espia = ClasificadorRemoto { texto ->
            recibido = texto
            RespuestaRemota.Fallo(MotivoDeFallo.SIN_RED)
        }

        ClasificadorConLimiteDeTiempo(espia, TOPE_MILLIS, hilos).clasificar("paga 500 soles")

        assertEquals("paga 500 soles", recibido)
    }

    @Test
    fun `un segundo mensaje tambien expira si el hilo sigue ocupado`() {
        val suelta = CountDownLatch(1)
        val colgado = ClasificadorRemoto { _ ->
            suelta.await(LENTO_MILLIS, TimeUnit.MILLISECONDS)
            RespuestaRemota.Fallo(MotivoDeFallo.SIN_RED)
        }
        val conTope = ClasificadorConLimiteDeTiempo(colgado, TOPE_MILLIS, hilos)

        val primera = conTope.clasificar("primero")
        val segunda = conTope.clasificar("segundo")

        assertEquals(RespuestaRemota.Fallo(MotivoDeFallo.TIEMPO_AGOTADO), primera)
        assertEquals(RespuestaRemota.Fallo(MotivoDeFallo.TIEMPO_AGOTADO), segunda)
        suelta.countDown()
    }

    @Test
    fun `un tope de cero o negativo es un error de programacion`() {
        val rapido = ClasificadorRemoto { RespuestaRemota.Fallo(MotivoDeFallo.SIN_RED) }

        assertFailsWith<IllegalArgumentException> {
            ClasificadorConLimiteDeTiempo(rapido, 0, hilos)
        }
        assertFailsWith<IllegalArgumentException> {
            ClasificadorConLimiteDeTiempo(rapido, -1, hilos)
        }
    }

    private companion object {
        const val TOPE_MILLIS = 120L
        const val LENTO_MILLIS = 2_000L
        const val NANOS_POR_MILLI = 1_000_000L
    }
}
