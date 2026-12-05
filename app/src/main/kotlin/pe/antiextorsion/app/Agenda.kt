// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: este archivo lee los contactos del
// telefono. Toca permisos y datos personales de terceros.
package pe.antiextorsion.app

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.util.Log
import pe.antiextorsion.rules.Remitente

/**
 * Pregunta si un numero esta en los contactos del telefono.
 *
 * Desde el 2026-11-28 solo lo usa el filtrado de llamadas (SPEC F8): un
 * contacto siempre suena aunque este vetado. Los SMS de contactos ya no se
 * excluyen del analisis.
 *
 * No guarda nada, no copia la agenda y no la recorre: consulta un numero
 * concreto y se queda con un solo dato, si hay coincidencia o no.
 *
 * **Decision:** si no se puede leer la agenda, por permiso revocado o por un
 * error del proveedor, se responde que el numero **no** esta en ella. Solo
 * importa si ademas el numero esta vetado: entonces la llamada se silencia,
 * pero queda como perdida en el registro y se puede devolver.
 *
 * **Al registrar el fallo no se escribe la excepcion**, solo su tipo: el
 * mensaje de una excepcion del proveedor de contactos puede llevar la
 * direccion de la consulta, y esa direccion lleva el numero de telefono.
 */
public class Agenda(private val contexto: Context) {

    /** Si [remitente] esta en los contactos del telefono. */
    @Suppress("SwallowedException")
    public fun contiene(remitente: Remitente): Boolean =
        try {
            hayCoincidencia(remitente.clave)
        } catch (falta: SecurityException) {
            Log.w(ETIQUETA, "no se pudo leer la agenda (${falta.javaClass.simpleName}); se toma como no guardado")
            false
        } catch (fallo: IllegalStateException) {
            Log.w(ETIQUETA, "fallo el proveedor de contactos (${fallo.javaClass.simpleName}); se toma como no guardado")
            false
        }

    private fun hayCoincidencia(numero: String): Boolean {
        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(numero),
        )
        return contexto.contentResolver.query(
            uri,
            arrayOf(ContactsContract.PhoneLookup._ID),
            null,
            null,
            null,
        ).use { cursor -> cursor != null && cursor.moveToFirst() }
    }

    private companion object {
        const val ETIQUETA = "Agenda"
    }
}
