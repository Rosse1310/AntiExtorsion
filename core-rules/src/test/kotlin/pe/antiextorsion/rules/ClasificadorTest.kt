package pe.antiextorsion.rules

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * La tabla de decision del SPEC F2, entera:
 *
 *  - EXTORSION si AMENAZA y al menos una de DINERO, PLAZO o SILENCIO.
 *  - ESTAFA si al menos una de SUPLANTACION, PREMIO o ENLACE, y al menos una
 *    de DINERO o PLAZO, sin AMENAZA.
 *  - OTRO en cualquier otro caso.
 *
 * Confianza = senales encendidas de la clase ganadora / senales posibles de
 * esa clase.
 */
class ClasificadorTest {
    private val clasificador = Clasificador(DetectorSenales(Lexico.porDefecto()))

    @Test
    fun `amenaza con monto es extorsion`() {
        val r = clasificador.clasificar("Sabemos donde vives. Deposita S/ 2000.")
        assertEquals(Clase.EXTORSION, r.clase)
    }

    @Test
    fun `amenaza con plazo es extorsion`() {
        val r = clasificador.clasificar("Te vamos a buscar. Tienes 24 horas.")
        assertEquals(Clase.EXTORSION, r.clase)
    }

    @Test
    fun `amenaza con orden de silencio es extorsion`() {
        val r = clasificador.clasificar("Sabemos donde estudia tu hija. No avises a la policia.")
        assertEquals(Clase.EXTORSION, r.clase)
    }

    @Test
    fun `amenaza sola no alcanza para extorsion`() {
        // Una amenaza sin exigencia no es extorsion segun la tabla del SPEC.
        val r = clasificador.clasificar("Sabemos donde vives.")
        assertEquals(Clase.OTRO, r.clase)
    }

    @Test
    fun `suplantacion con enlace y plazo es estafa`() {
        val r = clasificador.clasificar(
            "BCP: su cuenta sera bloqueada hoy mismo. Valide en http://bcp-seguro.xyz",
        )
        assertEquals(Clase.ESTAFA, r.clase)
    }

    @Test
    fun `premio con monto es estafa`() {
        val r = clasificador.clasificar("Felicidades, ganaste S/ 5000. Reclama tu premio.")
        assertEquals(Clase.ESTAFA, r.clase)
    }

    @Test
    fun `suplantacion sola no alcanza para estafa`() {
        val r = clasificador.clasificar("Interbank le informa que su estado de cuenta esta listo.")
        assertEquals(Clase.OTRO, r.clase)
    }

    @Test
    fun `monto solo no alcanza para estafa`() {
        val r = clasificador.clasificar("Te debo S/ 20, te los paso manana.")
        assertEquals(Clase.OTRO, r.clase)
    }

    @Test
    fun `la amenaza manda sobre la suplantacion`() {
        // Un mensaje que amenaza y ademas se hace pasar por un banco es
        // extorsion, no estafa: la amenaza es el dano mas grave.
        val r = clasificador.clasificar(
            "BCP: si no deposita S/ 1000 hoy mismo le pasa algo a su familia.",
        )
        assertEquals(Clase.EXTORSION, r.clase)
    }

    @Test
    fun `un mensaje normal es otro`() {
        val r = clasificador.clasificar("Hola, nos vemos manana en la biblioteca?")
        assertEquals(Clase.OTRO, r.clase)
        assertEquals(1.0, r.confianza, TOLERANCIA)
        assertTrue(r.senales.isEmpty())
    }

    @Test
    fun `un mensaje vacio es otro`() {
        assertEquals(Clase.OTRO, clasificador.clasificar("").clase)
    }

    @Test
    fun `un mensaje de solo emojis es otro`() {
        // SPEC seccion 5.
        assertEquals(Clase.OTRO, clasificador.clasificar("😀😀 🔫").clase)
    }

    @Test
    fun `la confianza de extorsion es la fraccion de sus cuatro senales`() {
        // Senales posibles de EXTORSION: AMENAZA, PLAZO, DINERO, SILENCIO.
        val dos = clasificador.clasificar("Sabemos donde vives. Deposita S/ 2000.")
        assertEquals(2.0 / 4.0, dos.confianza, TOLERANCIA)

        val cuatro = clasificador.clasificar(
            "Sabemos donde vives. Tienes 24 horas para depositar S/ 2000 por Yape. " +
                "No avises a la policia.",
        )
        assertEquals(1.0, cuatro.confianza, TOLERANCIA)
    }

    @Test
    fun `la confianza de estafa es la fraccion de sus cinco senales`() {
        // Senales posibles de ESTAFA: SUPLANTACION, PREMIO, ENLACE, DINERO, PLAZO.
        val tres = clasificador.clasificar(
            "BCP: su cuenta sera bloqueada hoy mismo. Valide en http://bcp-seguro.xyz",
        )
        assertEquals(3.0 / 5.0, tres.confianza, TOLERANCIA)
    }

    @Test
    fun `la confianza de otro baja cuando hay senales sueltas`() {
        // Un mensaje con senales que no llegan a ninguna regla es un OTRO
        // menos seguro que un mensaje sin ninguna senal.
        val limpio = clasificador.clasificar("Hola, nos vemos manana?")
        val sospechoso = clasificador.clasificar("Interbank le informa.")

        assertEquals(1.0, limpio.confianza, TOLERANCIA)
        assertTrue(
            sospechoso.confianza < limpio.confianza,
            "un OTRO con senales deberia tener menos confianza que uno sin ninguna",
        )
    }

    @Test
    fun `la clasificacion devuelve las senales encendidas`() {
        // SPEC F3: la alerta muestra las senales que se encendieron, asi que
        // la clasificacion tiene que cargarlas, no solo la clase.
        val r = clasificador.clasificar("Sabemos donde vives. Deposita S/ 2000.")
        assertEquals(setOf(Senal.AMENAZA, Senal.DINERO), r.senales)
    }

    @Test
    fun `la confianza siempre esta entre cero y uno`() {
        listOf(
            "",
            "Hola",
            "Sabemos donde vives. Deposita S/ 2000 por Yape hoy mismo. No avises.",
            "BCP: ganaste S/ 5000, valida en http://x.xyz antes de las 6, deposita S/ 10",
        ).forEach { texto ->
            val c = clasificador.clasificar(texto).confianza
            assertTrue(c in 0.0..1.0, "confianza fuera de rango para '$texto': $c")
        }
    }

    private companion object {
        const val TOLERANCIA = 1e-9
    }
}
