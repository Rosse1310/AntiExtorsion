package pe.antiextorsion.app.remoto

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.PersistableBundle
import android.util.Log

/**
 * Vuelve a preguntar por las consultas que quedaron en la cola, cuando hay red
 * (SPEC C13, tarea T24).
 *
 * **Por que `JobScheduler` y no WorkManager, que es lo que decia el PLAN.** Por
 * lo mismo que el cliente usa `HttpURLConnection` y la base usa SQLite: este
 * modulo tiene hoy una sola dependencia y en este contenedor no hay SDK de
 * Android, asi que cada dependencia nueva se estrena a ciegas en el CI. Lo que
 * hace falta aqui es "despiertame cuando haya red, y aguanta un reinicio", y
 * eso lo da el sistema desde API 21; el minSdk del proyecto es 29.
 *
 * WorkManager se gana su sitio cuando hagan falta cadenas de trabajos o
 * resultados observables. Hoy seria envolver una llamada del sistema.
 *
 * El trabajo **se vuelve a programar solo** mientras queden consultas, con la
 * espera creciente que pide T24.
 */
internal class TrabajoDeReintento : JobService() {

    /**
     * El hilo del reintento.
     *
     * `onStartJob` corre en el hilo principal, asi que la red no puede correr
     * aqui. Se devuelve `true` para decirle al sistema que el trabajo sigue, y
     * se le avisa con `jobFinished` cuando termina.
     */
    private var hilo: Thread? = null

    override fun onStartJob(parametros: JobParameters): Boolean {
        hilo = Thread {
            val analista = Analista(applicationContext)
            val quedan = try {
                analista.reintentar()
            } finally {
                analista.cerrar()
            }
            if (quedan) {
                programar(applicationContext, siguienteEspera(parametros))
            }
            // `false`: no se reintenta este mismo trabajo. Si quedan consultas
            // ya se programo uno nuevo arriba, con su propia espera; dejar que
            // el sistema lo reintente ademas duplicaria las despertadas.
            jobFinished(parametros, false)
        }
        hilo?.start()
        return true
    }

    /**
     * El sistema se lleva el trabajo, normalmente porque se fue la red.
     *
     * Se devuelve `true` para que lo vuelva a programar. Nada se pierde al
     * cortar: la cola esta en disco y una consulta solo sale de ella cuando hay
     * veredicto.
     */
    override fun onStopJob(parametros: JobParameters): Boolean {
        hilo?.interrupt()
        return true
    }

    internal companion object {
        const val ETIQUETA = "TrabajoDeReintento"

        /** Identificador del trabajo. Fijo: siempre hay uno solo. */
        const val IDENTIFICADOR = 1

        /** La primera espera, y el paso con el que crece. */
        const val ESPERA_INICIAL_MILLIS = 60_000L

        /** El techo de la espera, para que no acabe en dias. */
        const val ESPERA_MAXIMA_MILLIS = 60 * 60_000L

        /**
         * El plazo en el que el sistema tiene que correr el trabajo aunque
         * siga sin red, como multiplo de la espera pedida. Existe para que
         * una consulta no se quede en la cola para siempre si la condicion
         * de red nunca se cumple a gusto del sistema.
         */
        const val VECES_HASTA_EL_PLAZO_MAXIMO = 4

        /**
         * Programa el reintento para dentro de [esperaMillis], solo con red.
         *
         * `setPersisted` para que la cola sobreviva a un reinicio del telefono,
         * que es la mitad del caso borde de "sin conexion" del SPEC: el otro
         * caso es que el sistema mate el proceso, y de eso ya se encarga que la
         * cola este en disco.
         *
         * Si el sistema rechaza el trabajo no se lanza nada: la app tiene que
         * seguir recibiendo mensajes aunque el reintento no se pueda programar.
         * Queda en el registro.
         */
        internal fun programar(contexto: Context, esperaMillis: Long = ESPERA_INICIAL_MILLIS) {
            val gestor = contexto.getSystemService(JobScheduler::class.java)
            if (gestor == null) {
                Log.e(ETIQUETA, "el sistema no dio el planificador de trabajos")
                return
            }

            val trabajo = JobInfo.Builder(
                IDENTIFICADOR,
                ComponentName(contexto, TrabajoDeReintento::class.java),
            )
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                // La espera con la que se programo viaja dentro del trabajo,
                // porque es de donde sale la siguiente. Guardarla en un campo
                // no serviria: el sistema crea el servicio de nuevo cada vez.
                .setExtras(
                    PersistableBundle().apply { putLong(CLAVE_ESPERA, esperaMillis) },
                )
                .setMinimumLatency(esperaMillis)
                .setOverrideDeadline(esperaMillis * VECES_HASTA_EL_PLAZO_MAXIMO)
                .setPersisted(true)
                .build()

            if (gestor.schedule(trabajo) != JobScheduler.RESULT_SUCCESS) {
                Log.e(ETIQUETA, "el sistema no acepto el trabajo de reintento")
            }
        }

        /**
         * La espera de la siguiente vuelta: el doble, con techo.
         *
         * Se calcula a partir de la espera con la que se programo esta, que el
         * sistema devuelve en los parametros del trabajo. Si no viene, se
         * empieza de nuevo por la inicial: equivocarse hacia esperas cortas
         * gasta bateria, y equivocarse hacia largas deja un mensaje sin
         * clasificar mas tiempo.
         */
        private fun siguienteEspera(parametros: JobParameters): Long {
            val anterior = parametros.extras.getLong(CLAVE_ESPERA, ESPERA_INICIAL_MILLIS)
            return (anterior * 2).coerceAtMost(ESPERA_MAXIMA_MILLIS)
        }

        const val CLAVE_ESPERA = "espera"
    }
}
