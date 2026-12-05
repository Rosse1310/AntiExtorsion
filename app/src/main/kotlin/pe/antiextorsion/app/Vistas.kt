package pe.antiextorsion.app

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Las tres vistas que se repiten en la pantalla, construidas en un sitio.
 *
 * No es una capa de abstraccion: es el reemplazo de copiar y pegar el mismo
 * `TextView().apply { ... }` en cada panel. La pantalla se arma con vistas de
 * Android y no con Compose por el ADR-9.
 */
internal object Vistas {

    internal fun texto(contexto: Context, recurso: Int? = null, tamano: Float): TextView =
        TextView(contexto).apply {
            if (recurso != null) {
                setText(recurso)
            }
            textSize = tamano
            setPadding(0, enPixeles(contexto, ESPACIO_DP), 0, 0)
        }

    internal fun boton(contexto: Context, recurso: Int, alPulsar: () -> Unit): Button =
        Button(contexto).apply {
            setText(recurso)
            setOnClickListener { alPulsar() }
        }

    internal fun enPixeles(contexto: Context, dp: Int): Int =
        (dp * contexto.resources.displayMetrics.density).toInt()

    /** Un fondo de color con las esquinas redondeadas, para tarjetas y avisos. */
    internal fun fondo(contexto: Context, color: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(contexto.getColor(color))
            cornerRadius = enPixeles(contexto, RADIO_DP).toFloat()
        }

    /** Pinta [vista] como tarjeta de color [fondo], con su relleno interior. */
    internal fun comoTarjeta(vista: View, fondo: Int) {
        val contexto = vista.context
        val relleno = enPixeles(contexto, RELLENO_DP)
        vista.background = fondo(contexto, fondo)
        vista.setPadding(relleno, relleno, relleno, relleno)
    }

    /** Separacion vertical entre bloques de la pantalla. */
    internal fun conMargenArriba(contexto: Context, dp: Int = ESPACIO_DP): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = enPixeles(contexto, dp) }

    internal const val MARGEN_DP: Int = 16
    internal const val TAMANO_TITULO: Float = 22f
    internal const val TAMANO_ETIQUETA: Float = 20f
    internal const val TAMANO_CUERPO: Float = 16f
    internal const val TAMANO_AVISO: Float = 13f

    internal const val TAMANO_CIFRA: Float = 28f
    internal const val ESPACIO_CHICO_DP: Int = 8

    private const val ESPACIO_DP = 12
    private const val RADIO_DP = 12
    private const val RELLENO_DP = 12
}
