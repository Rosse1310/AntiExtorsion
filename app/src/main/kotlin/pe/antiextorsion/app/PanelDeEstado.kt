// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: este archivo consulta el estado de los
// permisos de SMS y contactos y del rol de filtrado (solo lee, no los pide).
package pe.antiextorsion.app

import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import pe.antiextorsion.app.almacen.AlmacenDeConsultas
import pe.antiextorsion.app.almacen.BaseDeDatos
import pe.antiextorsion.app.almacen.DiarioDeRecepcion
import pe.antiextorsion.app.llamadas.RolDeFiltrado
import pe.antiextorsion.app.remoto.Ajustes
import pe.antiextorsion.rules.entrada.ResumenDeRecepcion
import pe.antiextorsion.rules.panel.EstadoDeDeteccion

/**
 * La cabecera del panel de inicio: el nombre de la app y tres indicadores de
 * color, uno por pieza (deteccion de SMS, clasificador, filtrado de llamadas).
 *
 * **Solo lee.** No pide permisos ni roles: eso sigue en [PanelDeDeteccion] y
 * [PanelDeLlamadas], mas abajo en la pantalla. Aqui se resume lo que esos
 * paneles ya comprueban, y nada mas.
 *
 * El verde de la deteccion sale de [EstadoDeDeteccion], que solo da ACTIVA
 * cuando un SMS llego y se termino de procesar, no con tener los permisos.
 */
internal class PanelDeEstado(private val actividad: Activity) {

    private val deteccion = indicador()
    private val clasificador = indicador()
    private val llamadas = indicador()

    /** La vista que se agrega a la pantalla. */
    internal val vista: View = LinearLayout(actividad).apply {
        orientation = LinearLayout.VERTICAL
        addView(cabecera())
        addView(deteccion, Vistas.conMargenArriba(actividad))
        addView(clasificador, Vistas.conMargenArriba(actividad, Vistas.ESPACIO_CHICO_DP))
        addView(llamadas, Vistas.conMargenArriba(actividad, Vistas.ESPACIO_CHICO_DP))
    }

    /** Vuelve a mirar las tres piezas y repinta los indicadores. */
    internal fun refrescar() {
        pintarDeteccion()
        pintarClasificador()
        pintarLlamadas()
    }

    private fun pintarDeteccion() {
        val diario = DiarioDeRecepcion(actividad)
        val permisos = PanelDeDeteccion.PERMISOS.all {
            actividad.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
        }
        val ultimoEn = diario.ultimoEn
        when (EstadoDeDeteccion.de(permisos, diario.emisiones, diario.ultimo != null)) {
            EstadoDeDeteccion.ACTIVA -> {
                val hace = ResumenDeRecepcion.hace(System.currentTimeMillis() - (ultimoEn ?: 0L))
                pintar(deteccion, actividad.getString(R.string.estado_deteccion_activa, hace), Nivel.BIEN)
            }
            EstadoDeDeteccion.ESPERANDO_SMS ->
                pintar(deteccion, actividad.getString(R.string.estado_deteccion_esperando), Nivel.AVISO)
            EstadoDeDeteccion.A_MEDIAS ->
                pintar(deteccion, actividad.getString(R.string.estado_deteccion_a_medias), Nivel.MAL)
            EstadoDeDeteccion.SIN_PERMISOS ->
                pintar(deteccion, actividad.getString(R.string.estado_deteccion_sin_permisos), Nivel.MAL)
        }
    }

    private fun pintarClasificador() {
        if (!Ajustes.hayProxy) {
            pintar(clasificador, actividad.getString(R.string.estado_clasificador_sin_configurar), Nivel.MAL)
            return
        }
        val pendientes = AlmacenDeConsultas(BaseDeDatos(actividad)).cuantas()
        if (pendientes > 0) {
            val texto = actividad.getString(R.string.estado_clasificador_pendientes, pendientes)
            pintar(clasificador, texto, Nivel.AVISO)
        } else {
            pintar(clasificador, actividad.getString(R.string.estado_clasificador_listo), Nivel.BIEN)
        }
    }

    private fun pintarLlamadas() {
        when {
            RolDeFiltrado.loTenemos(actividad) ->
                pintar(llamadas, actividad.getString(R.string.estado_llamadas_activo), Nivel.BIEN)
            RolDeFiltrado.sePuedePedir(actividad) ->
                pintar(llamadas, actividad.getString(R.string.estado_llamadas_inactivo), Nivel.AVISO)
            else ->
                pintar(llamadas, actividad.getString(R.string.estado_llamadas_no_disponible), Nivel.AVISO)
        }
    }

    private fun cabecera(): View = LinearLayout(actividad).apply {
        orientation = LinearLayout.VERTICAL
        Vistas.comoTarjeta(this, R.color.marca_fondo)
        addView(
            Vistas.texto(actividad, R.string.inicio_titulo, Vistas.TAMANO_TITULO).apply {
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(actividad.getColor(R.color.marca_texto))
                setPadding(0, 0, 0, 0)
            },
        )
        addView(
            Vistas.texto(actividad, R.string.inicio_subtitulo, Vistas.TAMANO_AVISO).apply {
                setTextColor(actividad.getColor(R.color.marca_texto))
                setPadding(0, 0, 0, 0)
            },
        )
    }

    private fun indicador(): TextView =
        Vistas.texto(actividad, tamano = Vistas.TAMANO_AVISO)

    private fun pintar(vista: TextView, texto: String, nivel: Nivel) {
        vista.text = texto
        vista.setTextColor(actividad.getColor(nivel.texto))
        Vistas.comoTarjeta(vista, nivel.fondo)
    }

    /** El color de un indicador: verde si esta bien, ambar si falta algo, rojo si no funciona. */
    private enum class Nivel(val fondo: Int, val texto: Int) {
        BIEN(R.color.bien_fondo, R.color.bien_texto),
        AVISO(R.color.aviso_fondo, R.color.aviso_texto),
        MAL(R.color.mal_fondo, R.color.mal_texto),
    }
}
