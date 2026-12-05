// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: este archivo define donde se guardan
// numeros de telefono y huellas de mensajes en el telefono de la persona.
package pe.antiextorsion.app.almacen

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * La base de datos local (SPEC F5, F7 y el caso borde de mensajes repetidos).
 *
 * **Por que SQLite del sistema y no Room.** El PLAN decia Room, y lo cambio
 * por una razon del entorno, no de gusto: este contenedor no tiene el SDK de
 * Android, asi que el modulo `app` solo lo compila el CI. Room anade un
 * procesador de anotaciones y un juego de versiones que, si quedan mal
 * cableados, fallan en un sitio donde cada intento cuesta una corrida de CI
 * entera. Son tres tablas de dos o tres columnas; lo que Room ahorra aqui es
 * texto, y lo que cuesta es riesgo que no puedo medir desde aqui.
 *
 * Si consigues el SDK y prefieres Room, el cambio queda contenido en este
 * paquete: el resto de la app habla con los tres almacenes, no con SQL.
 *
 * **Que se guarda y que no.** Huellas de mensajes, nunca sus textos. Numeros
 * vetados, que vienen del servidor. Y los reportes que estan esperando salir,
 * que tampoco llevan texto.
 *
 * **La excepcion, desde la version 2:** `consultas_pendientes` si guarda
 * texto, el anonimizado, junto con el numero del remitente. Es lo que permite
 * volver a preguntar cuando no habia red (C13). El motivo completo y lo que se
 * hizo para acotarlo estan en [AlmacenDeConsultas].
 */
internal class BaseDeDatos(contexto: Context) :
    SQLiteOpenHelper(contexto, NOMBRE, null, VERSION) {

    override fun onCreate(base: SQLiteDatabase) {
        base.execSQL(
            """
            CREATE TABLE vistos (
                huella TEXT PRIMARY KEY,
                visto_en INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        base.execSQL("CREATE INDEX vistos_por_fecha ON vistos (visto_en)")

        base.execSQL(
            """
            CREATE TABLE vetados (
                numero TEXT PRIMARY KEY,
                sincronizado_en INTEGER NOT NULL
            )
            """.trimIndent(),
        )

        base.execSQL(
            """
            CREATE TABLE reportes_pendientes (
                id_reporte TEXT PRIMARY KEY,
                numero TEXT NOT NULL,
                clase TEXT NOT NULL,
                confianza REAL NOT NULL,
                encolado_en INTEGER NOT NULL,
                intentos INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )

        crearConsultasPendientes(base)
    }

    /**
     * La cola de consultas al clasificador remoto (version 2, tarea T24).
     *
     * **Es la unica tabla de esta base que guarda texto**, y guarda tambien el
     * numero del remitente en la misma fila. El motivo esta escrito en
     * [AlmacenDeConsultas]: reintentar es volver a preguntar, y para preguntar
     * hay que tener que preguntar. El texto que se guarda es el anonimizado.
     *
     * Esta en su propio metodo porque corre dos veces: al crear la base en un
     * telefono nuevo y al migrar la de un telefono que ya tenia la version 1.
     */
    private fun crearConsultasPendientes(base: SQLiteDatabase) {
        base.execSQL(
            """
            CREATE TABLE consultas_pendientes (
                huella TEXT PRIMARY KEY,
                clave_remitente TEXT NOT NULL,
                texto_anonimizado TEXT NOT NULL,
                encolado_en INTEGER NOT NULL,
                intentos INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        base.execSQL(
            "CREATE INDEX consultas_por_fecha ON consultas_pendientes (encolado_en)",
        )
    }

    /**
     * Migra la base sin tocar lo que ya hay dentro.
     *
     * **No recrea nada.** `reportes_pendientes` puede tener reportes que aun no
     * salieron, y borrarlos seria perder votos de veto sin que nadie se entere.
     * Cada salto de version agrega lo suyo y nada mas.
     *
     * Sigue fallando a proposito ante un salto que nadie escribio: un telefono
     * con una base de una version futura es un telefono donde alguien instalo
     * una version mas nueva y volvio atras, y seguir adelante a ciegas haria
     * que la app escribiera en tablas que no conoce.
     *
     * De la 1 a la 2: la cola de consultas al clasificador remoto (T24). No
     * hay dato que convertir, porque la tabla no existia.
     */
    override fun onUpgrade(base: SQLiteDatabase, desde: Int, hasta: Int) {
        require(desde in 1 until hasta && hasta <= VERSION) {
            "no hay migracion de la base local de $desde a $hasta"
        }
        if (desde < 2) {
            crearConsultasPendientes(base)
        }
    }

    /**
     * Bajar de version no se soporta, y falla en vez de recrear la base.
     * Recrearla borraria reportes sin enviar y la copia local de la lista
     * vetada, que es la que hace funcionar el filtrado de llamadas sin red.
     */
    override fun onDowngrade(base: SQLiteDatabase, desde: Int, hasta: Int) {
        error(
            "la base local es de la version $desde y esta app espera la $hasta; " +
                "no se recrea sola porque hay reportes sin enviar dentro",
        )
    }

    internal companion object {
        const val NOMBRE = "antiextorsion.db"
        const val VERSION = 2
    }
}
