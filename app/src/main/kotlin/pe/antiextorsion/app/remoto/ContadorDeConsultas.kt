package pe.antiextorsion.app.remoto

import android.content.Context
import pe.antiextorsion.rules.remoto.EstadoDelTope
import pe.antiextorsion.rules.remoto.TopeDiario

/**
 * El contador de consultas del dia, guardado en el telefono (SPEC F2).
 *
 * **No manda nada a ningun sitio.** Es una cuenta y una fecha en las
 * preferencias privadas de la app. La decision de permitir o no esta en
 * [TopeDiario], que es una funcion pura y se prueba en la JVM; aqui solo esta
 * leer y escribir, que es lo que no se puede probar sin telefono.
 *
 * Se guarda el dia junto a la cuenta porque sin el dia no hay forma de saber
 * si la cuenta es de hoy. Guardar una marca de tiempo exacta diria a que hora
 * usa el telefono la persona, y para esto basta el dia.
 */
internal class ContadorDeConsultas(contexto: Context) {

    private val preferencias =
        contexto.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)

    /**
     * Pide permiso para una consulta y deja el contador al dia.
     *
     * @param hoy el dia de hoy, en dias desde la epoca.
     * @return si la consulta puede salir del telefono.
     */
    internal fun pedirPermiso(hoy: Long, tope: Int = TopeDiario.POR_DEFECTO): Boolean {
        val estado: EstadoDelTope = TopeDiario.pedir(
            diaGuardado = preferencias.getLong(CLAVE_DIA, DIA_SIN_GUARDAR),
            consultasGuardadas = preferencias.getInt(CLAVE_CONSULTAS, 0),
            hoy = hoy,
            tope = tope,
        )
        preferencias.edit()
            .putLong(CLAVE_DIA, estado.dia)
            .putInt(CLAVE_CONSULTAS, estado.consultas)
            .apply()
        return estado.permitida
    }

    /** Cuantas consultas se han hecho hoy, para la pantalla de estado. */
    internal fun consultasDe(hoy: Long): Int =
        if (preferencias.getLong(CLAVE_DIA, DIA_SIN_GUARDAR) == hoy) {
            preferencias.getInt(CLAVE_CONSULTAS, 0)
        } else {
            0
        }

    private companion object {
        const val ARCHIVO = "tope_de_consultas"
        const val CLAVE_DIA = "dia"
        const val CLAVE_CONSULTAS = "consultas"

        /** Un dia que no puede ser hoy, para que un contador vacio cuente como dia nuevo. */
        const val DIA_SIN_GUARDAR = -1L
    }
}
