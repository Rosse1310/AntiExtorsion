package pe.antiextorsion.rules

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * La regla de arquitectura del PLAN: `core-rules` no depende de Android.
 *
 * Si alguien agrega una dependencia de Android a este modulo, esta prueba
 * falla, y con ella falla el CI. La regla deja de depender de la buena
 * voluntad de quien edita el build.
 */
class ReglaDeDependenciaTest {
    @Test
    fun `android no esta en el classpath de core-rules`() {
        assertFailsWith<ClassNotFoundException> {
            Class.forName("android.telephony.SmsMessage")
        }
    }

    @Test
    fun `las tres clases del SPEC existen`() {
        assertEquals(3, Clase.entries.size)
    }
}
