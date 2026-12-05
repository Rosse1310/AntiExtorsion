package pe.antiextorsion.rules

import java.text.Normalizer

/**
 * Lleva el texto de un SMS a la forma sobre la que puntuan las reglas
 * (SPEC F2: minusculas, sin tildes, sin caracteres repetidos).
 *
 * El orden de los pasos importa y es este:
 *
 *  1. Descomponer y quitar las marcas diacriticas, de modo que "pagaras" y
 *     "pagarás" sean la misma palabra y "niño" quede como "nino".
 *  2. Quitar lo que no sea ASCII. Asi caen los emojis, que no aportan senal,
 *     y de paso un SMS de solo emojis queda vacio, que es lo que lo lleva a
 *     OTRO sin necesidad de una regla aparte (SPEC seccion 5).
 *  3. Minusculas.
 *  4. Colapsar las repeticiones de tres o mas caracteres iguales, porque
 *     "URGENTEEEE" y "urgente" son la misma palabra para el clasificador.
 *     Los pares NO se colapsan: hacerlo rompe "llamar", "carro" y "accion".
 *  5. Colapsar espacios y recortar.
 *
 * Lo que este normalizador NO destruye, porque son senales del SPEC F2: los
 * montos, los enlaces y los nombres de las entidades suplantadas.
 */
public object NormalizadorTexto {
    private val MARCAS_DIACRITICAS = Regex("\\p{Mn}+")
    private val NO_ASCII = Regex("[^\\x20-\\x7E\\s]")
    private val TRES_O_MAS_IGUALES = Regex("(.)\\1{2,}")
    private val ESPACIOS = Regex("\\s+")

    public fun normalizar(texto: String): String =
        Normalizer.normalize(texto, Normalizer.Form.NFD)
            .replace(MARCAS_DIACRITICAS, "")
            .replace(NO_ASCII, "")
            .lowercase()
            .replace(TRES_O_MAS_IGUALES, "$1")
            .replace(ESPACIOS, " ")
            .trim()
}
