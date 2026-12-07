// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: este archivo pide los permisos de SMS
// y de contactos.
package pe.antiextorsion.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.view.View
import android.widget.LinearLayout
import pe.antiextorsion.app.almacen.AlmacenDeConsultas
import pe.antiextorsion.app.almacen.BaseDeDatos
import pe.antiextorsion.app.almacen.DiarioDeRecepcion
import pe.antiextorsion.app.remoto.Ajustes
import pe.antiextorsion.rules.entrada.ResumenDeRecepcion
import pe.antiextorsion.rules.panel.EstadoDeDeteccion

/**
 * La parte de la pantalla que enciende la deteccion automatica: dice si esta
 * activa y, si no, pide los dos permisos que necesita.
 *
 * Es un trozo de la tarea T14 hecho antes de tiempo, y esta porque sin el la
 * recepcion de SMS de T6 no se puede ver funcionar en un telefono: el sistema
 * no entrega ningun SMS a una app que no tiene el permiso concedido.
 */
internal class PanelDeDeteccion(private val actividad: Activity) {

    private val estado = Vistas.texto(actividad, tamano = Vistas.TAMANO_CUERPO)
    private val recibidos = Vistas.texto(actividad, tamano = Vistas.TAMANO_AVISO)
    private val clasificador = Vistas.texto(actividad, tamano = Vistas.TAMANO_AVISO)
    private val activar = Vistas.boton(actividad, R.string.detector_activar_deteccion) {
        actividad.requestPermissions(PERMISOS, CODIGO_DE_PERMISOS)
    }

    /** La vista que se agrega a la pantalla. */
    internal val vista: View = LinearLayout(actividad).apply {
        orientation = LinearLayout.VERTICAL
        addView(estado)
        addView(recibidos)
        addView(clasificador)
        addView(activar)
    }

    /**
     * Vuelve a mirar los permisos y lo que ha recibido la app, y lo dice.
     *
     * Las dos cosas se dicen por separado porque son distintas, y confundirlas
     * fue un error que costo una noche de pruebas: tener los permisos no
     * garantiza que el sistema le entregue un solo SMS a la app. El telefono
     * puede tener la app dormida, el permiso restringido por venir de fuera de
     * la tienda, o no estar entregando nada por cualquier otro motivo. La
     * segunda linea es la unica que dice la verdad sobre eso.
     */
    internal fun refrescar() {
        val concedidos = PERMISOS.all {
            actividad.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
        }
        val diario = DiarioDeRecepcion(actividad)

        // Con los permisos ya concedidos el boton no hace nada, y un boton que
        // siempre dice "Activar" hace creer que falta activar algo. Se oculta,
        // y vuelve a aparecer solo si se revoca un permiso.
        activar.visibility = if (concedidos) View.GONE else View.VISIBLE

        // La misma regla que el indicador de arriba (PanelDeEstado). Antes esta
        // linea solo miraba los permisos y, con ellos concedidos, seguia
        // diciendo que faltaba que llegaran SMS aunque ya llegaban: las dos
        // partes de la pantalla se contradecian (visto en el Xiaomi el
        // 2026-12-06).
        estado.setText(
            when (EstadoDeDeteccion.de(concedidos, diario.emisiones, diario.ultimo != null)) {
                EstadoDeDeteccion.SIN_PERMISOS -> R.string.detector_permisos_faltan
                EstadoDeDeteccion.ESPERANDO_SMS -> R.string.detector_permisos_concedidos
                EstadoDeDeteccion.A_MEDIAS -> R.string.detector_sms_a_medias
                EstadoDeDeteccion.ACTIVA -> R.string.detector_sms_entregados
            },
        )

        val hace = diario.ultimoEn?.let { System.currentTimeMillis() - it }
        recibidos.text = actividad.getString(
            R.string.detector_mensajes_recibidos,
            ResumenDeRecepcion.texto(diario.emisiones, hace, diario.ultimo),
        )

        clasificador.text = textoDelClasificador()
    }

    /**
     * La tercera linea: si hay clasificador remoto y cuantos mensajes esperan.
     *
     * Esta aqui por la regla que este proyecto ya pago una vez: una pantalla no
     * debe afirmar lo que no ha comprobado. Con los permisos concedidos y sin
     * proxy configurado, la app recibe los SMS y no los clasifica, y las dos
     * lineas de arriba se verian bien. Esta lo dice.
     *
     * La cuenta es una consulta de una columna sobre una tabla con tope de 200
     * filas, en el hilo principal. Es lo mismo que ya hace la linea anterior
     * con las preferencias; si alguna vez se nota, se mueve a un hilo.
     */
    private fun textoDelClasificador(): String {
        if (!Ajustes.hayProxy) {
            return actividad.getString(R.string.detector_clasificador_sin_configurar)
        }
        val pendientes = AlmacenDeConsultas(BaseDeDatos(actividad)).cuantas()
        val listo = actividad.getString(R.string.detector_clasificador_listo)
        return if (pendientes == 0) {
            listo
        } else {
            listo + "\n" + actividad.getString(R.string.detector_consultas_pendientes, pendientes)
        }
    }

    internal companion object {
        /**
         * Los permisos de la deteccion automatica, y ninguno mas. RECEIVE_SMS
         * para que el sistema entregue los mensajes entrantes (SPEC F1),
         * READ_CONTACTS para el filtrado de llamadas, que deja pasar a los
         * contactos (SPEC F8), y el de notificar donde hace falta. OJO: los
         * mensajes de la agenda SI se analizan desde el 2026-11-28.
         *
         * POST_NOTIFICATIONS solo existe desde Android 13. Pedirlo en un
         * telefono anterior no lo concede: el sistema trata un permiso que no
         * conoce como denegado, y la pantalla se quedaria diciendo
         * "deteccion inactiva" para siempre. El telefono de prueba del SPEC,
         * un Galaxy A31, tiene Android 11, asi que este caso es el suyo.
         */
        internal val PERMISOS: Array<String> = buildList {
            add(Manifest.permission.RECEIVE_SMS)
            add(Manifest.permission.READ_CONTACTS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()

        internal const val CODIGO_DE_PERMISOS: Int = 1
    }
}
