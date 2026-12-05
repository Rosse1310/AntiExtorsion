package pe.antiextorsion.rules

import pe.antiextorsion.rules.remoto.Veredicto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La alerta armada con el veredicto del modelo (SPEC F3, tarea T7 revisada). */
class AlertaDeVeredictoTest {

    @Test
    fun `una extorsion alerta con la etiqueta que no afirma`() {
        val alerta = assertNotNull(
            Alerta.de(Veredicto(Clase.EXTORSION, 0.93, "Amenaza y exige dinero con plazo")),
        )

        assertEquals("Posible extorsionador", alerta.titulo)
        assertEquals(Alerta.PULSA_PARA_VER, alerta.cuerpo)
        assertEquals("Amenaza y exige dinero con plazo", alerta.detalleEnLaApp)
    }

    /**
     * La garantia que eligio jldssinella el 2026-11-28, y la razon de que este
     * campo exista: lo que escribio el modelo no entra en la notificacion, que
     * se ve en la pantalla de bloqueo. Si manana alguien pone el motivo en el
     * cuerpo "para que se vea antes", esta prueba lo para.
     */
    @Test
    fun `el cuerpo de la notificacion no lleva nada que escribiera el modelo`() {
        val razon = "dice que te espera en tu casa de la calle Union 450"

        val alerta = assertNotNull(Alerta.de(Veredicto(Clase.EXTORSION, 0.9, razon)))

        assertEquals(Alerta.PULSA_PARA_VER, alerta.cuerpo)
        assertFalse(alerta.cuerpo.contains("Union"), "el cuerpo repite la razon del modelo")
        assertFalse(alerta.cuerpo.contains("450"), "el cuerpo repite la razon del modelo")
        assertEquals(razon, alerta.detalleEnLaApp, "la razon si tiene que llegar a la app")
    }

    /** El cuerpo es el mismo diga lo que diga el modelo. */
    @Test
    fun `el cuerpo no depende del veredicto`() {
        val cuerpos = listOf(
            assertNotNull(Alerta.de(Veredicto(Clase.EXTORSION, 0.9, "a"))).cuerpo,
            assertNotNull(Alerta.de(Veredicto(Clase.ESTAFA, 0.1, "b".repeat(150)))).cuerpo,
            assertNotNull(Alerta.de(Veredicto(Clase.EXTORSION, 0.5, ""))).cuerpo,
        )

        assertEquals(1, cuerpos.toSet().size, "hay mas de un cuerpo posible: $cuerpos")
    }

    @Test
    fun `una estafa alerta con la etiqueta que no afirma`() {
        val alerta = assertNotNull(
            Alerta.de(Veredicto(Clase.ESTAFA, 0.8, "Ofrece un premio que no existe")),
        )

        assertEquals("Posible estafador", alerta.titulo)
    }

    @Test
    fun `el titulo nunca afirma que alguien sea extorsionador`() {
        val titulos = listOf(
            assertNotNull(Alerta.de(Veredicto(Clase.EXTORSION, 0.9, "x"))).titulo,
            assertNotNull(Alerta.de(Veredicto(Clase.ESTAFA, 0.9, "x"))).titulo,
        )

        titulos.forEach { titulo ->
            assertTrue(titulo.startsWith("Posible"), "el titulo \"$titulo\" afirma")
            assertFalse(titulo.contains(" es "), "el titulo \"$titulo\" afirma")
        }
    }

    @Test
    fun `OTRO no alerta`() {
        assertNull(Alerta.de(Veredicto(Clase.OTRO, 0.99, "mensaje normal")))
    }

    @Test
    fun `OTRO no alerta ni con confianza baja`() {
        // Confianza baja en OTRO no es media alerta. C2 del SPEC, los falsos
        // positivos, es lo que demuestra que la app no molesta.
        assertNull(Alerta.de(Veredicto(Clase.OTRO, 0.4, "no se")))
    }

    @Test
    fun `sin razon del modelo el detalle lo dice en vez de callarlo`() {
        val alerta = assertNotNull(Alerta.de(Veredicto(Clase.EXTORSION, 0.9, "")))

        assertTrue(alerta.detalleEnLaApp.isNotBlank(), "el detalle no puede quedar vacio")
        assertTrue(
            alerta.detalleEnLaApp.contains("no explico"),
            "el detalle tiene que decir que no hay razon, y dice: ${alerta.detalleEnLaApp}",
        )
    }

    @Test
    fun `la razon del modelo llega a la app tal cual, sin adornarla`() {
        val razon = "Dice ser del banco y pide tus claves por un enlace"

        val alerta = assertNotNull(Alerta.de(Veredicto(Clase.ESTAFA, 0.7, razon)))

        assertEquals(razon, alerta.detalleEnLaApp)
    }

    /** La alerta de las reglas (F2b) no cambia: sus motivos son frases fijas. */
    @Test
    fun `la alerta del motor de reglas sigue poniendo sus motivos en el cuerpo`() {
        val clasificacion = Clasificacion(
            clase = Clase.EXTORSION,
            confianza = 0.75,
            senales = setOf(Senal.AMENAZA),
        )

        val alerta = assertNotNull(Alerta.de(clasificacion))

        assertEquals(Explicacion.motivo(Senal.AMENAZA), alerta.cuerpo)
        assertEquals("", alerta.detalleEnLaApp)
    }
}
