package pe.antiextorsion.rules

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/**
 * SPEC F2: la clasificacion se calcula sobre el texto normalizado
 * (minusculas, sin tildes, sin caracteres repetidos).
 */
class NormalizadorTextoTest {
    @Test
    fun `pasa todo a minusculas`() {
        assertEquals("urgente", NormalizadorTexto.normalizar("URGENTE"))
    }

    @Test
    fun `quita las tildes y la dieresis`() {
        assertEquals(
            "manana pagaras o te buscamos",
            NormalizadorTexto.normalizar("Mañana pagarás o te buscamos"),
        )
    }

    @Test
    fun `conserva la letra ene como n`() {
        assertEquals("nino", NormalizadorTexto.normalizar("niño"))
    }

    @Test
    fun `colapsa tres o mas caracteres repetidos a uno`() {
        assertEquals("urgente", NormalizadorTexto.normalizar("URGENTEEEE"))
        assertEquals("ahora", NormalizadorTexto.normalizar("ahoraaaaaa"))
    }

    @Test
    fun `no toca los pares de letras dobles del espanol`() {
        // Colapsar pares rompe palabras legitimas: llamar, carro, accion.
        assertEquals("llamar al carro", NormalizadorTexto.normalizar("llamar al carro"))
    }

    @Test
    fun `colapsa los espacios y recorta los extremos`() {
        assertEquals("paga hoy", NormalizadorTexto.normalizar("  paga\n\t  hoy  "))
    }

    @Test
    fun `un texto vacio o en blanco queda vacio`() {
        assertEquals("", NormalizadorTexto.normalizar(""))
        assertEquals("", NormalizadorTexto.normalizar("   \n "))
    }

    @Test
    fun `un texto de solo emojis queda vacio`() {
        // SPEC seccion 5: SMS vacio o solo emojis se clasifica como OTRO.
        // El normalizador se queda sin nada que puntuar, que es lo que lleva
        // la decision a OTRO sin ninguna regla especial.
        assertEquals("", NormalizadorTexto.normalizar("😀😀 🔫"))
    }

    @Test
    fun `conserva los montos y los enlaces`() {
        // Son senales del SPEC F2: DINERO y ENLACE. Si el normalizador los
        // destruye, el clasificador se queda ciego.
        assertEquals(
            "paga s/ 500 en http://bcp-seguro.xyz/a",
            NormalizadorTexto.normalizar("Paga S/ 500 en http://bcp-seguro.xyz/a"),
        )
    }
}
