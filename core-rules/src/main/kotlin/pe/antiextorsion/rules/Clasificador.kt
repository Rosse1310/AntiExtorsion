package pe.antiextorsion.rules

/**
 * La tabla de decision del SPEC F2. Es la entrada publica del modulo: recibe
 * el texto crudo de un SMS y devuelve su clase, su confianza y las senales que
 * la justifican.
 *
 * No hay pesos ni umbrales ajustables aqui. La tabla es la del SPEC, literal,
 * y lo unico que se ajusta es el vocabulario, que vive en el lexico. Esa
 * separacion es lo que hace que, cuando una clasificacion falle, se pueda
 * saber si el problema fue el vocabulario o la regla.
 */
public class Clasificador(private val detector: DetectorSenales) {

    /** Clasifica el texto crudo de un SMS. */
    public fun clasificar(texto: String): Clasificacion =
        clasificar(detector.detectar(NormalizadorTexto.normalizar(texto)))

    /**
     * Aplica la tabla de decision a un conjunto de senales ya detectadas.
     *
     * Existe aparte del camino que parte del texto para poder probar la tabla
     * sobre los 128 conjuntos posibles de senales, sin tener que inventar un
     * mensaje que encienda cada combinacion.
     */
    public fun clasificar(senales: Set<Senal>): Clasificacion {
        val clase = decidir(senales)
        return Clasificacion(clase, confianza(clase, senales), senales)
    }

    private fun decidir(senales: Set<Senal>): Clase =
        when {
            esExtorsion(senales) -> Clase.EXTORSION
            esEstafa(senales) -> Clase.ESTAFA
            else -> Clase.OTRO
        }

    /**
     * Una amenaza acompanada de una exigencia. El orden importa: se evalua
     * antes que la estafa, de modo que un mensaje que amenaza *y* se hace
     * pasar por un banco queda como extorsion, que es el dano mas grave.
     */
    private fun esExtorsion(senales: Set<Senal>): Boolean =
        Senal.AMENAZA in senales && senales.any { it in EXIGENCIA }

    /** Un engano con una exigencia, y sin amenaza. */
    private fun esEstafa(senales: Set<Senal>): Boolean =
        Senal.AMENAZA !in senales &&
            senales.any { it in ENGANO } &&
            senales.any { it in APREMIO }

    /**
     * Confianza = senales encendidas de la clase ganadora / senales posibles
     * de esa clase (SPEC F2).
     *
     * Para OTRO el SPEC no define una formula, porque OTRO no tiene senales
     * propias. Se usa el complemento: cuantas menos senales se encendieron,
     * mas seguro es que el mensaje sea normal. Asi un OTRO con senales
     * sueltas que no llegaron a ninguna regla queda marcado como menos
     * seguro que un mensaje completamente limpio, que es la informacion util
     * para quien despues mire los datos.
     */
    private fun confianza(clase: Clase, senales: Set<Senal>): Double {
        val posibles = when (clase) {
            Clase.EXTORSION -> SENALES_EXTORSION
            Clase.ESTAFA -> SENALES_ESTAFA
            Clase.OTRO -> return 1.0 - senales.size.toDouble() / Senal.entries.size
        }
        return senales.count { it in posibles }.toDouble() / posibles.size
    }

    private companion object {
        /** Lo que convierte una amenaza en extorsion. */
        val EXIGENCIA = setOf(Senal.DINERO, Senal.PLAZO, Senal.SILENCIO)

        /** Las formas del engano en una estafa. */
        val ENGANO = setOf(Senal.SUPLANTACION, Senal.PREMIO, Senal.ENLACE)

        /** Lo que convierte un engano en estafa. */
        val APREMIO = setOf(Senal.DINERO, Senal.PLAZO)

        val SENALES_EXTORSION = setOf(Senal.AMENAZA) + EXIGENCIA
        val SENALES_ESTAFA = ENGANO + APREMIO
    }
}
