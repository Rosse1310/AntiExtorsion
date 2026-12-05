package pe.antiextorsion.rules.remoto

import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Envuelve un [ClasificadorRemoto] y le pone un tope de tiempo (criterio C3b
 * del SPEC).
 *
 * **Por que existe si el transporte ya tiene tiempos limite.** Porque los
 * tiempos limite de `HttpURLConnection` no cubren todo el camino: la
 * resolucion de nombres no los respeta, y una respuesta que llega a goteo
 * puede reiniciar el contador de lectura una y otra vez. El resultado seria
 * una consulta colgada dentro de un receptor de SMS, que es exactamente lo
 * que Android mata con un ANR. Esta clase garantiza el tope mirando el reloj
 * desde fuera, sea cual sea el transporte.
 *
 * Al expirar devuelve [MotivoDeFallo.TIEMPO_AGOTADO], **nunca**
 * [pe.antiextorsion.rules.Clase.OTRO]: quien llame tiene que volver a encolar
 * la consulta. Un mensaje que tardo no es un mensaje inofensivo.
 *
 * **Lo que esta clase no promete.** Que el trabajo de verdad se detenga.
 * `cancel(true)` interrumpe el hilo, y una lectura de socket bloqueada no
 * siempre atiende la interrupcion. Lo que si promete es devolver el control
 * dentro del tope. Si el hilo queda ocupado y entra otro mensaje, el segundo
 * espera detras y expira sin haber salido a la red: tambien se vuelve a
 * encolar, que es el comportamiento correcto, pero conviene saberlo al leer
 * un registro con dos tiempos agotados seguidos.
 *
 * @param hilos quien ejecuta la consulta. Se recibe en vez de crearse aqui
 *   porque crear un hilo por SMS es desperdicio y cerrarlo es responsabilidad
 *   de quien lo creo, no de esta clase.
 */
public class ClasificadorConLimiteDeTiempo(
    private val clasificador: ClasificadorRemoto,
    private val limiteMillis: Long,
    private val hilos: ExecutorService,
) : ClasificadorRemoto {

    init {
        require(limiteMillis > 0) { "el tope de tiempo tiene que ser positivo" }
    }

    override fun clasificar(texto: String): RespuestaRemota {
        val tarea: Future<RespuestaRemota> =
            hilos.submit(Callable { clasificador.clasificar(texto) })
        return esperar(tarea)
    }

    /**
     * Espera el resultado hasta el tope.
     *
     * Se atrapa [Exception] y no cada tipo por separado a proposito: lo que
     * venga de la red es imprevisible, y el mensaje de la excepcion puede
     * llevar dentro el texto del SMS, asi que no se registra ni se propaga.
     * La interrupcion se vuelve a marcar en el hilo, porque tragarsela deja a
     * quien nos llamo sin saber que lo estan cancelando.
     */
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private fun esperar(tarea: Future<RespuestaRemota>): RespuestaRemota =
        try {
            tarea.get(limiteMillis, TimeUnit.MILLISECONDS)
        } catch (expiro: TimeoutException) {
            tarea.cancel(true)
            RespuestaRemota.Fallo(MotivoDeFallo.TIEMPO_AGOTADO)
        } catch (interrumpido: InterruptedException) {
            tarea.cancel(true)
            Thread.currentThread().interrupt()
            RespuestaRemota.Fallo(MotivoDeFallo.TIEMPO_AGOTADO)
        } catch (fallo: Exception) {
            tarea.cancel(true)
            RespuestaRemota.Fallo(MotivoDeFallo.ERROR_INESPERADO)
        }
}
