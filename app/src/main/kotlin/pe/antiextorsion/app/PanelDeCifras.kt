package pe.antiextorsion.app

import android.app.Activity
import android.graphics.Typeface
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import pe.antiextorsion.app.almacen.AlmacenDeReportes
import pe.antiextorsion.app.almacen.AlmacenDeVetados
import pe.antiextorsion.app.almacen.BaseDeDatos
import pe.antiextorsion.app.almacen.ContadorDeVeredictos
import pe.antiextorsion.app.remoto.Ajustes
import pe.antiextorsion.app.remoto.TrabajoDeSincronizacion
import pe.antiextorsion.rules.Clase
import pe.antiextorsion.rules.entrada.ResumenDeRecepcion
import pe.antiextorsion.rules.panel.ConteoDeVeredictos

/**
 * Las cifras del panel de inicio: cuantos SMS clasifico la IA, cuantos en cada
 * clase, una barra con la proporcion y cuantos numeros tiene la lista local de
 * vetados.
 *
 * **Todo sale de datos que la app guarda de verdad.** Las cuentas por clase
 * vienen de [ContadorDeVeredictos], que suma un veredicto por cada mensaje
 * clasificado. De la lista vetada se dice **cuando se descargo por ultima
 * vez**, que es lo que se comprobo, y no "esta al dia", que no se sabe.
 */
internal class PanelDeCifras(private val actividad: Activity) {

    private val total = cifra(R.color.neutro_texto)
    private val extorsion = cifra(R.color.extorsion_texto)
    private val estafa = cifra(R.color.estafa_texto)
    private val normal = cifra(R.color.normal_texto)
    private val barra = LinearLayout(actividad).apply {
        orientation = LinearLayout.HORIZONTAL
        background = Vistas.fondo(actividad, R.color.neutro_barra)
        clipToOutline = true
    }
    private val sinCifras = Vistas.texto(actividad, R.string.inicio_sin_cifras, Vistas.TAMANO_AVISO)
    private val vetados = Vistas.texto(actividad, tamano = Vistas.TAMANO_CUERPO)
    private val avisoDeLista = Vistas.texto(actividad, tamano = Vistas.TAMANO_AVISO)
    private val reportesPendientes = Vistas.texto(actividad, tamano = Vistas.TAMANO_AVISO)

    /** La vista que se agrega a la pantalla. */
    internal val vista: View = LinearLayout(actividad).apply {
        orientation = LinearLayout.VERTICAL
        addView(Vistas.texto(actividad, R.string.inicio_cifras, Vistas.TAMANO_AVISO))
        addView(
            fila(tarjeta(R.string.inicio_total, total, R.color.neutro_fondo),
                tarjeta(R.string.inicio_extorsion, extorsion, R.color.extorsion_fondo)),
            Vistas.conMargenArriba(actividad, Vistas.ESPACIO_CHICO_DP),
        )
        addView(
            fila(tarjeta(R.string.inicio_estafa, estafa, R.color.estafa_fondo),
                tarjeta(R.string.inicio_normal, normal, R.color.normal_fondo)),
            Vistas.conMargenArriba(actividad, Vistas.ESPACIO_CHICO_DP),
        )
        addView(
            barra,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                Vistas.enPixeles(actividad, ALTO_BARRA_DP),
            ).apply { topMargin = Vistas.enPixeles(actividad, Vistas.ESPACIO_CHICO_DP) },
        )
        addView(sinCifras)
        addView(tarjetaDeVetados(), Vistas.conMargenArriba(actividad))
    }

    /** Vuelve a leer las cuentas y la lista local, y repinta. */
    internal fun refrescar() {
        val conteo = ContadorDeVeredictos(actividad).leer()
        total.text = conteo.total.toString()
        extorsion.text = conteo.extorsion.toString()
        estafa.text = conteo.estafa.toString()
        normal.text = conteo.otro.toString()
        pintarBarra(conteo)
        sinCifras.visibility = if (conteo.total == 0) View.VISIBLE else View.GONE
        val base = BaseDeDatos(actividad)
        val enLista = AlmacenDeVetados(base).cuantos()
        vetados.text = actividad.resources.getQuantityString(R.plurals.inicio_vetados, enLista, enLista)
        avisoDeLista.text = avisoDeLaLista()
        val pendientes = AlmacenDeReportes(base).cuantos()
        reportesPendientes.text = actividad.resources
            .getQuantityString(R.plurals.inicio_reportes_pendientes, pendientes, pendientes)
        reportesPendientes.visibility = if (pendientes > 0) View.VISIBLE else View.GONE
    }

    private fun avisoDeLaLista(): String {
        val ultima = TrabajoDeSincronizacion.ultimaDescarga(actividad)
        return when {
            !Ajustes.hayServidor -> actividad.getString(R.string.inicio_vetados_sin_servidor)
            ultima == null -> actividad.getString(R.string.inicio_vetados_nunca)
            else -> actividad.getString(
                R.string.inicio_vetados_descargada,
                ResumenDeRecepcion.hace(System.currentTimeMillis() - ultima),
            )
        }
    }

    private fun pintarBarra(conteo: ConteoDeVeredictos) {
        barra.removeAllViews()
        if (conteo.total == 0) return
        listOf(
            Clase.EXTORSION to R.color.extorsion_barra,
            Clase.ESTAFA to R.color.estafa_barra,
            Clase.OTRO to R.color.normal_barra,
        ).forEach { (clase, color) ->
            val peso = conteo.porcentaje(clase)
            if (peso > 0) {
                val trozo = View(actividad).apply { setBackgroundColor(actividad.getColor(color)) }
                barra.addView(
                    trozo,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, peso.toFloat()),
                )
            }
        }
    }

    private fun tarjetaDeVetados(): View = LinearLayout(actividad).apply {
        orientation = LinearLayout.VERTICAL
        Vistas.comoTarjeta(this, R.color.neutro_fondo)
        addView(vetados.apply { setPadding(0, 0, 0, 0) })
        addView(avisoDeLista)
        addView(reportesPendientes)
    }

    private fun cifra(color: Int): TextView =
        Vistas.texto(actividad, tamano = Vistas.TAMANO_CIFRA).apply {
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(actividad.getColor(color))
            setPadding(0, 0, 0, 0)
        }

    private fun tarjeta(etiqueta: Int, valor: TextView, fondo: Int): View =
        LinearLayout(actividad).apply {
            orientation = LinearLayout.VERTICAL
            Vistas.comoTarjeta(this, fondo)
            addView(
                Vistas.texto(actividad, etiqueta, Vistas.TAMANO_AVISO).apply {
                    setTextColor(valor.currentTextColor)
                    setPadding(0, 0, 0, 0)
                },
            )
            addView(valor)
        }

    private fun fila(izquierda: View, derecha: View): View =
        LinearLayout(actividad).apply {
            orientation = LinearLayout.HORIZONTAL
            val hueco = Vistas.enPixeles(actividad, Vistas.ESPACIO_CHICO_DP)
            addView(izquierda, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(
                derecha,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { marginStart = hueco },
            )
        }

    private companion object {
        const val ALTO_BARRA_DP = 10
    }
}
