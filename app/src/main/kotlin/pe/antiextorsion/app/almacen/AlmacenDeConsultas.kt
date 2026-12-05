// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Era la mas importante de este paquete:
// esta tabla guarda, juntos, el numero de un remitente y el texto de su
// mensaje. Ningun otro almacen de esta app guarda texto.
package pe.antiextorsion.app.almacen

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase

/** Una consulta que todavia no obtuvo veredicto. */
internal data class ConsultaPendiente(
    val huella: String,
    val claveRemitente: String,
    val texto: String,
    val intentos: Int,
)

/**
 * La cola de consultas que no obtuvieron veredicto (SPEC C13, tarea T24).
 *
 * **Por que guarda el texto, cuando el resto de la app no lo guarda.** Porque
 * reintentar es volver a preguntar, y para volver a preguntar hay que tener
 * que preguntar. Y hay que guardar tambien el numero, porque la alerta que
 * saldra cuando el veredicto llegue tiene que decir de quien es el mensaje. No
 * hay forma de tener C13 sin esto; la alternativa es perder los mensajes que
 * llegaron sin red, que es justamente el caso que el SPEC no acepta.
 *
 * Lo que si se puede acotar, y se acota:
 *
 *  - Se guarda el texto **ya anonimizado**, el mismo que saldria a la red. Los
 *    telefonos y las cuentas que el anonimizador tapa no llegan a esta tabla.
 *  - Vive en el almacenamiento privado de la app, que otra app no puede leer.
 *    El sistema ya guarda el SMS original en su propia base, asi que esto no
 *    crea una copia de algo que no existiera en el telefono.
 *  - **Se borra en cuanto hay veredicto**, no al final del dia.
 *  - Tiene tope de filas y tope de intentos. Una cola sin tope es una copia
 *    permanente de los mensajes de la persona esperando a que alguien la mire.
 *
 * `CONFLICT_IGNORE` y no `REPLACE`, por lo mismo que en [AlmacenDeReportes]: la
 * huella es numero mas texto, asi que el mismo mensaje trae la misma huella, y
 * reemplazar pondria los intentos a cero y el reintento no avanzaria nunca.
 * Eso es la idempotencia que pide T24.
 */
internal class AlmacenDeConsultas(private val base: BaseDeDatos) {

    /** Encola la consulta. Si ya estaba, no la duplica ni reinicia sus intentos. */
    internal fun encolar(
        huella: String,
        claveRemitente: String,
        texto: String,
        ahoraMillis: Long,
    ) {
        val escritura = base.writableDatabase
        escritura.insertWithOnConflict(
            TABLA,
            null,
            ContentValues().apply {
                put("huella", huella)
                put("clave_remitente", claveRemitente)
                put("texto_anonimizado", texto)
                put("encolado_en", ahoraMillis)
            },
            SQLiteDatabase.CONFLICT_IGNORE,
        )
        escritura.execSQL(
            """
            DELETE FROM $TABLA WHERE huella NOT IN (
                SELECT huella FROM $TABLA ORDER BY encolado_en DESC LIMIT $CAPACIDAD
            )
            """.trimIndent(),
        )
    }

    /** Las consultas pendientes, las mas antiguas primero. */
    internal fun pendientes(limite: Int): List<ConsultaPendiente> =
        base.readableDatabase.query(
            TABLA,
            arrayOf("huella", "clave_remitente", "texto_anonimizado", "intentos"),
            null,
            null,
            null,
            null,
            "encolado_en ASC",
            limite.toString(),
        ).use { cursor ->
            val huella = cursor.getColumnIndexOrThrow("huella")
            val remitente = cursor.getColumnIndexOrThrow("clave_remitente")
            val texto = cursor.getColumnIndexOrThrow("texto_anonimizado")
            val intentos = cursor.getColumnIndexOrThrow("intentos")

            val consultas = mutableListOf<ConsultaPendiente>()
            while (cursor.moveToNext()) {
                consultas.add(
                    ConsultaPendiente(
                        huella = cursor.getString(huella),
                        claveRemitente = cursor.getString(remitente),
                        texto = cursor.getString(texto),
                        intentos = cursor.getInt(intentos),
                    ),
                )
            }
            consultas
        }

    /** Saca la consulta de la cola. Se llama en cuanto hay veredicto. */
    internal fun resuelta(huella: String) {
        base.writableDatabase.delete(TABLA, "huella = ?", arrayOf(huella))
    }

    /** Suma un intento fallido. */
    internal fun sumarIntento(huella: String) {
        base.writableDatabase.execSQL(
            "UPDATE $TABLA SET intentos = intentos + 1 WHERE huella = ?",
            arrayOf(huella),
        )
    }

    /** Cuantas consultas estan esperando. Para la pantalla de estado. */
    internal fun cuantas(): Int =
        base.readableDatabase.query(TABLA, arrayOf("huella"), null, null, null, null, null)
            .use { cursor -> cursor.count }

    internal companion object {
        const val TABLA = "consultas_pendientes"

        /**
         * Tope de filas. Mas bajo que el de los vistos a proposito: aqui cada
         * fila lleva texto, y los vistos solo llevan huellas.
         */
        const val CAPACIDAD = 200

        /**
         * Cuantas veces se reintenta antes de rendirse.
         *
         * **Lo que pasa al rendirse es un falso negativo**, y conviene decirlo
         * con esa palabra: un mensaje que quiza era extorsion se queda sin
         * clasificar y la persona no se entera. El tope existe igual porque sin
         * el la cola nunca se vacia, y una consulta que fallo ocho veces con
         * red disponible no va a dejar de fallar a la novena. Si esto se ve en
         * la practica, lo que hay que arreglar es la causa, no subir el tope.
         */
        const val MAXIMO_DE_INTENTOS = 8
    }
}
