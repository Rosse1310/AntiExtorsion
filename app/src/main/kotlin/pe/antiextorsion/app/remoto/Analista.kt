// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: este archivo decide que texto sale del
// telefono y que se guarda mientras espera.
package pe.antiextorsion.app.remoto

import android.content.Context
import android.util.Log
import pe.antiextorsion.app.ManejadorDeAlerta
import pe.antiextorsion.app.ManejadorDeConteo
import pe.antiextorsion.app.ManejadorDeReporte
import pe.antiextorsion.app.almacen.AlmacenDeConsultas
import pe.antiextorsion.app.almacen.AlmacenDeVistos
import pe.antiextorsion.app.almacen.BaseDeDatos
import pe.antiextorsion.rules.Anonimizador
import pe.antiextorsion.rules.Explicacion
import pe.antiextorsion.rules.Remitente
import pe.antiextorsion.rules.entrada.HuellaDeMensaje
import pe.antiextorsion.rules.eventos.Despachador
import pe.antiextorsion.rules.eventos.EventoDominio
import pe.antiextorsion.rules.eventos.FalloAlDespachar
import pe.antiextorsion.rules.remoto.AnalizadorDeMensaje
import pe.antiextorsion.rules.remoto.ClasificadorConLimiteDeTiempo
import pe.antiextorsion.rules.remoto.MotivoDeFallo
import pe.antiextorsion.rules.remoto.RespuestaRemota
import pe.antiextorsion.rules.remoto.ResultadoDelAnalisis
import pe.antiextorsion.rules.remoto.Veredicto
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * El camino completo de un mensaje: anonimizar, preguntar al proxy, y alertar
 * o encolar (SPEC F2 y C13, tarea T24).
 *
 * Lo usan dos sitios y por eso existe: el receptor de SMS, con un mensaje nuevo,
 * y el trabajo de reintento, con lo que quedo en la cola. Si cada uno tuviera
 * su propia version, un cambio en una dejaria a la otra clasificando distinto.
 *
 * **Aqui no hay ninguna decision que se pueda probar.** Lo que decide vive en
 * `core-rules`: [AnalizadorDeMensaje] hace el triaje, [Anonimizador] tapa, y
 * `LectorDeVeredicto` valida. Esta clase solo cablea, y es lo unico que no se
 * puede probar desde este contenedor, que no tiene SDK de Android.
 *
 * Hay que cerrarlo con [cerrar] cuando se termina, porque tiene un hilo dentro.
 */
internal class Analista(private val contexto: Context) {

    private val hilos: ExecutorService = Executors.newSingleThreadExecutor()
    private val base = BaseDeDatos(contexto)
    private val vistos = AlmacenDeVistos(base)
    private val cola = AlmacenDeConsultas(base)

    /**
     * El clasificador que se usa, con el tope de 5 s de C3b por fuera.
     *
     * El tope se pone aqui y no dentro del cliente porque los tiempos limite de
     * `HttpURLConnection` no cubren la resolucion de nombres, y una consulta
     * colgada dentro de un receptor de SMS termina en un ANR.
     */
    /**
     * El clasificador que se usa, con dos envolturas y en este orden:
     *
     *  1. El tope de consultas del dia, lo primero: si esta gastado, no se abre
     *     socket, no se arranca hilo y no se espera nada (SPEC F2).
     *  2. El tope de 5 s de C3b, por fuera del cliente, porque los tiempos
     *     limite de `HttpURLConnection` no cubren la resolucion de nombres y una
     *     consulta colgada dentro de un receptor de SMS termina en un ANR.
     */
    private val clasificador = ClasificadorConTopeDiario(
        ClasificadorConLimiteDeTiempo(ClienteDeProxy(), TOPE_MILLIS, hilos),
        ContadorDeConsultas(contexto),
    )

    private val analizador = AnalizadorDeMensaje(clasificador)

    /** Suelta el hilo. Sin esto el proceso se queda vivo esperandolo. */
    internal fun cerrar() {
        hilos.shutdownNow()
    }

    /**
     * Analiza un mensaje recien recibido y devuelve, en una linea y **sin el
     * texto**, que se hizo con el.
     *
     * @param textoCrudo el texto ya rearmado de las partes, todavia sin anonimizar.
     */
    internal fun analizarNuevo(remitente: Remitente, textoCrudo: String, ahoraMillis: Long): String {
        if (!Ajustes.hayProxy) {
            return "mensaje sin analizar: el clasificador remoto no esta configurado"
        }

        val huella = HuellaDeMensaje.de(remitente, textoCrudo)

        // El anonimizador corre antes del triaje, asi que lo que se guarda en
        // la cola es ya lo que saldria a la red, y no el original.
        val texto = Anonimizador.anonimizar(textoCrudo)
        val resultado = analizador.analizar(
            remitente = remitente,
            texto = texto,
            yaVisto = vistos.contiene(huella),
        )

        if (resultado !is ResultadoDelAnalisis.Omitido) {
            // Se anota como visto en los dos casos que siguen, incluido el
            // pendiente: desde que entra en la cola, el mensaje ya tiene dueño,
            // y volver a procesarlo seria preguntar dos veces por lo mismo.
            vistos.registrar(huella, ahoraMillis)
        }

        return when (resultado) {
            is ResultadoDelAnalisis.Omitido ->
                "mensaje no analizado: ${resultado.motivo.explicacion}"

            is ResultadoDelAnalisis.Clasificado -> {
                publicar(remitente.clave, resultado.veredicto, huella)
                resumen(resultado.veredicto)
            }

            is ResultadoDelAnalisis.PendienteDeReintento -> {
                cola.encolar(huella, remitente.clave, texto, ahoraMillis)
                TrabajoDeReintento.programar(contexto)
                "en la cola: ${resultado.motivo.explicacion}"
            }
        }
    }

