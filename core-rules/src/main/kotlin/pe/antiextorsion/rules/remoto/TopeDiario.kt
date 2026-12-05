package pe.antiextorsion.rules.remoto

/**
 * En que queda el contador despues de pedir permiso para una consulta.
 *
 * @param permitida si la consulta puede salir.
 * @param dia el dia que hay que guardar.
 * @param consultas la cuenta que hay que guardar.
 */
public data class EstadoDelTope(
    val permitida: Boolean,
    val dia: Long,
    val consultas: Int,
)

/**
 * El tope de consultas por dia de este telefono (SPEC F2).
 *
 * **Que es y que no es.** Es la mitad del tope que se puede aplicar sin mandar
 * nada fuera del telefono: la app cuenta sus propias consultas y deja de
 * preguntar cuando llega al tope. No gasta credito, no gasta bateria y no
 * manda ningun identificador, asi que **no toca el criterio C11**.
 *
 * Lo que esta mitad NO puede hacer, y conviene decirlo sin rodeos: no para a
 * quien descompile el APK y llame al proxy por su cuenta, porque ese no pasa
 * por este contador. Para eso hace falta contar en el servidor, y contar en el
 * servidor obliga a distinguir dispositivos.
 *
 * La decision vive aqui, en una funcion pura, y no en la clase que guarda el
 * contador: el error que importa es el del cambio de dia y el del borde del
 * tope, y eso se prueba sin telefono.
 */
public object TopeDiario {

    /**
     * Pide permiso para una consulta.
     *
     * @param diaGuardado el dia del contador guardado, en dias desde la epoca.
     * @param consultasGuardadas la cuenta guardada para ese dia.
     * @param hoy el dia de hoy, en dias desde la epoca.
     * @param tope cuantas consultas se permiten por dia.
     */
    public fun pedir(
        diaGuardado: Long,
        consultasGuardadas: Int,
        hoy: Long,
        tope: Int,
    ): EstadoDelTope {
        require(tope > 0) { "el tope tiene que ser positivo" }

        // Cualquier dia distinto del guardado empieza de cero, incluido uno
        // anterior. Si el telefono tiene la fecha mal puesta y la corrigen
        // hacia atras, lo correcto es volver a contar, no quedarse bloqueado
        // hasta que el reloj alcance el dia guardado.
        val cuentaPrevia = if (diaGuardado == hoy) consultasGuardadas else 0
        val cuenta = cuentaPrevia + 1

        return EstadoDelTope(permitida = cuenta <= tope, dia = hoy, consultas = cuenta)
    }

    /**
     * El tope por telefono y dia.
     *
     * Un telefono recibe decenas de SMS al dia, no cientos, asi que 200 no
     * estorba al uso real. Es el mismo numero que aplica el servidor, y los dos
     * sitios tienen que decir lo mismo: si el de aqui fuera mas alto, la app
     * gastaria llamadas que el servidor va a rechazar.
     */
    public const val POR_DEFECTO: Int = 200
}
