package pe.antiextorsion.rules

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AlertaTest {

    private val extorsion = Clasificacion(
        clase = Clase.EXTORSION,
        confianza = 0.75,
        senales = setOf(Senal.AMENAZA, Senal.DINERO, Senal.PLAZO),
    )

    private val estafa = Clasificacion(
        clase = Clase.ESTAFA,
        confianza = 0.6,
        senales = setOf(Senal.PREMIO, Senal.ENLACE, Senal.PLAZO),
    )

    @Test
    fun `un mensaje normal no genera alerta`() {
        val normal = Clasificacion(Clase.OTRO, 1.0, emptySet())
        assertNull(Alerta.de(normal), "la app no esta para avisar de los mensajes normales")
    }

    /**
     * Un OTRO con senales sueltas tampoco alerta. Es el caso que protege C2:
     * un mensaje que enciende algo pero no llega a ninguna regla sigue siendo
     * un mensaje normal.
     */
    @Test
    fun `un OTRO con senales sueltas tampoco genera alerta`() {
        val dudoso = Clasificacion(Clase.OTRO, 0.7, setOf(Senal.ENLACE, Senal.PLAZO))
        assertNull(Alerta.de(dudoso))
    }

    @Test
    fun `la alerta de extorsion no afirma`() {
        val alerta = assertNotNull(Alerta.de(extorsion))
        assertEquals("Posible extorsionador", alerta.titulo)
    }

    @Test
    fun `la alerta de estafa no afirma`() {
        val alerta = assertNotNull(Alerta.de(estafa))
        assertEquals("Posible estafador", alerta.titulo)
    }

    /**
     * El SPEC F3 exige que la alerta diga que se encendio, en lenguaje llano.
     * Una alerta que solo dice "posible extorsionador" no deja a la persona
     * juzgar si la app acerto.
     */
    @Test
    fun `el cuerpo de la alerta lleva un motivo por cada senal encendida`() {
        val alerta = assertNotNull(Alerta.de(extorsion))
        listOf(Senal.AMENAZA, Senal.DINERO, Senal.PLAZO).forEach { senal ->
            assertTrue(
                alerta.cuerpo.contains(Explicacion.motivo(senal)),
                "falta el motivo de $senal en el cuerpo de la alerta",
            )
        }
    }

    @Test
    fun `el cuerpo no menciona senales que no se encendieron`() {
        val alerta = assertNotNull(Alerta.de(extorsion))
        assertFalse(
            alerta.cuerpo.contains(Explicacion.motivo(Senal.PREMIO)),
            "la alerta no puede dar motivos que no estaban en el mensaje",
        )
    }

    @Test
    fun `los motivos salen en el orden en que se declararon las senales`() {
        val alerta = assertNotNull(Alerta.de(extorsion))
        val posicionAmenaza = alerta.cuerpo.indexOf(Explicacion.motivo(Senal.AMENAZA))
        val posicionPlazo = alerta.cuerpo.indexOf(Explicacion.motivo(Senal.PLAZO))
        val posicionDinero = alerta.cuerpo.indexOf(Explicacion.motivo(Senal.DINERO))
        assertTrue(posicionAmenaza < posicionPlazo, "AMENAZA se declara antes que PLAZO")
        assertTrue(posicionPlazo < posicionDinero, "PLAZO se declara antes que DINERO")
    }
}
