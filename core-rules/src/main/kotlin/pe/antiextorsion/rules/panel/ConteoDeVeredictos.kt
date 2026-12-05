package pe.antiextorsion.rules.panel

import pe.antiextorsion.rules.Clase

/**
 * Cuantos mensajes ha clasificado el clasificador remoto en cada clase, desde
 * que se instalo la app. Es lo que muestra el panel de inicio.
 *
 * **Solo cuentas.** Ni textos, ni numeros, ni fechas por mensaje: un contador
 * no puede filtrar nada de nadie, y por eso no toca ningun criterio de
 * privacidad del SPEC.
 */
public data class ConteoDeVeredictos(
    val extorsion: Int = 0,
    val estafa: Int = 0,
    val otro: Int = 0,
) {
    init {
        require(extorsion >= 0 && estafa >= 0 && otro >= 0) {
            "una cuenta no puede ser negativa"
        }
    }

    /** Todos los mensajes clasificados. */
    val total: Int
        get() = extorsion + estafa + otro

    /** La cuenta de [clase]. */
    public fun de(clase: Clase): Int =
        when (clase) {
            Clase.EXTORSION -> extorsion
            Clase.ESTAFA -> estafa
            Clase.OTRO -> otro
        }

    /** El conteo con un veredicto mas de [clase]. */
    public fun sumar(clase: Clase): ConteoDeVeredictos =
        when (clase) {
            Clase.EXTORSION -> copy(extorsion = extorsion + 1)
            Clase.ESTAFA -> copy(estafa = estafa + 1)
            Clase.OTRO -> copy(otro = otro + 1)
        }

    /**
     * El porcentaje entero de [clase], o 0 si todavia no hay nada.
     *
     * Se reparte por restos mayores para que los tres sumen exactamente 100:
     * redondear cada uno por separado da 99 o 101, y una barra que no llena o
     * se pasa es un detalle que alguien nota en la demo.
     */
    public fun porcentaje(clase: Clase): Int {
        if (total == 0) return 0
        val exactos = Clase.entries.associateWith { de(it) * CIEN.toDouble() / total }
        val enteros = exactos.mapValues { it.value.toInt() }.toMutableMap()
        val faltan = CIEN - enteros.values.sum()
        Clase.entries
            .sortedByDescending { exactos.getValue(it) - enteros.getValue(it) }
            .take(faltan)
            .forEach { enteros[it] = enteros.getValue(it) + 1 }
        return enteros.getValue(clase)
    }

    private companion object {
        const val CIEN = 100
    }
}
