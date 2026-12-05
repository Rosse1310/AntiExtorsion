package pe.antiextorsion.rules

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * SPEC F2: "El lexico de cada senal vive en un archivo de configuracion, no en
 * el codigo, para poder ajustarlo sin recompilar".
 */
class LexicoTest {
    @Test
    fun `lee terminos y patrones de la configuracion`() {
        val lexico = Lexico.leer(
            """
            # comentario que se ignora

            AMENAZA|termino|sabemos donde vives
            PLAZO|patron|\b\d+ horas\b
            """.trimIndent(),
        )

        assertEquals(listOf("sabemos donde vives"), lexico.terminos(Senal.AMENAZA))
        assertEquals(1, lexico.patrones(Senal.PLAZO).size)
    }

    @Test
    fun `una senal sin entradas devuelve listas vacias`() {
        val lexico = Lexico.leer("AMENAZA|termino|atentado")

        assertTrue(lexico.terminos(Senal.PREMIO).isEmpty())
        assertTrue(lexico.patrones(Senal.PREMIO).isEmpty())
    }

    @Test
    fun `una senal desconocida es un error de configuracion, no un silencio`() {
        // Si una errata en el lexico se ignorara en silencio, una senal
        // dejaria de detectarse sin que nada avise.
        val error = assertFailsWith<IllegalArgumentException> {
            Lexico.leer("AMENZA|termino|atentado")
        }
        assertTrue(error.message!!.contains("AMENZA"))
    }

    @Test
    fun `un tipo desconocido es un error de configuracion`() {
        assertFailsWith<IllegalArgumentException> {
            Lexico.leer("AMENAZA|palabrita|atentado")
        }
    }

    @Test
    fun `una linea con menos de tres campos es un error de configuracion`() {
        assertFailsWith<IllegalArgumentException> {
            Lexico.leer("AMENAZA|termino")
        }
    }

    @Test
    fun `el lexico que viaja en el modulo cubre las siete senales del SPEC`() {
        val lexico = Lexico.porDefecto()

        Senal.entries.forEach { senal ->
            val entradas = lexico.terminos(senal).size + lexico.patrones(senal).size
            assertTrue(entradas > 0, "la senal $senal no tiene ninguna entrada en el lexico")
        }
    }

    @Test
    fun `los terminos del lexico estan normalizados`() {
        // Un termino con tilde o en mayusculas nunca coincidiria, porque se
        // compara contra texto ya normalizado. Esta prueba evita ese error
        // silencioso al editar el archivo.
        val lexico = Lexico.porDefecto()

        Senal.entries.forEach { senal ->
            lexico.terminos(senal).forEach { termino ->
                assertEquals(
                    termino,
                    NormalizadorTexto.normalizar(termino),
                    "el termino '$termino' de $senal no esta normalizado",
                )
            }
        }
    }
}
