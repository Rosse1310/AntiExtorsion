package pe.antiextorsion.rules.remoto

import pe.antiextorsion.rules.Clase

/**
 * Convierte lo que contesto el servicio en un [Veredicto], o en el fallo que
 * corresponda.
 *
 * Recibe los tres campos ya extraidos, no un JSON, y eso es a proposito: el
 * formato exacto de la respuesta del proxy **no esta verificado** todavia (el
 * proxy es T23 y esta bloqueado). Validar aqui lo que si se sabe (que la clase
 * es una de las tres del SPEC y que la confianza es una probabilidad) deja la
 * regla probada en la JVM sin inventar nombres de campos.
 *
 * Que no valida, y por que: un [motivo] vacio **no** es un fallo. Si el modelo
 * acerto la clase pero no explico, tirar el veredicto convertiria una
 * extorsion detectada en un reintento. La pantalla se queda sin razon que
 * mostrar, y tiene que decir eso, no inventarla.
 *
 * El [motivo] si se recorta, y el motivo del recorte es de privacidad: esa
 * prosa la escribio el modelo y termina en una notificacion, que se ve en la
 * pantalla de bloqueo. Al proxy se le dice que no copie el texto del SMS en el
 * motivo, pero un modelo no obedece siempre, asi que aqui se le pone un tope
 * duro. El tope limita el daño; no lo evita. Un motivo recortado se nota
 * porque termina en puntos suspensivos.
 */
public object LectorDeVeredicto {

    private val RANGO_DE_CONFIANZA = 0.0..1.0

    /**
     * Cuanto motivo se acepta. Una frase corta en español cabe de sobra; un
     * parrafo con el SMS dentro, no.
     */
    private const val TOPE_DEL_MOTIVO = 160

    /**
     * @param clase el nombre de la clase tal como vino, sin importar mayusculas.
     * @param confianza la confianza tal como vino.
     * @param motivo la razon en prosa, o null si no vino ninguna.
     */
    public fun leer(clase: String?, confianza: Double?, motivo: String?): RespuestaRemota {
        val claseLeida = claseDe(clase)
        val confianzaLeida = probabilidadDe(confianza)
        return when {
            claseLeida == null -> RespuestaRemota.Fallo(MotivoDeFallo.CLASE_DESCONOCIDA)
            confianzaLeida == null -> RespuestaRemota.Fallo(MotivoDeFallo.CONFIANZA_FUERA_DE_RANGO)
            else -> RespuestaRemota.Exito(
                Veredicto(claseLeida, confianzaLeida, recortar(motivo)),
            )
        }
    }

    /**
     * Un modelo contesta lo que quiere, no lo que se le pidio, asi que se
     * aceptan mayusculas y espacios de sobra. Lo que no se afloja es el
     * conjunto: sigue siendo exactamente el de [Clase].
     */
    private fun claseDe(nombre: String?): Clase? =
        Clase.entries.firstOrNull { it.name.equals(nombre?.trim(), ignoreCase = true) }

    /**
     * Fuera de 0 a 1 devuelve null, no el borde mas cercano: una confianza de
     * 1,4 significa que la respuesta no es lo que se cree, y recortarla
     * esconderia el problema detras de un numero plausible.
     *
     * `NaN` queda fuera sin comprobarlo aparte, porque un rango de decimales
     * compara con `<=` y `NaN` no cumple ninguna comparacion. Lo fija una
     * prueba, para que no dependa de recordar este detalle.
     */
    private fun probabilidadDe(valor: Double?): Double? =
        valor?.takeIf { it in RANGO_DE_CONFIANZA }

    /** El motivo sin espacios de sobra y con el tope de [TOPE_DEL_MOTIVO]. */
    private fun recortar(motivo: String?): String {
        val limpio = motivo?.trim().orEmpty()
        return if (limpio.length <= TOPE_DEL_MOTIVO) {
            limpio
        } else {
            limpio.take(TOPE_DEL_MOTIVO).trimEnd() + "..."
        }
    }
}
