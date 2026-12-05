package pe.antiextorsion.rules.eventos

import org.junit.jupiter.api.Test
import kotlin.reflect.full.memberProperties
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * Guardia de privacidad sobre la jerarquia de eventos.
 *
 * El SPEC es tajante: el texto del SMS no sale del telefono en modo automatico
 * (F1, F5), y solo sale cuando el usuario pulsa una correccion (F4). Si manana
 * alguien agrega el texto a un evento que viaja al servidor, C8 se rompe en
 * silencio y nadie se entera hasta que sea tarde.
 *
 * Esta prueba enumera los eventos que pueden llevar el texto. Agregarlo a
 * cualquier otro la hace fallar y obliga a justificarlo.
 */
class PrivacidadDeLosEventosTest {
    @Test
    fun `solo dos eventos pueden llevar el texto del mensaje`() {
        val conTexto = EventoDominio::class.sealedSubclasses
            .filter { clase -> clase.memberProperties.any { it.name == "texto" } }
            .mapNotNullTo(mutableSetOf<String>()) { it.simpleName }

        assertEquals(
            setOf("SmsRecibido", "CorreccionEnviada"),
            conTexto,
            "SmsRecibido lo necesita para clasificar y no sale del telefono. " +
                "CorreccionEnviada lo lleva porque el usuario pulso la correccion. " +
                "Ningun otro evento puede llevarlo.",
        )
    }

    @Test
    fun `el evento del veredicto del modelo no lleva el texto`() {
        // El camino normal pasa por MensajeAnalizado desde el 2026-11-28. Si
        // alguien le agrega el texto para "tenerlo a mano", el texto empieza a
        // viajar por toda la cadena de manejadores.
        val propiedades = EventoDominio.MensajeAnalizado::class.memberProperties.map { it.name }

        assertFalse("texto" in propiedades)
    }

    @Test
    fun `el evento de reporte automatico no lleva el texto`() {
        // C8 del SPEC: el cuerpo de la peticion de reporte no contiene el
        // texto del SMS. Esta prueba cubre la mitad del camino.
        val propiedades = EventoDominio.ReporteEncolado::class.memberProperties.map { it.name }

        assertFalse("texto" in propiedades)
    }
}
