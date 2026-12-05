// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: este archivo define el identificador
// con el que el telefono se presenta ante el servidor.
package pe.antiextorsion.app.almacen

import android.content.Context
import java.util.UUID

/**
 * El identificador de este telefono para el servidor (SPEC F6: un voto por
 * dispositivo).
 *
 * **Es un UUID que genera la app la primera vez, y nada mas.** No es el IMEI,
 * ni el Android ID, ni el numero de telefono, ni nada que identifique a la
 * persona o al aparato. Eso es deliberado: el servidor necesita distinguir
 * tres dispositivos para contar tres votos, y para eso le basta con tres
 * identificadores distintos. Saber *cuales* son no le aporta nada y sí
 * convertiria la base de reportes en un registro de quien recibe que.
 *
 * Se borra si la persona desinstala la app o borra sus datos, y entonces el
 * telefono es un dispositivo nuevo para el servidor. Es el precio correcto:
 * un identificador que sobreviviera a eso seria, justamente, un identificador
 * del aparato.
 */
internal class IdentidadDelDispositivo(contexto: Context) {

    private val preferencias =
        contexto.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)

    /** El identificador de este telefono. Se genera la primera vez. */
    internal val uuid: String
        get() = preferencias.getString(CLAVE, null) ?: generar()

    private fun generar(): String {
        val nuevo = UUID.randomUUID().toString()
        preferencias.edit().putString(CLAVE, nuevo).apply()
        return nuevo
    }

    private companion object {
        const val ARCHIVO = "identidad"
        const val CLAVE = "dispositivo"
    }
}
