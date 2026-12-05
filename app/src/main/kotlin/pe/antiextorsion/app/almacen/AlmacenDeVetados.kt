// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: guarda numeros de telefono en el
// telefono de la persona.
package pe.antiextorsion.app.almacen

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import pe.antiextorsion.rules.Remitente

/**
 * La copia local de la lista de numeros vetados (SPEC F7).
 *
 * Existe para que el filtrado de llamadas funcione **sin conexion**: el SPEC
 * exige silenciar la llamada horas o dias despues del reporte que veto el
 * numero, y el telefono no puede preguntarle al servidor mientras suena.
 *
 * Los numeros estan en forma canonica E.164, la misma con la que los compara
 * [Remitente]. Si se guardaran como llegaron, el mismo abonado escrito de dos
 * formas seria dos numeros distintos.
 */
internal class AlmacenDeVetados(private val base: BaseDeDatos) {

    /** Si [remitente] esta en la copia local. */
    internal fun contiene(remitente: Remitente): Boolean =
        base.readableDatabase.query(
            TABLA,
            arrayOf("numero"),
            "numero = ?",
            arrayOf(remitente.clave),
            null,
            null,
            null,
            "1",
        ).use { cursor -> cursor.moveToFirst() }

    /**
     * Reemplaza la lista entera por [numeros], en una sola transaccion.
     *
     * Se reemplaza y no se va agregando porque el servidor es la fuente de
     * verdad y un veto **caduca**: un numero que ya no esta en su respuesta
     * tiene que desaparecer de aqui. Ir agregando dejaria vetados eternos.
     *
     * En una transaccion porque, si se corta en medio, la alternativa seria
     * quedarse con la lista vacia y dejar pasar llamadas que deberian estar
     * silenciadas.
     */
    internal fun reemplazar(numeros: Collection<String>, ahoraMillis: Long) {
        val escritura = base.writableDatabase
        escritura.beginTransaction()
        try {
            escritura.delete(TABLA, null, null)
            numeros.forEach { numero ->
                escritura.insert(
                    TABLA,
                    null,
                    ContentValues().apply {
                        put("numero", numero)
                        put("sincronizado_en", ahoraMillis)
                    },
                )
            }
            escritura.setTransactionSuccessful()
        } finally {
            escritura.endTransaction()
        }
    }

    /**
     * Agrega un numero suelto a la copia local.
     *
     * Existe **solo para la prueba manual** del filtrado de llamadas: vetar
     * un numero de verdad exige 3 telefonos, y el criterio C7 del SPEC pide
     * diez llamadas de prueba. Lo que se agrega aqui se borra en la siguiente
     * descarga de la lista (T11), porque [reemplazar] manda.
     *
     * Quien la llama esta detras de `BuildConfig.DEBUG`, asi que no existe en
     * una version de publicacion. No la use el codigo normal: la lista la
     * manda el servidor con [reemplazar], porque un veto caduca y aqui no hay
     * nada que lo caduque.
     */
    internal fun agregarDePrueba(remitente: Remitente, ahoraMillis: Long) {
        base.writableDatabase.insertWithOnConflict(
            TABLA,
            null,
            ContentValues().apply {
                put("numero", remitente.clave)
                put("sincronizado_en", ahoraMillis)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    /** Cuantos numeros tiene la copia local. Para la pantalla de estado. */
    internal fun cuantos(): Int =
        base.readableDatabase.query(TABLA, arrayOf("numero"), null, null, null, null, null)
            .use { cursor -> cursor.count }

    private companion object {
        const val TABLA = "vetados"
    }
}
