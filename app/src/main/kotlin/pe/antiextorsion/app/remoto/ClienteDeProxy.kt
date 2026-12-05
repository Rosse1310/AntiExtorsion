// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: este archivo es por donde el texto de
// un SMS sale del telefono.
package pe.antiextorsion.app.remoto

import pe.antiextorsion.rules.remoto.ClasificadorRemoto
import pe.antiextorsion.rules.remoto.CuerpoDeConsulta
import pe.antiextorsion.rules.remoto.LectorDeVeredicto
import pe.antiextorsion.rules.remoto.MotivoDeFallo
import pe.antiextorsion.rules.remoto.RespuestaRemota
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/**
 * Habla con el proxy que clasifica (SPEC F2, tarea T24).
 *
 * **Por que `HttpURLConnection` y no OkHttp, que es lo que decia el PLAN.**
 * Por lo mismo que la base local es SQLite y no Room: este modulo tiene hoy una
 * sola dependencia, `core-rules`, y en este contenedor no hay SDK de Android,
 * asi que cada intento de compilar cuesta una corrida de CI entera. Lo que
 * hace falta aqui es un POST con dos encabezados y un tiempo limite, y eso lo
 * hace el JDK. Si manana aparecen reintentos finos o conexiones reutilizadas,
 * OkHttp se gana su sitio; hoy seria una dependencia para ahorrar veinte
 * lineas.
 *
 * **El tope de los 5 s no esta aqui.** Esta en `ClasificadorConLimiteDeTiempo`,
 * que envuelve a esta clase, porque los tiempos limite de `HttpURLConnection`
 * no cubren la resolucion de nombres. Los de aqui son la primera barrera, no la
 * garantia.
 *
 * **Lo que sale.** Solo `{"texto": "..."}`, construido por [CuerpoDeConsulta],
 * que es lo que esta probado en la JVM. Ni el numero del remitente, ni el
 * identificador del dispositivo (criterio C11).
 *
 * **Lo que no se registra.** El texto, ni entero ni en trozos, ni en un fallo.
 * Esta clase no escribe en el registro del sistema: devuelve el motivo y quien
 * la llama anota el motivo, que nunca lleva contenido.
 */
internal class ClienteDeProxy(
    private val url: String = Ajustes.urlDelProxy,
    private val clave: String = Ajustes.claveDelProxy,
    private val esperaDeConexionMillis: Int = ESPERA_DE_CONEXION,
    private val esperaDeLecturaMillis: Int = ESPERA_DE_LECTURA,
) : ClasificadorRemoto {

    /**
     * Las excepciones se descartan a proposito y no se registran: el mensaje de
     * una excepcion de red puede arrastrar la URL y, en algunos casos, el
     * cuerpo que se envio, que es el texto del SMS. Lo que sale de aqui es un
     * [MotivoDeFallo], que nunca lleva contenido.
     */
    @Suppress("SwallowedException")
    override fun clasificar(texto: String): RespuestaRemota {
        if (url.isEmpty()) {
            return RespuestaRemota.Fallo(MotivoDeFallo.ERROR_INESPERADO)
        }
        return try {
            pedir(texto)
        } catch (sinNombre: UnknownHostException) {
            // El nombre no se resolvio. En un telefono eso es, casi siempre,
            // que no hay red; distinguirlo de un DNS roto no cambia que
            // la consulta tiene que volver a la cola.
            RespuestaRemota.Fallo(MotivoDeFallo.SIN_RED)
        } catch (expiro: SocketTimeoutException) {
            RespuestaRemota.Fallo(MotivoDeFallo.TIEMPO_AGOTADO)
        } catch (fallo: IOException) {
            RespuestaRemota.Fallo(MotivoDeFallo.SIN_RED)
        }
    }

    /** Un POST y la lectura de su respuesta. */
    private fun pedir(texto: String): RespuestaRemota {
        val conexion = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = esperaDeConexionMillis
            readTimeout = esperaDeLecturaMillis
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            // La puerta de entrada del hospedaje pide la clave publica del
            // proyecto. Si no se configuro no se manda: el proxy puede estar
            // desplegado sin exigir autenticacion, y mandar una cabecera vacia
            // es peor que no mandarla.
            if (clave.isNotEmpty()) {
                setRequestProperty("apikey", clave)
                setRequestProperty("Authorization", "Bearer $clave")
            }
        }

        return try {
            conexion.outputStream.use { salida ->
                salida.write(CuerpoDeConsulta.json(texto).toByteArray(Charsets.UTF_8))
            }
            leer(conexion)
        } finally {
            conexion.disconnect()
        }
    }

    /**
     * Interpreta el codigo y, si es 200, los tres campos.
     *
     * El cuerpo de un error **no se lee**. Podria traer dentro el texto que se
     * mando, y leerlo solo serviria para que acabara en algun sitio. Lo que se
     * sabe de un error es su codigo, y con eso alcanza para decidir.
     */
    private fun leer(conexion: HttpURLConnection): RespuestaRemota =
        when (conexion.responseCode) {
            // El proxy aplica tambien su propio tope del dia (SPEC F2). No es
            // un error del servicio: contesto, y contesto que no. Se distingue
            // para que el reintento no gaste intentos en algo que se arregla
            // solo al dia siguiente.
            TOPE_ALCANZADO -> RespuestaRemota.Fallo(MotivoDeFallo.TOPE_ALCANZADO)

            HttpURLConnection.HTTP_OK -> interpretar(cuerpoDe(conexion))

            else -> RespuestaRemota.Fallo(MotivoDeFallo.ERROR_DEL_SERVIDOR)
        }

    /** El cuerpo de una respuesta correcta, como texto. */
    private fun cuerpoDe(conexion: HttpURLConnection): String =
        conexion.inputStream.use { entrada -> entrada.readBytes().toString(Charsets.UTF_8) }

    /**
     * Saca los tres campos y se los pasa a [LectorDeVeredicto].
     *
     * Aqui no se valida nada mas: la validacion esta en `core-rules`, probada
     * en la JVM. Lo unico que ocurre en esta clase, que no se puede probar sin
     * un telefono, es leer tres campos de un JSON. Era el objetivo del diseño
     * de T21: que la parte imposible de probar aqui fuera lo mas pequeña
     * posible.
     */
    @Suppress("SwallowedException")
    private fun interpretar(cuerpo: String): RespuestaRemota =
        try {
            val json = JSONObject(cuerpo)
            LectorDeVeredicto.leer(
                clase = json.optString("clase").ifEmpty { null },
                confianza = if (json.has("confianza")) json.optDouble("confianza") else null,
                motivo = json.optString("motivo").ifEmpty { null },
            )
        } catch (noEsJson: JSONException) {
            RespuestaRemota.Fallo(MotivoDeFallo.RESPUESTA_ILEGIBLE)
        }

    private companion object {
        /**
         * Las dos esperas suman menos que el tope de 5 s de C3b, para que el
         * transporte corte antes que el reloj de fuera cuando pueda.
         */
        const val ESPERA_DE_CONEXION = 2_000
        const val ESPERA_DE_LECTURA = 2_500

        /**
         * 429. `HttpURLConnection` no trae constante para este codigo, asi que
         * se escribe aqui con nombre en vez de dejar un 429 suelto.
         */
        const val TOPE_ALCANZADO = 429
    }
}
