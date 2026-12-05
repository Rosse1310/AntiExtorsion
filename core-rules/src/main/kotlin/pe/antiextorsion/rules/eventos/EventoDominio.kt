package pe.antiextorsion.rules.eventos

import pe.antiextorsion.rules.Clase
import pe.antiextorsion.rules.Clasificacion
import pe.antiextorsion.rules.Senal
import pe.antiextorsion.rules.remoto.Veredicto

/**
 * La cadena de hechos que va del SMS entrante a la llamada silenciada.
 *
 * Es la arquitectura que se eligio (ADR-10): el problema ya es orientado a
 * eventos, porque nadie abre la app, llega un SMS y eso dispara una cadena.
 * Nombrarla asi no agrega ceremonia, permite probar cada manejador con un
 * evento de entrada y un estado esperado de salida.
 *
 * Que un evento lleve o no el texto del mensaje es una decision de privacidad,
 * no de comodidad. Solo [SmsRecibido], que nunca sale del telefono, y
 * [CorreccionEnviada], que existe porque el usuario pulso una correccion,
 * pueden llevarlo. PrivacidadDeLosEventosTest lo vigila.
 */
public sealed interface EventoDominio {

    /** Llego un SMS. Lleva el texto porque hay que clasificarlo aqui mismo. */
    public data class SmsRecibido(
        val claveRemitente: String,
        val texto: String,
        val recibidoEnMillis: Long,
    ) : EventoDominio

    /**
     * El clasificador remoto devolvio un veredicto (SPEC F2, revisado el
     * 2026-11-28).
     *
     * Es el hecho que sustituye a [MensajeClasificado] en el camino normal.
     * [MensajeClasificado] no se borra: el motor de reglas sigue en el
     * proyecto como linea base de medicion (F2b, tarea T26), y los dos
     * hechos son distintos de verdad, porque uno trae señales y el otro una
     * razon en prosa.
     *
     * No lleva el texto, igual que [MensajeClasificado]. El [Veredicto] si
     * trae prosa escrita por el modelo, a la que `LectorDeVeredicto` le pone
     * un tope por si copiara parte del mensaje.
     */
    public data class MensajeAnalizado(
        val claveRemitente: String,
        val veredicto: Veredicto,
    ) : EventoDominio

    /** Se decidio la clase del mensaje con el motor de reglas (F2b). */
    public data class MensajeClasificado(
        val claveRemitente: String,
        val clasificacion: Clasificacion,
    ) : EventoDominio

    /** Se mostro la alerta al usuario (SPEC F3). */
    public data class AlertaEmitida(
        val claveRemitente: String,
        val clase: Clase,
        val senales: Set<Senal>,
    ) : EventoDominio

    /**
     * El reporte entro en la cola para salir al servidor (SPEC F5).
     *
     * Sin el texto, y eso es la mitad de lo que hace cumplir C8. La otra mitad
     * es la prueba que inspecciona el cuerpo de la peticion, en T10.
     */
    public data class ReporteEncolado(
        val claveRemitente: String,
        val clase: Clase,
        val confianza: Double,
        val idReporte: String,
    ) : EventoDominio

    /** El servidor acepto el reporte. [idReporte] es lo que da idempotencia. */
    public data class ReporteEntregado(val idReporte: String) : EventoDominio

    /** El servidor informa que un numero alcanzo el umbral de veto (SPEC F6). */
    public data class NumeroVetado(
        val claveRemitente: String,
        val dispositivosQueReportaron: Int,
    ) : EventoDominio

    /** Se actualizo la copia local de la lista vetada (SPEC F7). */
    public data class ListaSincronizada(val numeros: Int) : EventoDominio

    /** Paso una llamada por el filtro (SPEC F8). */
    public data class LlamadaFiltrada(
        val claveRemitente: String,
        val silenciada: Boolean,
    ) : EventoDominio

    /**
     * El usuario pulso una correccion (SPEC F4).
     *
     * Es el unico camino por el que el texto de un mensaje sale del telefono,
     * y existe solo porque hubo un gesto deliberado de la persona.
     */
    public data class CorreccionEnviada(
        val claveRemitente: String,
        val texto: String,
        val etiqueta: Clase,
    ) : EventoDominio
}
