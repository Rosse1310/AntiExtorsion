package pe.antiextorsion.rules.entrada

import pe.antiextorsion.rules.Remitente

/** Por que un mensaje entrante no se llego a clasificar. */
public enum class MotivoDeDescarte(public val explicacion: String) {
    /**
     * El remitente no tiene forma de numero de celular: seis digitos o menos,
     * o con letras (SPEC C9).
     *
     * De ahi vienen las claves de un solo uso de los bancos, y un remitente
     * asi no se puede vetear, porque no es un numero al que se le pueda
     * bloquear una llamada.
     */
    REMITENTE_NO_CLASIFICABLE("el remitente no es un numero de celular"),

    /** El SMS llego sin texto. No hay nada que clasificar (SPEC seccion 5). */
    SIN_TEXTO("el mensaje llego sin texto"),

    /** Ya se clasifico este mismo mensaje de este mismo numero (SPEC C14). */
    YA_VISTO("este mensaje ya se habia recibido"),
}

/** Que hacer con un mensaje entrante. */
public sealed interface DecisionDeEntrada {

    /** Mandarlo al clasificador remoto. */
    public data object Clasificar : DecisionDeEntrada

    /** No mandarlo, por [motivo]. */
    public data class Descartar(val motivo: MotivoDeDescarte) : DecisionDeEntrada
}

/**
 * Decide si un SMS entrante sale del telefono, antes de mirar su contenido.
 *
 * Es una funcion pura: recibe el remitente ya normalizado y dos respuestas que
 * solo el telefono puede dar, y devuelve la decision. Lo que toca el sistema
 * (rearmar el mensaje, consultar el historial) se queda en la app; lo que es
 * regla se queda aqui, donde se puede probar.
 *
 * **Ninguna de estas tres reglas clasifica.** Las tres miran datos (la forma
 * del remitente, si hay texto, si la huella ya estaba), nunca el significado
 * del texto. Esa es la respuesta a la objecion de que un filtro en el telefono
 * "no es confiable y puede dar falsos negativos": un filtro que no juzga el
 * contenido no puede equivocarse al juzgarlo.
 *
 * La exclusion por agenda se quito el 2026-11-28: daba por supuesto que un
 * contacto no puede extorsionar.
 *
 * El orden de los descartes es parte de la regla y esta fijado en las pruebas:
 * el remitente manda sobre todo lo demas. Importa porque si fuera al
 * contrario, un codigo corto repetido se omitiria por "ya visto" y el informe
 * diria que la regla de remitentes no hizo nada.
 */
public object FiltroDeEntrada {

    /**
     * @param remitente quien manda el mensaje, ya normalizado.
     * @param textoEnBlanco si el mensaje llego sin texto.
     * @param yaVisto si la huella de este mensaje ya estaba guardada.
     */
    public fun decidir(
        remitente: Remitente,
        textoEnBlanco: Boolean,
        yaVisto: Boolean,
    ): DecisionDeEntrada =
        when {
            !remitente.esClasificable ->
                DecisionDeEntrada.Descartar(MotivoDeDescarte.REMITENTE_NO_CLASIFICABLE)

            textoEnBlanco ->
                DecisionDeEntrada.Descartar(MotivoDeDescarte.SIN_TEXTO)

            yaVisto ->
                DecisionDeEntrada.Descartar(MotivoDeDescarte.YA_VISTO)

            else -> DecisionDeEntrada.Clasificar
        }
}
