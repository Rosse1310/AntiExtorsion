package pe.antiextorsion.rules.panel

/**
 * En que punto esta la deteccion automatica, para el indicador de color del
 * panel de inicio.
 *
 * Son cuatro y no dos a proposito. La pantalla de este proyecto ya dijo una
 * vez "Deteccion automatica activa" cuando solo se habian comprobado los
 * permisos, y eso hizo creer que la recepcion de SMS funcionaba cuando no.
 * Aqui [ACTIVA] solo se alcanza con un SMS que llego Y se termino de procesar.
 */
public enum class EstadoDeDeteccion {
    /** Faltan permisos: el sistema no le entrega ningun SMS a la app. */
    SIN_PERMISOS,

    /** Permisos listos, pero todavia no ha llegado ningun SMS. */
    ESPERANDO_SMS,

    /** Llegaron SMS, pero ninguno termino de procesarse: algo falla. */
    A_MEDIAS,

    /** Llego al menos un SMS y la app lo proceso. */
    ACTIVA,
    ;

    public companion object {
        /** El estado a partir de lo que la app puede comprobar. */
        public fun de(permisos: Boolean, emisiones: Int, hayResultado: Boolean): EstadoDeDeteccion =
            when {
                !permisos -> SIN_PERMISOS
                emisiones == 0 -> ESPERANDO_SMS
                !hayResultado -> A_MEDIAS
                else -> ACTIVA
            }
    }
}
