package pe.antiextorsion.rules.remoto

import pe.antiextorsion.rules.Clase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Las pruebas de lo que se acepta como respuesta del servicio.
 *
 * El lector recibe los tres campos ya extraidos y no un JSON: el formato
 * exacto de la respuesta del proxy no esta verificado (T23 esta bloqueado), y
 * escribir aqui nombres de campos inventados seria adivinar. Lo que si se
 * puede probar es la regla: que la clase sea una de las tres del SPEC y que la
 * confianza sea una probabilidad.
 */
class LectorDeVeredictoTest {

    @Test
    fun `una respuesta valida se convierte en veredicto`() {
        assertEquals(
            RespuestaRemota.Exito(
                Veredicto(Clase.EXTORSION, confianza = 0.87, motivo = "amenaza con un plazo"),
            ),
            LectorDeVeredicto.leer("EXTORSION", 0.87, "amenaza con un plazo"),
        )
    }

    /**
     * Un modelo contesta lo que quiere, no lo que se le pidio. Aceptar
     * "extorsion" en minusculas no afloja nada: el conjunto de clases
     * aceptadas sigue siendo exactamente el del SPEC.
     */
    @Test
    fun `la clase se lee sin importar mayusculas ni espacios`() {
        assertEquals(
            RespuestaRemota.Exito(Veredicto(Clase.ESTAFA, confianza = 0.5, motivo = "premio falso")),
            LectorDeVeredicto.leer("  estafa ", 0.5, "premio falso"),
        )
    }

    /**
     * Lo mas importante de este archivo. Una clase que no existe **no** se
     * redondea a OTRO: eso daria por normal un mensaje del que no se sabe
     * nada.
     */
    @Test
    fun `una clase que no existe es un fallo y no OTRO`() {
        assertEquals(
            RespuestaRemota.Fallo(MotivoDeFallo.CLASE_DESCONOCIDA),
            LectorDeVeredicto.leer("PHISHING", 0.9, "parece phishing"),
        )
    }

    @Test
    fun `una clase ausente es un fallo`() {
        assertEquals(
            RespuestaRemota.Fallo(MotivoDeFallo.CLASE_DESCONOCIDA),
            LectorDeVeredicto.leer(null, 0.9, "sin clase"),
        )
    }

    @Test
    fun `una confianza ausente es un fallo`() {
        assertEquals(
            RespuestaRemota.Fallo(MotivoDeFallo.CONFIANZA_FUERA_DE_RANGO),
            LectorDeVeredicto.leer("EXTORSION", null, "amenaza"),
        )
    }

    /**
     * Fuera de 0 a 1 no se recorta al borde: una confianza de 1,4 significa
     * que la respuesta no es lo que se cree, y recortarla esconderia el
     * problema detras de un numero plausible.
     */
    @Test
    fun `una confianza fuera de rango es un fallo y no se recorta`() {
        listOf(-0.01, 1.4, Double.NaN, Double.POSITIVE_INFINITY).forEach { valor ->
            assertEquals(
                RespuestaRemota.Fallo(MotivoDeFallo.CONFIANZA_FUERA_DE_RANGO),
                LectorDeVeredicto.leer("EXTORSION", valor, "amenaza"),
                "confianza: $valor",
            )
        }
    }

    @Test
    fun `los bordes del rango de confianza se aceptan`() {
        listOf(0.0, 1.0).forEach { valor ->
            assertEquals(
                RespuestaRemota.Exito(Veredicto(Clase.OTRO, valor, "nada raro")),
                LectorDeVeredicto.leer("OTRO", valor, "nada raro"),
                "confianza: $valor",
            )
        }
    }

    /**
     * Un motivo vacio **no** tira el veredicto. Perder una extorsion
     * detectada porque falto la explicacion seria peor que alertar sin
     * explicarla; la pantalla tiene que decir que no hay razon, no inventarla.
     */
    @Test
    fun `un motivo ausente o vacio no invalida el veredicto`() {
        listOf(null, "", "   ").forEach { motivo ->
            assertEquals(
                RespuestaRemota.Exito(Veredicto(Clase.EXTORSION, 0.9, motivo = "")),
                LectorDeVeredicto.leer("EXTORSION", 0.9, motivo),
                "motivo: $motivo",
            )
        }
    }

    /**
     * El tope del motivo es de privacidad, no de estetica: esa prosa la
     * escribio el modelo y acaba en una notificacion, que se ve en la pantalla
     * de bloqueo. Si el modelo copiara el SMS dentro del motivo, el tope
     * limita cuanto se ve.
     */
    @Test
    fun `un motivo larguisimo se recorta y se nota que se recorto`() {
        val largo = "a".repeat(500)

        val respuesta = LectorDeVeredicto.leer("EXTORSION", 0.9, largo)

        val exito = assertIs<RespuestaRemota.Exito>(respuesta)
        assertTrue(
            exito.veredicto.motivo.length < largo.length,
            "el motivo mide ${exito.veredicto.motivo.length} y no se recorto",
        )
        assertTrue(exito.veredicto.motivo.endsWith("..."), "un motivo recortado tiene que notarse")
    }

    @Test
    fun `recortar el motivo no cambia la clase ni la confianza`() {
        val respuesta = LectorDeVeredicto.leer("ESTAFA", 0.77, "b".repeat(400))

        val exito = assertIs<RespuestaRemota.Exito>(respuesta)
        assertEquals(Clase.ESTAFA, exito.veredicto.clase)
        assertEquals(0.77, exito.veredicto.confianza)
    }

    @Test
    fun `una frase corta no se toca`() {
        val frase = "Amenaza con hacerte dano y te pone un plazo de 24 horas"

        val respuesta = LectorDeVeredicto.leer("EXTORSION", 0.9, frase)

        assertEquals(RespuestaRemota.Exito(Veredicto(Clase.EXTORSION, 0.9, frase)), respuesta)
    }

    /** Cada motivo de fallo se le va a mostrar al usuario: no puede ir vacio. */
    @Test
    fun `cada motivo de fallo tiene una explicacion`() {
        MotivoDeFallo.entries.forEach { motivo ->
            assertEquals(true, motivo.explicacion.isNotBlank(), "el motivo $motivo quedo sin explicacion")
        }
    }
}
