package pe.antiextorsion.rules

/**
 * El remitente de un SMS, ya decidido que se puede hacer con el.
 *
 * Dos propiedades, porque el SPEC las distingue y confundirlas seria un error
 * de privacidad:
 *
 *  - [esClasificable]: si el texto del mensaje sale del telefono hacia el
 *    clasificador y puede alertar. Quedan fuera los remitentes que no tienen
 *    forma de numero de celular: los codigos cortos y los alfanumericos tipo
 *    "BCP" (SPEC C9). De ahi vienen las claves de un solo uso de los bancos.
 *  - [esReportable]: si el numero puede salir del telefono hacia el servidor y
 *    acumular votos de veto. Solo los moviles peruanos normalizados, porque un
 *    numero que no se puede llevar a una clave canonica no se puede comparar,
 *    y uno alfanumerico no se puede bloquear ni vetar (SPEC seccion 5).
 *
 * [clave] es la forma canonica con la que se compara y se reporta. Para un
 * movil es E.164; para el resto, el original sin tocar, porque inventarle una
 * forma canonica a algo que no se entendio seria adivinar.
 */
public sealed interface Remitente {
    public val clave: String
    public val esClasificable: Boolean
    public val esReportable: Boolean

    /** Movil peruano, normalizado a E.164. Se clasifica y se reporta. */
    public data class Movil(override val clave: String) : Remitente {
        override val esClasificable: Boolean get() = true
        override val esReportable: Boolean get() = true
    }

    /** Codigo corto de servicio. No se clasifica ni se reporta (SPEC F1). */
    public data class CodigoCorto(override val clave: String) : Remitente {
        override val esClasificable: Boolean get() = false
        override val esReportable: Boolean get() = false
    }

    /**
     * Remitente con letras, como "BCP". No se clasifica ni se reporta.
     *
     * Cambio del 2026-11-28, pedido por el usuario: antes si se clasificaba,
     * porque un remitente con nombre de banco es justo la forma de una estafa
     * por suplantacion. Se dejo de clasificar porque de estos remitentes
     * vienen las claves de un solo uso del banco, y mandarlas a un servicio
     * fuera del telefono es un riesgo mayor que la estafa que se deja pasar.
     * Un remitente asi tampoco se puede vetear: no es un numero al que se le
     * pueda bloquear una llamada.
     */
    public data class Alfanumerico(override val clave: String) : Remitente {
        override val esClasificable: Boolean get() = false
        override val esReportable: Boolean get() = false
    }

    /** No se pudo normalizar. Se clasifica para poder alertar, no se reporta. */
    public data class Desconocido(override val clave: String) : Remitente {
        override val esClasificable: Boolean get() = true
        override val esReportable: Boolean get() = false
    }

    public companion object {
        private const val PREFIJO_PERU = "+51"
        private const val DIGITOS_MOVIL = 9
        private const val PRIMER_DIGITO_MOVIL = '9'
        private const val MAX_DIGITOS_CODIGO_CORTO = 6

        private val SEPARADORES = Regex("[\\s\\-().+]")
        private val TIENE_LETRA = Regex("\\p{L}")

        /**
         * Clasifica y normaliza el remitente tal como llego del sistema.
         *
         * El orden de las ramas es la decision: las letras mandan sobre todo
         * lo demas, y un movil peruano se reconoce antes de mirar la longitud,
         * para que "51987654321" no se confunda con nada.
         */
        public fun desde(original: String): Remitente {
            val digitos = original.replace(SEPARADORES, "")
            val nacional = sinPrefijoDePais(digitos)
            return when {
                TIENE_LETRA.containsMatchIn(original) -> Alfanumerico(original)
                digitos.isEmpty() || digitos.any { !it.isDigit() } -> Desconocido(original)
                esMovilPeruano(nacional) -> Movil(PREFIJO_PERU + nacional)
                digitos.length <= MAX_DIGITOS_CODIGO_CORTO -> CodigoCorto(original)
                else -> Desconocido(original)
            }
        }

        private fun sinPrefijoDePais(digitos: String): String =
            when {
                digitos.length == DIGITOS_MOVIL -> digitos
                digitos.startsWith("0051") -> digitos.removePrefix("0051")
                digitos.startsWith("51") -> digitos.removePrefix("51")
                else -> digitos
            }

        private fun esMovilPeruano(nacional: String): Boolean =
            nacional.length == DIGITOS_MOVIL && nacional[0] == PRIMER_DIGITO_MOVIL
    }
}
