package pe.antiextorsion.rules.evaluacion

import pe.antiextorsion.rules.Clase

/** Un mensaje que el clasificador fallo. */
public data class Error(
    val mensaje: MensajeEtiquetado,
    val obtenida: Clase,
)

/**
 * El resultado de medir el clasificador contra un conjunto etiquetado.
 *
 * Los umbrales son los del SPEC:
 *  - C1: recall >= 0,85 y precision >= 0,90 en EXTORSION y ESTAFA.
 *  - C2: <= 2 % de los mensajes OTRO clasificados como fraude.
 *
 * Una metrica que no se puede calcular devuelve `null` y no un numero bonito.
 * Si no hubo ninguna prediccion de ESTAFA, la precision de ESTAFA no es 1,0:
 * no existe, y decir 1,0 seria mentir en el informe.
 */
public class Informe(
    private val matriz: Map<Pair<Clase, Clase>, Int>,
    private val fallos: List<Error>,
) {
    /** Cuantos mensajes etiquetados [esperada] se clasificaron como [obtenida]. */
    public fun cuenta(esperada: Clase, obtenida: Clase): Int = matriz[esperada to obtenida] ?: 0

    /** Tamano de la muestra. Una metrica sin su n no significa nada. */
    public val total: Int get() = matriz.values.sum()

    /** Los mensajes mal clasificados, para poder ajustar el lexico. */
    public fun errores(): List<Error> = fallos

    /** Aciertos de [clase] sobre todo lo que se predijo como [clase]. */
    public fun precision(clase: Clase): Double? {
        val predichos = Clase.entries.sumOf { cuenta(it, clase) }
        return if (predichos == 0) null else cuenta(clase, clase).toDouble() / predichos
    }

    /** Aciertos de [clase] sobre todo lo que realmente era [clase]. */
    public fun recall(clase: Clase): Double? {
        val reales = Clase.entries.sumOf { cuenta(clase, it) }
        return if (reales == 0) null else cuenta(clase, clase).toDouble() / reales
    }

    /** Fraccion de mensajes OTRO clasificados como fraude (C2). */
    public fun tasaFalsosPositivos(): Double? {
        val otros = Clase.entries.sumOf { cuenta(Clase.OTRO, it) }
        if (otros == 0) return null
        val marcados = cuenta(Clase.OTRO, Clase.EXTORSION) + cuenta(Clase.OTRO, Clase.ESTAFA)
        return marcados.toDouble() / otros
    }

    /**
     * Los umbrales que no se cumplen, nombrando el criterio y el numero.
     * Lista vacia significa que la medicion pasa.
     */
    public fun incumplimientos(): List<String> {
        val fallas = mutableListOf<String>()

        FRAUDE.forEach { clase ->
            val p = precision(clase)
            val r = recall(clase)
            when {
                p == null -> fallas.add(
                    "C1: no hubo ninguna prediccion de $clase, la precision no es evaluable",
                )
                p < MIN_PRECISION -> fallas.add(
                    "C1: precision de $clase = ${porcentaje(p)}, exigido ${porcentaje(MIN_PRECISION)}",
                )
            }
            when {
                r == null -> fallas.add(
                    "C1: no hay ningun mensaje etiquetado $clase, el recall no es evaluable",
                )
                r < MIN_RECALL -> fallas.add(
                    "C1: recall de $clase = ${porcentaje(r)}, exigido ${porcentaje(MIN_RECALL)}",
                )
            }
        }

        val fp = tasaFalsosPositivos()
        when {
            fp == null -> fallas.add("C2: no hay ningun mensaje etiquetado OTRO, no es evaluable")
            fp > MAX_FALSOS_POSITIVOS -> fallas.add(
                "C2: falsos positivos = ${porcentaje(fp)}, " +
                    "maximo ${porcentaje(MAX_FALSOS_POSITIVOS)}",
            )
        }

        return fallas
    }

    /** El informe para leer en consola o pegar en el documento de entrega. */
    public fun comoTexto(): String = buildString {
        appendLine("Mensajes evaluados: $total")
        appendLine()
        appendLine("Matriz de confusion (filas: etiqueta real, columnas: clasificacion)")
        append("              ")
        Clase.entries.forEach { append(it.name.padStart(ANCHO)) }
        appendLine()
        Clase.entries.forEach { real ->
            append(real.name.padEnd(ANCHO_FILA))
            Clase.entries.forEach { obtenida ->
                append(cuenta(real, obtenida).toString().padStart(ANCHO))
            }
            appendLine()
        }
        appendLine()
        Clase.entries.forEach { clase ->
            appendLine(
                "${clase.name.padEnd(ANCHO_FILA)} precision ${texto(precision(clase))}" +
                    "   recall ${texto(recall(clase))}",
            )
        }
        appendLine()
        appendLine("Falsos positivos sobre OTRO (C2): ${texto(tasaFalsosPositivos())}")
        appendLine()
        val fallas = incumplimientos()
        if (fallas.isEmpty()) {
            appendLine("Umbrales del SPEC: SE CUMPLEN")
        } else {
            appendLine("Umbrales del SPEC: NO SE CUMPLEN")
            fallas.forEach { appendLine("  - $it") }
        }
    }

    private fun texto(valor: Double?): String =
        if (valor == null) "no evaluable" else porcentaje(valor)

    private fun porcentaje(valor: Double): String = "%.1f %%".format(valor * CIEN)

    private companion object {
        const val CIEN = 100.0
        const val MIN_PRECISION = 0.90
        const val MIN_RECALL = 0.85
        const val MAX_FALSOS_POSITIVOS = 0.02
        const val ANCHO = 12
        const val ANCHO_FILA = 14
        val FRAUDE = listOf(Clase.EXTORSION, Clase.ESTAFA)
    }
}
