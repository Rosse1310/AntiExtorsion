// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: este trabajo envia los reportes de la
// cola al servidor (numeros de telefono e identificador del dispositivo).
package pe.antiextorsion.app.remoto

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONException
import pe.antiextorsion.app.almacen.AlmacenDeReportes
import pe.antiextorsion.app.almacen.AlmacenDeVetados
import pe.antiextorsion.app.almacen.BaseDeDatos
import pe.antiextorsion.app.almacen.IdentidadDelDispositivo
import pe.antiextorsion.rules.llamadas.ListaDeVetados
import pe.antiextorsion.rules.reporte.EntregaDeReporte

/**
 * Habla con el servidor en segundo plano, solo con red (SPEC F5 y F7, T10 y
 * T11). En cada vuelta, y en este orden:
 *
 *  1. Vacia la cola de reportes. Si quedan reportes sin entregar, le pide al
 *     sistema que lo reintente con espera creciente (`setBackoffCriteria`),
 *     que es la "cola persistente con espera creciente" de T10.
 *  2. Descarga la lista vetada y reemplaza la copia local. Va despues porque
 *     un reporte recien entregado puede ser el que completa un veto.
 *
 * Corre al abrir la app y cada 6 horas (F7), y ademas cada vez que se encola
 * un reporte.
 *
 * `JobScheduler` y no WorkManager por lo mismo que [TrabajoDeReintento]: sin
 * dependencias nuevas.
 */
internal class TrabajoDeSincronizacion : JobService() {

    private var hilo: Thread? = null

    override fun onStartJob(parametros: JobParameters): Boolean {
        hilo = Thread {
            val quedan = try {
                sincronizar(applicationContext)
            } catch (@Suppress("TooGenericExceptionCaught") fallo: RuntimeException) {
                // Un fallo aqui no puede tumbar la app: se registra, sin
                // datos, y el sistema lo vuelve a intentar.
                Log.e(ETIQUETA, "fallo la sincronizacion: ${fallo.javaClass.simpleName}")
                true
            }
            jobFinished(parametros, quedan)
        }
        hilo?.start()
        return true
    }

    /** Se fue la red a medias. La cola esta en disco: no se pierde nada. */
    override fun onStopJob(parametros: JobParameters): Boolean {
        hilo?.interrupt()
        return true
    }

    internal companion object {
        const val ETIQUETA = "Sincronizacion"

        /** Fijo: siempre hay uno solo. El 1 es de [TrabajoDeReintento]. */
        const val IDENTIFICADOR = 2

        /** Cuantos reportes se envian por vuelta, como mucho. */
        const val POR_TANDA = 50

        const val ESPERA_INICIAL_MILLIS = 60_000L

        /**
         * Envia lo que haya en la cola.
         *
         * @return si quedaron reportes sin entregar, para que el sistema
         *   reintente.
         */
        internal fun sincronizar(contexto: Context): Boolean {
            if (!Ajustes.hayServidor) {
                return false
            }
            val cliente = ClienteDelServidor()
            val cola = AlmacenDeReportes(BaseDeDatos(contexto))
            val dispositivo = IdentidadDelDispositivo(contexto).uuid

            cola.pendientes(POR_TANDA).forEach { reporte ->
                when (EntregaDeReporte.segun(cliente.enviar(reporte, dispositivo))) {
                    EntregaDeReporte.ENTREGADO -> cola.entregado(reporte.idReporte)
                    EntregaDeReporte.REINTENTAR -> cola.sumarIntento(reporte.idReporte)
                    EntregaDeReporte.DESCARTAR -> {
                        // Sin el numero en el registro: solo que paso.
                        Log.w(ETIQUETA, "el servidor rechazo un reporte por sus datos; se descarta")
                        cola.entregado(reporte.idReporte)
                    }
                }
            }
            descargarLista(contexto, cliente)
            return cola.cuantos() > 0
        }

        /**
         * Reemplaza la copia local por la del servidor, **solo** si la
         * respuesta llego entera y se pudo leer. Si no, se queda la copia
         * anterior: una lista vieja silencia llamadas que deberian
         * silenciarse, y una vacia por error dejaria pasar todas.
         */
        @Suppress("SwallowedException")
        private fun descargarLista(contexto: Context, cliente: ClienteDelServidor) {
            val cuerpo = cliente.descargarVetados() ?: return
            val numeros = try {
                val filas = JSONArray(cuerpo)
                List(filas.length()) { i -> filas.getJSONObject(i).optString("numero") }
            } catch (ilegible: JSONException) {
                Log.w(ETIQUETA, "la lista vetada llego ilegible; se queda la copia anterior")
                return
            }
            val ahora = System.currentTimeMillis()
            AlmacenDeVetados(BaseDeDatos(contexto)).reemplazar(ListaDeVetados.normalizar(numeros), ahora)
            contexto.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
                .edit().putLong(CLAVE_ULTIMA_DESCARGA, ahora).apply()
        }

        /**
         * Cuando se descargo la lista por ultima vez, o `null` si nunca. Para
         * que la pantalla diga de cuando es la copia y no lo suponga.
         */
        internal fun ultimaDescarga(contexto: Context): Long? {
            val valor = contexto.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
                .getLong(CLAVE_ULTIMA_DESCARGA, NUNCA)
            return valor.takeIf { it != NUNCA }
        }

        private const val ARCHIVO = "sincronizacion"
        private const val CLAVE_ULTIMA_DESCARGA = "ultima_descarga"
        private const val NUNCA = -1L

        /** El de la vuelta cada 6 horas. Distinto del de la vuelta inmediata. */
        const val IDENTIFICADOR_PERIODICO = 3

        /** SPEC F7: la lista se descarga cada 6 horas. */
        const val CADA_MILLIS = 6 * 60 * 60_000L

        /**
         * Programa la vuelta cada 6 horas, si no estaba ya.
         *
         * Se mira antes si existe porque volver a programarla reinicia el
         * periodo: abrir la app cada 5 horas haria que nunca tocara.
         */
        internal fun programarPeriodico(contexto: Context) {
            val gestor = contexto.getSystemService(JobScheduler::class.java) ?: return
            if (gestor.getPendingJob(IDENTIFICADOR_PERIODICO) != null) {
                return
            }
            val trabajo = JobInfo.Builder(
                IDENTIFICADOR_PERIODICO,
                ComponentName(contexto, TrabajoDeSincronizacion::class.java),
            )
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(CADA_MILLIS)
                .setPersisted(true)
                .build()
            if (gestor.schedule(trabajo) != JobScheduler.RESULT_SUCCESS) {
                Log.e(ETIQUETA, "el sistema no acepto la sincronizacion periodica")
            }
        }

        /**
         * Pide una vuelta en cuanto haya red. Se llama al encolar un reporte y
         * al abrir la app.
         *
         * `setPersisted` para que un reporte encolado sin red salga despues de
         * un reinicio del telefono.
         */
        internal fun programar(contexto: Context) {
            val gestor = contexto.getSystemService(JobScheduler::class.java)
            if (gestor == null) {
                Log.e(ETIQUETA, "el sistema no dio el planificador de trabajos")
                return
            }
            val trabajo = JobInfo.Builder(
                IDENTIFICADOR,
                ComponentName(contexto, TrabajoDeSincronizacion::class.java),
            )
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setBackoffCriteria(ESPERA_INICIAL_MILLIS, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .setPersisted(true)
                .build()
            if (gestor.schedule(trabajo) != JobScheduler.RESULT_SUCCESS) {
                Log.e(ETIQUETA, "el sistema no acepto el trabajo de sincronizacion")
            }
        }
    }
}
