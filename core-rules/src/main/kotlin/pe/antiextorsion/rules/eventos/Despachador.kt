package pe.antiextorsion.rules.eventos

/** Lo que hace algo con un evento. */
public fun interface Manejador {
    public fun manejar(evento: EventoDominio)
}

/** Un manejador que fallo, con su nombre, para poder decir quien fue. */
public data class FalloDeManejador(val manejador: String, val causa: Throwable)

/**
 * Uno o varios manejadores fallaron al atender un evento.
 *
 * Se lanza despues de haber corrido todos, no al primer fallo.
 */
public class FalloAlDespachar(
    public val evento: EventoDominio,
    public val fallos: List<FalloDeManejador>,
) : RuntimeException(
    "fallaron ${fallos.size} manejadores de ${evento::class.simpleName}: " +
        fallos.joinToString { "${it.manejador} (${it.causa.message})" },
)

/**
 * Entrega cada evento a los manejadores registrados. Cuarenta lineas, sin
 * broker: para cuatro dispositivos, Kafka cuesta dos dias y no compra nada
 * (ADR-10).
 *
 * Dos garantias, y las dos son decisiones:
 *
 *  1. **Los manejadores corren en el orden en que se registraron.** El SPEC
 *     exige que la alerta local no dependa del servidor, asi que el manejador
 *     que alerta se registra antes que el que reporta. Eso solo sirve si el
 *     orden es estable, y por eso hay una prueba.
 *
 *  2. **Un manejador que falla no detiene a los demas, pero su fallo no se
 *     traga.** Si el reporte al servidor falla, la alerta ya ocurrio y el
 *     filtrado de llamadas sigue. Pero silenciar la excepcion convertiria un
 *     error en una senal que nunca se detecta, asi que los fallos se acumulan
 *     y se lanzan juntos al final, con el nombre del culpable.
 *
 * No es seguro para uso concurrente: se registra todo al arrancar la app y
 * despues solo se publica.
 */
public class Despachador {
    private val manejadores = mutableListOf<Pair<String, Manejador>>()

    /** Registra un manejador. El [nombre] es lo que se dira si falla. */
    public fun registrar(nombre: String, manejador: Manejador) {
        manejadores.add(nombre to manejador)
    }

    /** Entrega [evento] a todos los manejadores, en orden de registro. */
    public fun publicar(evento: EventoDominio) {
        val fallos = mutableListOf<FalloDeManejador>()

        manejadores.forEach { (nombre, manejador) ->
            @Suppress("TooGenericExceptionCaught")
            try {
                manejador.manejar(evento)
            } catch (causa: RuntimeException) {
                fallos.add(FalloDeManejador(nombre, causa))
            }
        }

        if (fallos.isNotEmpty()) {
            throw FalloAlDespachar(evento, fallos)
        }
    }
}
