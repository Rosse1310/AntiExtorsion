package pe.antiextorsion.app.almacen

import android.content.Context

/**
 * Lleva la cuenta de las veces que el sistema ha despertado al receptor de
 * SMS, y de que se hizo con el ultimo mensaje.
 *
 * Existe por un fallo real: en un Galaxy A31 con los permisos concedidos no
 * llego a analizarse ningun SMS, y desde la app no habia forma de saber si el
 * receptor no se disparaba, si el mensaje se descartaba, o si se clasificaba
 * como normal. Hacia falta un cable y `adb logcat` para distinguir tres casos
 * que la persona tiene derecho a ver en su propia pantalla.
 *
 * La cuenta se guarda aparte del resultado a proposito. Si hay emisiones pero
 * no hay resultado, el receptor se desperto y algo fallo por el camino, y eso
 * es un diagnostico distinto de que no se despierte nunca.
 *
 * **No guarda el texto de los mensajes**, igual que todo lo demas en esta app:
 * solo un resumen de una linea con la clase y las senales.
 */
internal class DiarioDeRecepcion(contexto: Context) {

    private val preferencias =
        contexto.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)

    /** Cuantas veces se ha despertado el receptor desde la instalacion. */
    internal val emisiones: Int
        get() = preferencias.getInt(CLAVE_EMISIONES, 0)

    /** Que se hizo con el ultimo mensaje, o `null` si todavia no hay ninguno. */
    internal val ultimo: String?
        get() = preferencias.getString(CLAVE_ULTIMO, null)

    /** Cuando fue, en milisegundos del reloj del sistema, o `null`. */
    internal val ultimoEn: Long?
        get() = preferencias.getLong(CLAVE_ULTIMO_EN, 0).takeIf { it > 0 }

    /** Anota que el sistema desperto al receptor. Se llama lo primero. */
    internal fun anotarEmision() {
        preferencias.edit().putInt(CLAVE_EMISIONES, emisiones + 1).apply()
    }

    /** Anota que se hizo con el mensaje, una vez se sabe. */
    internal fun anotarResultado(resultado: String, ahoraMillis: Long) {
        preferencias.edit()
            .putString(CLAVE_ULTIMO, resultado)
            .putLong(CLAVE_ULTIMO_EN, ahoraMillis)
            .apply()
    }

    private companion object {
        const val ARCHIVO = "recepcion"
        const val CLAVE_EMISIONES = "emisiones"
        const val CLAVE_ULTIMO = "ultimo"
        const val CLAVE_ULTIMO_EN = "ultimo_en"
    }
}
