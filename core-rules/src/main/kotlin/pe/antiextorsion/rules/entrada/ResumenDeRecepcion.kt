package pe.antiextorsion.rules.entrada

/**
 * El texto que le dice a la persona si a la app le estan llegando los SMS.
 *
 * Existe porque la pantalla decia "deteccion automatica activa" cuando lo
 * unico que habia comprobado era que los permisos estuvieran concedidos. Eso
 * es una promesa que la app no puede cumplir: en un telefono real el sistema
 * puede estar sin entregarle un solo mensaje, y la pantalla seguiria diciendo
 * que todo va bien. Aqui se dice lo que se sabe, que es cuantas emisiones han
 * llegado de verdad y que se hizo con la ultima.
 *
 * Esta en `core-rules`, y no en la pantalla, para poder probarlo.
 */
public object ResumenDeRecepcion {

    /**
     * @param emisiones cuantas veces se ha despertado el receptor.
     * @param haceMillis cuanto hace del ultimo resultado, o `null` si no hay.
     * @param ultimo que se hizo con el ultimo mensaje, o `null` si no hay.
     */
    public fun texto(emisiones: Int, haceMillis: Long?, ultimo: String?): String =
        when {
            emisiones == 0 -> SIN_NADA
            ultimo == null || haceMillis == null -> "$emisiones sin terminar de procesar."
            else -> "$emisiones en total. El ultimo, ${hace(haceMillis)}: $ultimo"
        }

    /** Cuanto hace, en palabras. Redondea hacia abajo a proposito. */
    public fun hace(millis: Long): String {
        val segundos = millis / MILLIS_POR_SEGUNDO
        val minutos = segundos / SEGUNDOS_POR_MINUTO
        val horas = minutos / MINUTOS_POR_HORA
        val dias = horas / HORAS_POR_DIA
        return when {
            segundos < SEGUNDOS_POR_MINUTO -> "hace un momento"
            minutos < MINUTOS_POR_HORA -> "hace $minutos ${plural(minutos, "minuto")}"
            horas < HORAS_POR_DIA -> "hace $horas ${plural(horas, "hora")}"
            else -> "hace $dias ${plural(dias, "dia")}"
        }
    }

    private fun plural(cantidad: Long, singular: String): String =
        if (cantidad == 1L) singular else singular + "s"

    /** Lo que ve la persona cuando el receptor no se ha despertado nunca. */
    public const val SIN_NADA: String = "Ninguno todavia."

    private const val MILLIS_POR_SEGUNDO = 1_000L
    private const val SEGUNDOS_POR_MINUTO = 60L
    private const val MINUTOS_POR_HORA = 60L
    private const val HORAS_POR_DIA = 24L
}
