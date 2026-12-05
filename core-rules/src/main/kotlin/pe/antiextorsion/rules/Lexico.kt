package pe.antiextorsion.rules

/**
 * El vocabulario de cada senal, leido de configuracion y no escrito en el
 * codigo (SPEC F2), para poder ajustarlo sin tocar las reglas.
 *
 * Formato de cada linea: `SENAL|tipo|valor`, donde tipo es `termino` (se busca
 * como subcadena) o `patron` (expresion regular). Las lineas vacias y las que
 * empiezan por `#` se ignoran.
 *
 * Una errata en el archivo es un error, no un silencio: si una senal mal
 * escrita se ignorara, esa senal dejaria de detectarse y nada avisaria. Por eso
 * [leer] falla con la linea culpable en el mensaje.
 */
public class Lexico private constructor(
    private val porTermino: Map<Senal, List<String>>,
    private val porPatron: Map<Senal, List<Regex>>,
) {
    /** Subcadenas que encienden [senal]. */
    public fun terminos(senal: Senal): List<String> = porTermino[senal].orEmpty()

    /** Expresiones regulares que encienden [senal]. */
    public fun patrones(senal: Senal): List<Regex> = porPatron[senal].orEmpty()

    public companion object {
        private const val RECURSO = "/lexico.txt"
        private const val SEPARADOR = "|"
        private const val CAMPOS = 3
        private const val TIPO_TERMINO = "termino"
        private const val TIPO_PATRON = "patron"

        /** El lexico que viaja dentro del modulo. */
        public fun porDefecto(): Lexico = leer(recurso())

        /** Lee un lexico de su forma de texto. */
        public fun leer(configuracion: String): Lexico {
            val terminos = mutableMapOf<Senal, MutableList<String>>()
            val patrones = mutableMapOf<Senal, MutableList<Regex>>()

            configuracion.lineSequence()
                .map(String::trim)
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .forEach { linea ->
                    val campos = linea.split(SEPARADOR, limit = CAMPOS)
                    require(campos.size == CAMPOS) {
                        "la linea del lexico no tiene $CAMPOS campos: $linea"
                    }
                    val senal = senalDe(campos[0].trim())
                    val valor = campos[2].trim()
                    when (val tipo = campos[1].trim()) {
                        TIPO_TERMINO -> terminos.getOrPut(senal) { mutableListOf() }.add(valor)
                        TIPO_PATRON -> patrones.getOrPut(senal) { mutableListOf() }.add(Regex(valor))
                        else -> throw IllegalArgumentException(
                            "tipo de entrada desconocido en el lexico: $tipo",
                        )
                    }
                }

            return Lexico(terminos, patrones)
        }

        private fun senalDe(nombre: String): Senal =
            Senal.entries.firstOrNull { it.name == nombre.uppercase() }
                ?: throw IllegalArgumentException("senal desconocida en el lexico: $nombre")

        private fun recurso(): String {
            val flujo = requireNotNull(Lexico::class.java.getResourceAsStream(RECURSO)) {
                "no se encontro el recurso $RECURSO en el modulo"
            }
            return flujo.use { it.readBytes().decodeToString() }
        }
    }
}
