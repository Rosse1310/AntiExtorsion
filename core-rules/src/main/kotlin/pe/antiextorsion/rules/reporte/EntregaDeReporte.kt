package pe.antiextorsion.rules.reporte

/**
 * Que hacer con un reporte de la cola despues de intentar enviarlo (SPEC F5,
 * casos borde de sin conexion y error del servidor).
 *
 * Esta aqui, y no en el cliente de Android, para que la decision se pruebe en
 * la JVM. El cliente solo hace la peticion y pasa el codigo.
 */
public enum class EntregaDeReporte {
    /** El servidor lo recibio. Sale de la cola. */
    ENTREGADO,

    /** No llego o el servidor fallo. Se queda en la cola para otra vuelta. */
    REINTENTAR,

    /** El servidor rechazo sus datos. Reintentarlo daria el mismo rechazo. */
    DESCARTAR,
    ;

    public companion object {
        private const val PETICION_INVALIDA = 400
        private val EXITO = 200..299

        /**
         * La decision segun el codigo HTTP, o `null` si no hubo respuesta.
         *
         * El servidor contesta 200 tambien a un duplicado y a un reporte que
         * paso el tope diario: los dos son definitivos, y reintentarlos no
         * cambiaria nada, asi que cuentan como entregados.
         */
        public fun segun(codigo: Int?): EntregaDeReporte =
            when (codigo) {
                null -> REINTENTAR
                in EXITO -> ENTREGADO
                PETICION_INVALIDA -> DESCARTAR
                else -> REINTENTAR
            }
    }
}