    /**
     * Vuelve a preguntar por lo que quedo en la cola.
     *
     * @return si quedan consultas pendientes, para que el trabajo se vuelva a
     *   programar en vez de darse por terminado.
     */
    internal fun reintentar(): Boolean {
        if (!Ajustes.hayProxy) {
            return false
        }

        cola.pendientes(POR_TANDA).forEach { consulta ->
            if (consulta.intentos >= AlmacenDeConsultas.MAXIMO_DE_INTENTOS) {
                // Rendirse es un falso negativo: el mensaje se queda sin
                // clasificar y la persona no se entera. Queda en el registro
                // del sistema, sin el texto, y nada mas. Que la pantalla lo
                // muestre es una decision pendiente, no un olvido.
                Log.w(ETIQUETA, "se abandona una consulta tras ${consulta.intentos} intentos")
                cola.resuelta(consulta.huella)
                return@forEach
            }
            when (val respuesta = preguntar(consulta.texto)) {
                is RespuestaRemota.Exito -> {
                    cola.resuelta(consulta.huella)
                    publicar(consulta.claveRemitente, respuesta.veredicto, consulta.huella)
                }

                // El tope del dia NO gasta intentos. No es un fallo que haya
                // que arreglar: se reinicia mañana y no hay nada que hacer
                // mientras tanto. Contarlo como intento haria que una tarde sin
                // cuota tirara mensajes que se podian clasificar al dia
                // siguiente.
                is RespuestaRemota.Fallo ->
                    if (respuesta.motivo != MotivoDeFallo.TOPE_ALCANZADO) {
                        cola.sumarIntento(consulta.huella)
                    }
            }
        }
        return cola.cuantas() > 0
    }

    /** Cuantas consultas estan esperando. Para la pantalla de estado. */
    internal fun pendientes(): Int = cola.cuantas()

    /**
     * Pregunta sin pasar por el triaje.
     *
     * El triaje ya se hizo cuando el mensaje entro en la cola, y repetirlo aqui
     * seria mirar `yaVisto`, que ahora es true porque lo puso el propio
     * receptor: el reintento se descartaria a si mismo para siempre.
     */
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private fun preguntar(texto: String): RespuestaRemota =
        try {
            clasificador.clasificar(texto)
        } catch (fallo: Exception) {
            RespuestaRemota.Fallo(MotivoDeFallo.ERROR_INESPERADO)
        }

    /** El veredicto en una linea, **sin el texto del mensaje**. */
    private fun resumen(veredicto: Veredicto): String =
        "clase=${veredicto.clase} " +
            "confianza=${Explicacion.confianzaEnPorcentaje(veredicto.confianza)}"

    /**
     * Publica el hecho de que hay veredicto, para que lo atiendan los
     * manejadores (ADR-10).
     *
     * El despachador se arma en cada mensaje y no una sola vez porque los
     * manejadores necesitan un `Context`, y guardar un `Context` en un campo
     * estatico lo mantiene vivo mas alla de su dueño.
     *
     * Un fallo de un manejador se registra y no se relanza: que la
     * notificacion falle no es motivo para que el telefono deje de analizar
     * los mensajes siguientes.
     */
    private fun publicar(claveRemitente: String, veredicto: Veredicto, huella: String) {
        val despachador = Despachador()
        despachador.registrar("alerta", ManejadorDeAlerta(contexto, huella.hashCode()))
        despachador.registrar("conteo", ManejadorDeConteo(contexto))
        // Despues de la alerta: la alerta local no espera al servidor (T10).
        despachador.registrar("reporte", ManejadorDeReporte(contexto, huella))

        try {
            despachador.publicar(EventoDominio.MensajeAnalizado(claveRemitente, veredicto))
        } catch (fallo: FalloAlDespachar) {
            Log.e(ETIQUETA, "fallo un manejador del veredicto", fallo)
        }
    }

    internal companion object {
        const val ETIQUETA = "Analista"

        /** El tope de C3b del SPEC, que subio de 300 ms a 5 s con la API. */
        const val TOPE_MILLIS = 5_000L

        /**
         * Cuantas consultas se reintentan por despertada. Pocas a proposito: el
         * trabajo corre con la red recien recuperada y se vuelve a programar si
         * quedan, asi que vaciar la cola de golpe solo sirve para gastar bateria
         * de una vez.
         */
        const val POR_TANDA = 10
    }
}
