package pe.antiextorsion.app.almacen

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase

/**
 * Las huellas de los mensajes por los que ya se alerto, ahora en disco.
 *
 * Es lo que arregla la debilidad conocida de la version en memoria: el
 * sistema mata el proceso de un receptor de mensajes a menudo, y con la
 * version anterior la app se olvidaba de lo visto y volvia a alertar por el
 * mismo mensaje. Esto sobrevive al reinicio del telefono.
 *
 * Guarda huellas, nunca textos.
 */
internal class AlmacenDeVistos(private val base: BaseDeDatos) {

    /** Si [huella] ya estaba registrada. */
    internal fun contiene(huella: String): Boolean =
        base.readableDatabase.query(
            TABLA,
            arrayOf("huella"),
            "huella = ?",
            arrayOf(huella),
            null,
            null,
            null,
            "1",
        ).use { cursor -> cursor.moveToFirst() }

    /**
     * Registra [huella] y poda las mas antiguas.
     *
     * El limite no es decoracion: sin el, un telefono que recibe mucho
     * acumularia huellas hasta llenar su propio almacenamiento.
     */
    internal fun registrar(huella: String, ahoraMillis: Long) {
        val escritura = base.writableDatabase
        escritura.insertWithOnConflict(
            TABLA,
            null,
            ContentValues().apply {
                put("huella", huella)
                put("visto_en", ahoraMillis)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
        escritura.execSQL(
            """
            DELETE FROM $TABLA WHERE huella NOT IN (
                SELECT huella FROM $TABLA ORDER BY visto_en DESC LIMIT $CAPACIDAD
            )
            """.trimIndent(),
        )
    }

    private companion object {
        const val TABLA = "vistos"
        const val CAPACIDAD = 2000
    }
}
