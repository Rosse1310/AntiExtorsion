package pe.antiextorsion.rules

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * La tabla de decision sobre los 128 conjuntos posibles de senales.
 *
 * Las pruebas de [ClasificadorTest] usan mensajes, que es como se usa la app.
 * Estas usan conjuntos de senales, que es como se agota la tabla: con siete
 * senales hay 128 combinaciones y aqui se comprueban todas, sin inventar un
 * mensaje para cada una.
 */
class TablaDeDecisionTest {
    private val clasificador = Clasificador(DetectorSenales(Lexico.leer("")))

    private val todos: List<Set<Senal>> = subconjuntos(Senal.entries)

    @Test
    fun `hay ciento veintiocho conjuntos y se prueban todos`() {
        assertEquals(128, todos.size)
    }

    @Test
    fun `la clase siempre sale de la tabla del SPEC`() {
        todos.forEach { senales ->
            val esperada = when {
                Senal.AMENAZA in senales &&
                    senales.any { it in setOf(Senal.DINERO, Senal.PLAZO, Senal.SILENCIO) } ->
                    Clase.EXTORSION

                Senal.AMENAZA !in senales &&
                    senales.any {
                        it in setOf(Senal.SUPLANTACION, Senal.PREMIO, Senal.ENLACE)
                    } &&
                    senales.any { it in setOf(Senal.DINERO, Senal.PLAZO) } ->
                    Clase.ESTAFA

                else -> Clase.OTRO
            }
            assertEquals(esperada, clasificador.clasificar(senales).clase, "senales: $senales")
        }
    }

    @Test
    fun `ningun mensaje con amenaza se clasifica como estafa`() {
        todos.filter { Senal.AMENAZA in it }.forEach { senales ->
            assertTrue(
                clasificador.clasificar(senales).clase != Clase.ESTAFA,
                "senales: $senales",
            )
        }
    }

    @Test
    fun `la confianza siempre esta entre cero y uno`() {
        todos.forEach { senales ->
            val c = clasificador.clasificar(senales).confianza
            assertTrue(c in 0.0..1.0, "senales: $senales, confianza: $c")
        }
    }

    @Test
    fun `con el umbral de 0,90 del SPEC F5 solo se reporta una senal completa`() {
        // Consecuencia medida, no supuesta: con la formula de confianza del
        // SPEC F2, los valores posibles de EXTORSION son 0,5, 0,75 y 1,0, y
        // los de ESTAFA 0,4, 0,6, 0,8 y 1,0. El umbral de 0,90 que el SPEC F5
        // usa para reportar automaticamente deja fuera todo lo que no encienda
        // TODAS las senales de su clase.
        //
        // Esta prueba fija ese hecho. Si se cambia el umbral o la formula,
        // falla y obliga a decidirlo a proposito.
        val reportables = todos.filter { clasificador.clasificar(it).confianza > UMBRAL_F5 }
            .filter { clasificador.clasificar(it).clase != Clase.OTRO }

        reportables.forEach { senales ->
            val clasificacion = clasificador.clasificar(senales)
            val completas = when (clasificacion.clase) {
                Clase.EXTORSION -> setOf(Senal.AMENAZA, Senal.DINERO, Senal.PLAZO, Senal.SILENCIO)
                Clase.ESTAFA -> setOf(
                    Senal.SUPLANTACION, Senal.PREMIO, Senal.ENLACE, Senal.DINERO, Senal.PLAZO,
                )
                Clase.OTRO -> emptySet()
            }
            assertTrue(
                senales.containsAll(completas),
                "pasa el umbral sin todas las senales de su clase: $senales",
            )
        }

        // De las 128 combinaciones, estas son las unicas que se reportarian
        // solas. El numero esta fijado a proposito: si cambia, algo cambio en
        // la formula o en el umbral y hay que decidirlo, no descubrirlo.
        assertEquals(10, reportables.size, "conjuntos que pasan el umbral: $reportables")
    }

    private companion object {
        const val UMBRAL_F5 = 0.90

        fun subconjuntos(senales: List<Senal>): List<Set<Senal>> =
            (0 until (1 shl senales.size)).map { mascara ->
                senales.filterIndexedTo(mutableSetOf()) { i, _ -> (mascara shr i) and 1 == 1 }
            }
    }
}
