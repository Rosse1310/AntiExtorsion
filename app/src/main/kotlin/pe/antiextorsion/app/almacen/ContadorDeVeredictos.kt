package pe.antiextorsion.app.almacen

import android.content.Context
import pe.antiextorsion.rules.Clase
import pe.antiextorsion.rules.panel.ConteoDeVeredictos

/**
 * Guarda cuantos veredictos del clasificador remoto hubo de cada clase, para
 * las cifras del panel de inicio.
 *
 * **Solo tres numeros enteros.** Ni textos, ni remitentes, ni fechas: no hay
 * nada aqui que identifique un mensaje ni a una persona.
 *
 * Va en preferencias y no en la base SQLite porque son tres enteros, y una
 * tabla nueva obligaria a subir la version de la base y escribir otra
 * migracion para nada.
 */
internal class ContadorDeVeredictos(contexto: Context) {

    private val preferencias =
        contexto.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)

    /** El conteo actual. */
    internal fun leer(): ConteoDeVeredictos =
        ConteoDeVeredictos(
            extorsion = preferencias.getInt(Clase.EXTORSION.name, 0),
            estafa = preferencias.getInt(Clase.ESTAFA.name, 0),
            otro = preferencias.getInt(Clase.OTRO.name, 0),
        )

    /**
     * Suma un veredicto de [clase].
     *
     * Con candado porque dos SMS pueden llegar casi juntos, cada uno en su
     * hilo, y leer-sumar-escribir sin candado perderia uno de los dos.
     */
    internal fun sumar(clase: Clase) {
        synchronized(CANDADO) {
            val nuevo = leer().sumar(clase)
            preferencias.edit().putInt(clase.name, nuevo.de(clase)).commit()
        }
    }

    private companion object {
        const val ARCHIVO = "panel"
        val CANDADO = Any()
    }
}
