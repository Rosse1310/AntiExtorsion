package pe.antiextorsion.app

import android.content.Context
import pe.antiextorsion.rules.Alerta
import pe.antiextorsion.rules.eventos.EventoDominio
import pe.antiextorsion.rules.eventos.Manejador

/**
 * Atiende el evento de que un mensaje quedo clasificado y, si toca, alerta
 * (SPEC F3).
 *
 * Es un manejador y no una llamada directa desde el receptor porque esa es la
 * arquitectura que se eligio (ADR-10). Con un solo manejador registrado puede
 * parecer ceremonia; no lo es, porque el siguiente es el que reporta al
 * servidor (T10), y el orden entre los dos es justo la garantia que importa:
 * la alerta local no depende de que el servidor responda.
 *
 * Ignora los demas eventos en silencio. Un manejador recibe todo lo que se
 * publica y elige lo suyo.
 */
internal class ManejadorDeAlerta(
    private val contexto: Context,
    private val identificador: Int,
) : Manejador {

    /**
     * Atiende los dos hechos que pueden terminar en una alerta.
     *
     * [EventoDominio.MensajeAnalizado] es el camino normal desde el
     * 2026-11-28: lo publica el clasificador remoto.
     * [EventoDominio.MensajeClasificado] es el del motor de reglas, que sigue
     * en el proyecto como linea base de medicion (F2b, tarea T26).
     *
     * Los dos se atienden aqui y no en dos manejadores porque lo que hacen con
     * la alerta es identico; lo que cambia es de donde sale el cuerpo, y eso ya
     * esta resuelto en [Alerta].
     */
    override fun manejar(evento: EventoDominio) {
        val alerta = when (evento) {
            is EventoDominio.MensajeAnalizado -> Alerta.de(evento.veredicto)
            is EventoDominio.MensajeClasificado -> Alerta.de(evento.clasificacion)
            else -> null
        }
        alerta?.let { Alertas(contexto).publicar(it, identificador) }
    }
}
