package pe.antiextorsion.app

import android.app.Activity
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import pe.antiextorsion.app.almacen.AlmacenDeVetados
import pe.antiextorsion.app.almacen.BaseDeDatos
import pe.antiextorsion.app.llamadas.RolDeFiltrado
import pe.antiextorsion.rules.Remitente

/**
 * La parte de la pantalla que enciende el filtrado de llamadas: dice si la app
 * tiene el rol del sistema, lo pide si no, y dice cuantos numeros tiene la
 * copia local de la lista de vetados.
 *
 * El numero esta a la vista por honestidad: mientras la sincronizacion con el
 * servidor no exista, la lista local esta vacia y ninguna llamada se va a
 * silenciar. Sin ese dato, la pantalla diria "filtrado activo" y la persona
 * creeria que la protege algo que todavia no tiene datos.
 *
 * En la version de prueba, y solo en ella, hay un campo para meter un numero
 * a mano en la lista local. Sin el, el criterio C7 del SPEC, que pide diez
 * llamadas de prueba, no se puede comprobar hasta que exista el servidor.
 */
internal class PanelDeLlamadas(private val actividad: Activity) {

    private val estado = Vistas.texto(actividad, tamano = Vistas.TAMANO_CUERPO)
    private val lista = Vistas.texto(actividad, tamano = Vistas.TAMANO_AVISO)
    private val activar = Vistas.boton(actividad, R.string.llamadas_activar) {
        RolDeFiltrado.pedir(actividad, CODIGO_DEL_ROL)
    }

    /** La vista que se agrega a la pantalla. */
    internal val vista: View = LinearLayout(actividad).apply {
        orientation = LinearLayout.VERTICAL
        addView(estado)
        addView(lista)
        addView(activar)
        if (BuildConfig.DEBUG) {
            addView(Vistas.texto(actividad, R.string.llamadas_prueba_aviso, Vistas.TAMANO_AVISO))
            addView(campoDePrueba())
        }
    }

    /** Vuelve a mirar el rol y la lista local, y lo dice en pantalla. */
    internal fun refrescar() {
        val loTenemos = RolDeFiltrado.loTenemos(actividad)
        val sePuedePedir = RolDeFiltrado.sePuedePedir(actividad)
        estado.setText(
            when {
                loTenemos -> R.string.llamadas_activo
                sePuedePedir -> R.string.llamadas_inactivo
                else -> R.string.llamadas_no_disponible
            },
        )
        // El boton solo aparece cuando pedir el rol sirve de algo: si ya lo
        // tenemos, o si este telefono no lo ofrece, pulsarlo no hace nada y
        // solo confunde. Vuelve a aparecer si la persona quita el rol.
        activar.visibility = if (!loTenemos && sePuedePedir) View.VISIBLE else View.GONE
        lista.text = actividad.getString(
            R.string.llamadas_lista_local,
            AlmacenDeVetados(BaseDeDatos(actividad)).cuantos(),
        )
    }

    /**
     * El campo de la version de prueba. Solo acepta un numero que se pueda
     * vetar, es decir un movil peruano normalizado: el resto no se compara
     * nunca con la lista, asi que meterlo no probaria nada.
     */
    private fun campoDePrueba(): View {
        val entrada = EditText(actividad).apply {
            setHint(R.string.llamadas_prueba_pista)
            inputType = InputType.TYPE_CLASS_PHONE
        }
        val boton = Vistas.boton(actividad, R.string.llamadas_prueba_vetar) {
            val remitente = Remitente.desde(entrada.text.toString())
            if (remitente.esReportable) {
                AlmacenDeVetados(BaseDeDatos(actividad))
                    .agregarDePrueba(remitente, System.currentTimeMillis())
                entrada.text = null
            }
            refrescar()
        }
        return LinearLayout(actividad).apply {
            orientation = LinearLayout.VERTICAL
            addView(entrada)
            addView(boton)
        }
    }

    internal companion object {
        internal const val CODIGO_DEL_ROL: Int = 2
    }
}
