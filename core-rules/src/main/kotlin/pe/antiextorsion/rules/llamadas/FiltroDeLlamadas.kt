package pe.antiextorsion.rules.llamadas

import pe.antiextorsion.rules.Remitente

/** Por que una llamada se silencio o paso. */
public enum class MotivoDeLaLlamada(public val explicacion: String) {
    /** Tres dispositivos distintos reportaron este numero (SPEC F6). */
    NUMERO_VETADO("el numero esta en la lista de vetados"),

    /** La persona tiene el numero guardado. Manda sobre todo lo demas. */
    ESTA_EN_LA_AGENDA("el numero esta en la agenda"),

    /** No esta en la copia local de la lista. */
    NO_ESTA_VETADO("el numero no esta en la lista de vetados"),

    /** No es un movil peruano normalizado, asi que no se puede vetar. */
    NO_SE_PUEDE_VETAR("el numero no es un movil que se pueda vetar"),
}

/** Que hacer con una llamada entrante. */
public sealed interface DecisionDeLlamada {

    public val motivo: MotivoDeLaLlamada

    /** Silenciarla, sin rechazarla: queda en el registro de llamadas. */
    public data class Silenciar(override val motivo: MotivoDeLaLlamada) : DecisionDeLlamada

    /** Dejarla sonar. */
    public data class Permitir(override val motivo: MotivoDeLaLlamada) : DecisionDeLlamada
}

/**
 * Decide si una llamada entrante se silencia (SPEC F8, criterio C7).
 *
 * Es una funcion pura, y decide con la copia local de la lista: el SPEC exige
 * que el bloqueo funcione sin conexion, horas o dias despues del reporte que
 * veto el numero.
 *
 * El orden de las reglas es la decision, y esta fijado en las pruebas. De las
 * doce combinaciones posibles, **solo una silencia**: un movil vetado que no
 * esta en la agenda. Hay una prueba que lo cuenta, para que nadie amplie el
 * silencio sin darse cuenta.
 */
public object FiltroDeLlamadas {

    /**
     * @param remitente quien llama, ya normalizado.
     * @param estaEnLaAgenda si el numero esta en los contactos del telefono.
     * @param estaVetado si el numero esta en la copia local de la lista.
     */
    public fun decidir(
        remitente: Remitente,
        estaEnLaAgenda: Boolean,
        estaVetado: Boolean,
    ): DecisionDeLlamada =
        when {
            estaEnLaAgenda -> DecisionDeLlamada.Permitir(MotivoDeLaLlamada.ESTA_EN_LA_AGENDA)
            !remitente.esReportable -> DecisionDeLlamada.Permitir(MotivoDeLaLlamada.NO_SE_PUEDE_VETAR)
            estaVetado -> DecisionDeLlamada.Silenciar(MotivoDeLaLlamada.NUMERO_VETADO)
            else -> DecisionDeLlamada.Permitir(MotivoDeLaLlamada.NO_ESTA_VETADO)
        }
}
