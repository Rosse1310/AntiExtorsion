// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: este archivo envia numeros de telefono
// y el identificador del dispositivo al servidor, y descarga la lista vetada.
package pe.antiextorsion.app.remoto

import pe.antiextorsion.rules.reporte.CuerpoDeReporte
import pe.antiextorsion.rules.reporte.Reporte
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Habla con las funciones del servidor (SPEC F5 y F7, tareas T10 y T11).
 *
 * Son dos llamadas a la API REST de Supabase, contra el esquema
 * `antiextorsion`, que es el que eligen los encabezados `Content-Profile` y
 * `Accept-Profile`:
 *
 *  - `POST /rest/v1/rpc/registrar_reporte`, con el cuerpo de [CuerpoDeReporte].
 *  - `GET /rest/v1/rpc/listar_vetados`, que devuelve un arreglo JSON.
 *
 * El formato se comprobo el 2026-12-04 contra el proyecto de Supabase de
 * prueba: la lista vacia llega como `[]` con 200, y un dato invalido da 400.
 *
 * `HttpURLConnection` por lo mismo que en [ClienteDeProxy]: sin dependencias
 * nuevas.
 *
 * **Lo que no se lee:** el cuerpo de una respuesta de error. Solo su codigo.
 */
internal class ClienteDelServidor(
    private val base: String = Ajustes.urlDelServidor,
    private val clave: String = Ajustes.claveDelProxy,
) {

    /**
     * Envia [reporte] y devuelve el codigo HTTP, o `null` si no hubo respuesta
     * (sin red, tiempo agotado). Que hacer con el codigo lo decide
     * `EntregaDeReporte`, en `core-rules`.
     */
    @Suppress("SwallowedException")
    internal fun enviar(reporte: Reporte, dispositivo: String): Int? =
        try {
            val conexion = abrir("registrar_reporte").apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Content-Profile", ESQUEMA)
            }
            try {
                conexion.outputStream.use { salida ->
                    salida.write(CuerpoDeReporte.json(reporte, dispositivo).toByteArray(Charsets.UTF_8))
                }
                conexion.responseCode
            } finally {
                conexion.disconnect()
            }
        } catch (fallo: IOException) {
            null
        }

    /**
     * El cuerpo de la lista vetada tal como llego, o `null` si no llego bien.
     *
     * Devuelve el texto y no la lista: leerlo es de `ListaDeVetados`, en
     * `core-rules`, que se prueba en la JVM.
     */
    @Suppress("SwallowedException")
    internal fun descargarVetados(): String? =
        try {
            val conexion = abrir("listar_vetados").apply {
                requestMethod = "GET"
                setRequestProperty("Accept-Profile", ESQUEMA)
            }
            try {
                cuerpoSiEsCorrecta(conexion)
            } finally {
                conexion.disconnect()
            }
        } catch (fallo: IOException) {
            null
        }

    /** El cuerpo si la respuesta es 200; el de un error no se lee. */
    private fun cuerpoSiEsCorrecta(conexion: HttpURLConnection): String? =
        if (conexion.responseCode == HttpURLConnection.HTTP_OK) {
            conexion.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } else {
            null
        }

    private fun abrir(funcion: String): HttpURLConnection =
        (URL("$base/rest/v1/rpc/$funcion").openConnection() as HttpURLConnection).apply {
            connectTimeout = ESPERA_MILLIS
            readTimeout = ESPERA_MILLIS
            if (clave.isNotEmpty()) {
                setRequestProperty("apikey", clave)
                setRequestProperty("Authorization", "Bearer $clave")
            }
        }

    private companion object {
        /** El esquema donde viven las funciones (migracion 0002). */
        const val ESQUEMA = "antiextorsion"

        /**
         * Mas holgado que el del proxy: esto corre en segundo plano, no dentro
         * de un receptor de SMS, asi que no hay tope de 5 s que respetar.
         */
        const val ESPERA_MILLIS = 15_000
    }
}
