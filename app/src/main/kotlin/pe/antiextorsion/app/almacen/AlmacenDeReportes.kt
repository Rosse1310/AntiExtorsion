// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: guarda numeros de telefono que estan
// esperando salir hacia el servidor.
package pe.antiextorsion.app.almacen

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import pe.antiextorsion.rules.Clase
import pe.antiextorsion.rules.reporte.Reporte

/**
 * La cola de reportes que todavia no salieron (SPEC F5, caso borde de sin
 * conexion).
 *
 * Es un log durable, no una lista en memoria: el SPEC exige que un reporte
 * sobreviva a quedarse sin señal y al reinicio del telefono. Mientras el
 * reporte esta aqui, el veto de ese numero todavia no tiene este voto.
 *
 * No guarda el texto del mensaje, porque [Reporte] no lo tiene (criterio C8).
 */
internal class AlmacenDeReportes(private val base: BaseDeDatos) {

    /**
     * Encola [reporte]. Si ya estaba, no lo duplica ni reinicia sus intentos.
     *
     * `CONFLICT_IGNORE` y no `REPLACE`: el identificador del reporte sale del
     * mensaje y del dispositivo, asi que el mismo mensaje recibido dos veces
     * trae el mismo identificador. Reemplazarlo pondria los intentos a cero y
     * la espera entre reintentos volveria a empezar.
     */
    internal fun encolar(reporte: Reporte, ahoraMillis: Long) {
        base.writableDatabase.insertWithOnConflict(
            TABLA,
            null,
            ContentValues().apply {
                put("id_reporte", reporte.idReporte)
                put("numero", reporte.numero)
                put("clase", reporte.clase.name)
                put("confianza", reporte.confianza)
                put("encolado_en", ahoraMillis)
            },
            SQLiteDatabase.CONFLICT_IGNORE,
        )
    }

    /** Los reportes pendientes, los mas antiguos primero. */
    internal fun pendientes(limite: Int): List<Reporte> =
        base.readableDatabase.query(
            TABLA,
            arrayOf("id_reporte", "numero", "clase", "confianza"),
            null,
            null,
            null,
            null,
            "encolado_en ASC",
            limite.toString(),
        ).use { cursor ->
            val id = cursor.getColumnIndexOrThrow("id_reporte")
            val numero = cursor.getColumnIndexOrThrow("numero")
            val clase = cursor.getColumnIndexOrThrow("clase")
            val confianza = cursor.getColumnIndexOrThrow("confianza")

            val reportes = mutableListOf<Reporte>()
            while (cursor.moveToNext()) {
                reportes.add(
                    Reporte(
                        idReporte = cursor.getString(id),
                        numero = cursor.getString(numero),
                        clase = Clase.valueOf(cursor.getString(clase)),
                        confianza = cursor.getDouble(confianza),
                    ),
                )
            }
            reportes
        }

    /** Saca [idReporte] de la cola. Se llama cuando el servidor lo acepto. */
    internal fun entregado(idReporte: String) {
        base.writableDatabase.delete(TABLA, "id_reporte = ?", arrayOf(idReporte))
    }

    /** Suma un intento fallido, para poder espaciar los reintentos. */
    internal fun sumarIntento(idReporte: String) {
        base.writableDatabase.execSQL(
            "UPDATE $TABLA SET intentos = intentos + 1 WHERE id_reporte = ?",
            arrayOf(idReporte),
        )
    }

    /** Cuantos reportes estan esperando. Para la pantalla de estado. */
    internal fun cuantos(): Int =
        base.readableDatabase.query(TABLA, arrayOf("id_reporte"), null, null, null, null, null)
            .use { cursor -> cursor.count }

    private companion object {
        const val TABLA = "reportes_pendientes"
    }
}
