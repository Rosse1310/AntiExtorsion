package pe.antiextorsion.rules

/**
 * Decide que senales del SPEC F2 enciende un mensaje.
 *
 * Una senal se enciende si alguno de sus terminos aparece en el texto o alguno
 * de sus patrones coincide. No hay pesos ni umbrales aqui: esta clase solo
 * responde "que se ve en el mensaje". Decidir la clase a partir de eso es de
 * las reglas de decision, que son otra cosa y se prueban aparte.
 *
 * Recibe el texto **ya normalizado** por [NormalizadorTexto]. Pasarle el texto
 * crudo hace que casi nada coincida, porque el lexico esta en minusculas y sin
 * tildes.
 */
public class DetectorSenales(private val lexico: Lexico) {
    /** Las senales que enciende [textoNormalizado]. */
    public fun detectar(textoNormalizado: String): Set<Senal> =
        Senal.entries.filterTo(mutableSetOf()) { seEnciende(it, textoNormalizado) }

    private fun seEnciende(senal: Senal, texto: String): Boolean =
        lexico.terminos(senal).any { texto.contains(it) } ||
            lexico.patrones(senal).any { it.containsMatchIn(texto) }
}
