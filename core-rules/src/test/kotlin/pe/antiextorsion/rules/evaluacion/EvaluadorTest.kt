package pe.antiextorsion.rules.evaluacion

import pe.antiextorsion.rules.Clase
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * C1: recall >= 0,85 y precision >= 0,90 en EXTORSION y ESTAFA.
 * C2: <= 2 % de mensajes OTRO clasificados como fraude.
 *
 * Las metricas se comprueban con numeros calculados a mano, no con los que
 * salgan del clasificador: si el evaluador se equivoca, toda la medicion del
 * proyecto se equivoca con el, y seria el ultimo lugar donde alguien buscaria.
 */
class EvaluadorTest {
    /** Clasificador de mentira: devuelve lo que se le diga, por id. */
    private fun evaluarCon(
        etiquetas: Map<String, Clase>,
        predicciones: Map<String, Clase>,
    ): Informe =
        Evaluador { id -> predicciones.getValue(id) }
            .evaluar(etiquetas.map { (id, etiqueta) -> MensajeEtiquetado(id, "t$id", etiqueta) })

    @Test
    fun `cuenta la matriz de confusion`() {
        val informe = evaluarCon(
            etiquetas = mapOf("a" to Clase.EXTORSION, "b" to Clase.EXTORSION, "c" to Clase.OTRO),
            predicciones = mapOf("a" to Clase.EXTORSION, "b" to Clase.OTRO, "c" to Clase.OTRO),
        )

        assertEquals(1, informe.cuenta(Clase.EXTORSION, Clase.EXTORSION))
        assertEquals(1, informe.cuenta(Clase.EXTORSION, Clase.OTRO))
        assertEquals(1, informe.cuenta(Clase.OTRO, Clase.OTRO))
        assertEquals(0, informe.cuenta(Clase.OTRO, Clase.EXTORSION))
        assertEquals(3, informe.total)
    }

    @Test
    fun `calcula precision y recall a mano`() {
        // EXTORSION: 2 aciertos, 1 falso positivo, 1 falso negativo.
        // precision = 2/3, recall = 2/3.
        val informe = evaluarCon(
            etiquetas = mapOf(
                "a" to Clase.EXTORSION,
                "b" to Clase.EXTORSION,
                "c" to Clase.EXTORSION,
                "d" to Clase.OTRO,
            ),
            predicciones = mapOf(
                "a" to Clase.EXTORSION,
                "b" to Clase.EXTORSION,
                "c" to Clase.OTRO,
                "d" to Clase.EXTORSION,
            ),
        )

        assertEquals(2.0 / 3.0, informe.precision(Clase.EXTORSION)!!, TOLERANCIA)
        assertEquals(2.0 / 3.0, informe.recall(Clase.EXTORSION)!!, TOLERANCIA)
    }

    @Test
    fun `sin predicciones de una clase la precision no es evaluable`() {
        // Devolver 1,0 aqui seria mentir: no hay ninguna prediccion sobre la
        // que calcular. Se devuelve null y el umbral se declara no evaluable.
        val informe = evaluarCon(
            etiquetas = mapOf("a" to Clase.ESTAFA),
            predicciones = mapOf("a" to Clase.OTRO),
        )

        assertNull(informe.precision(Clase.ESTAFA))
        assertEquals(0.0, informe.recall(Clase.ESTAFA)!!, TOLERANCIA)
    }

    @Test
    fun `calcula la tasa de falsos positivos de C2`() {
        // 1 de 4 mensajes OTRO clasificado como fraude = 25 %.
        val informe = evaluarCon(
            etiquetas = mapOf(
                "a" to Clase.OTRO, "b" to Clase.OTRO, "c" to Clase.OTRO, "d" to Clase.OTRO,
            ),
            predicciones = mapOf(
                "a" to Clase.ESTAFA, "b" to Clase.OTRO, "c" to Clase.OTRO, "d" to Clase.OTRO,
            ),
        )

        assertEquals(0.25, informe.tasaFalsosPositivos()!!, TOLERANCIA)
    }

    @Test
    fun `un informe perfecto cumple los umbrales`() {
        val informe = evaluarCon(
            etiquetas = mapOf("a" to Clase.EXTORSION, "b" to Clase.ESTAFA, "c" to Clase.OTRO),
            predicciones = mapOf("a" to Clase.EXTORSION, "b" to Clase.ESTAFA, "c" to Clase.OTRO),
        )

        assertTrue(informe.incumplimientos().isEmpty(), "${informe.incumplimientos()}")
    }

    @Test
    fun `un informe que falla nombra el criterio y el numero`() {
        val informe = evaluarCon(
            etiquetas = mapOf("a" to Clase.EXTORSION, "b" to Clase.OTRO),
            predicciones = mapOf("a" to Clase.OTRO, "b" to Clase.EXTORSION),
        )

        val fallos = informe.incumplimientos()
        assertFalse(fallos.isEmpty())
        assertTrue(
            fallos.any { it.contains("C1") },
            "deberia nombrar C1: $fallos",
        )
        assertTrue(
            fallos.any { it.contains("C2") },
            "deberia nombrar C2: $fallos",
        )
    }

    @Test
    fun `lista los mensajes mal clasificados para poder ajustar el lexico`() {
        val informe = evaluarCon(
            etiquetas = mapOf("a" to Clase.EXTORSION, "b" to Clase.OTRO),
            predicciones = mapOf("a" to Clase.OTRO, "b" to Clase.OTRO),
        )

        assertEquals(listOf("a"), informe.errores().map { it.mensaje.id })
        assertEquals(Clase.OTRO, informe.errores()[0].obtenida)
    }

    @Test
    fun `el informe en texto incluye la matriz y las metricas`() {
        val informe = evaluarCon(
            etiquetas = mapOf("a" to Clase.EXTORSION),
            predicciones = mapOf("a" to Clase.EXTORSION),
        )

        val texto = informe.comoTexto()
        assertTrue(texto.contains("EXTORSION"))
        assertTrue(texto.contains("precision"))
        assertTrue(texto.contains("recall"))
        assertTrue(texto.contains("1"), "deberia incluir el tamano de la muestra")
    }

    @Test
    fun `el informe dice el tamano de la muestra`() {
        // El SPEC obliga a declarar el tamano real si es menor de lo previsto:
        // una metrica sin su n no significa nada.
        val informe = evaluarCon(
            etiquetas = mapOf("a" to Clase.OTRO, "b" to Clase.OTRO),
            predicciones = mapOf("a" to Clase.OTRO, "b" to Clase.OTRO),
        )

        assertEquals(2, informe.total)
    }

    private companion object {
        const val TOLERANCIA = 1e-9
    }
}
