package pe.antiextorsion.app

import android.content.Context
import android.view.View
import android.widget.LinearLayout
import pe.antiextorsion.rules.Explicacion
import pe.antiextorsion.rules.remoto.MotivoDeFallo
import pe.antiextorsion.rules.remoto.Veredicto

/**
 * La parte de la pantalla que muestra el resultado de la prueba rapida: la
 * etiqueta, la confianza, el motivo que dio el modelo y el aviso de que esto
 * es una sospecha y no una acusacion.
 *
 * Desde el 2026-12-05 muestra el veredicto de la IA, el mismo que reciben los
 * SMS, y no el del motor de reglas: en una demostracion, que la prueba manual
 * y los SMS pudieran contradecirse hacia parecer que la app falla.
 */
internal class PanelDeResultado(private val contexto: Context) {

    private val etiqueta = Vistas.texto(contexto, tamano = Vistas.TAMANO_ETIQUETA)
    private val confianza = Vistas.texto(contexto, tamano = Vistas.TAMANO_CUERPO)
    private val motivo = Vistas.texto(contexto, tamano = Vistas.TAMANO_CUERPO)

    /** La vista que se agrega a la pantalla. */
    internal val vista: View = LinearLayout(contexto).apply {
        orientation = LinearLayout.VERTICAL
        addView(etiqueta)
        addView(confianza)
        addView(motivo)
        addView(Vistas.texto(contexto, R.string.detector_aviso, Vistas.TAMANO_AVISO))
    }

    /** Deja el panel como antes de analizar nada. */
    internal fun limpiar() {
        mostrarTexto(contexto.getString(R.string.detector_sin_texto))
    }

    /** Mientras se espera la respuesta del modelo. */
    internal fun analizando() {
        mostrarTexto(contexto.getString(R.string.detector_analizando))
    }

    /** Cuando no hay proxy configurado: la pantalla lo dice, no lo disimula. */
    internal fun sinClasificador() {
        mostrarTexto(contexto.getString(R.string.detector_sin_proxy))
    }

    /** Muestra el [veredicto] del modelo tal como vino. */
    internal fun mostrar(veredicto: Veredicto) {
        etiqueta.text = Explicacion.etiqueta(veredicto.clase)
        confianza.text = contexto.getString(
            R.string.detector_confianza,
            Explicacion.confianzaEnPorcentaje(veredicto.confianza),
        )
        motivo.text = if (veredicto.motivo.isBlank()) {
            contexto.getString(R.string.detector_sin_razon)
        } else {
            contexto.getString(R.string.detector_motivo, veredicto.motivo)
        }
    }

    /** No hubo veredicto. Se dice por que, sin inventar una clase. */
    internal fun fallo(motivoDeFallo: MotivoDeFallo) {
        mostrarTexto(contexto.getString(R.string.detector_fallo, motivoDeFallo.explicacion))
    }

    private fun mostrarTexto(texto: String) {
        etiqueta.text = texto
        confianza.text = ""
        motivo.text = ""
    }
}
