package pe.antiextorsion.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import pe.antiextorsion.rules.Alerta

/**
 * Muestra la alerta en la barra de notificaciones (SPEC F3).
 *
 * Aqui no se decide nada: que dice la alerta y cuando hay que alertar es de
 * [Alerta], en `core-rules`, donde se puede probar. Esta clase solo sabe de
 * canales, iconos y notificaciones.
 *
 * El canal se crea con importancia alta a proposito. Una alerta de extorsion
 * que llega en silencio al cajon de notificaciones no sirve: la persona tiene
 * que verla antes de contestar al mensaje.
 */
internal class Alertas(private val contexto: Context) {

    private val gestor = requireNotNull(
        contexto.getSystemService(NotificationManager::class.java),
    ) { "el sistema no dio el gestor de notificaciones" }

    init {
        gestor.createNotificationChannel(
            NotificationChannel(
                CANAL,
                contexto.getString(R.string.canal_alertas),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = contexto.getString(R.string.canal_alertas_descripcion)
            },
        )
    }

    /**
     * Publica [alerta]. El [identificador] viene de la huella del mensaje, de
     * modo que el mismo mensaje reemplaza su propia alerta en vez de apilar
     * otra igual.
     */
    internal fun publicar(alerta: Alerta, identificador: Int) {
        val notificacion = Notification.Builder(contexto, CANAL)
            .setSmallIcon(R.drawable.ic_alerta)
            .setContentTitle(alerta.titulo)
            .setContentText(alerta.cuerpo.lineSequence().first())
            .setStyle(Notification.BigTextStyle().bigText(alerta.cuerpo))
            // Explicito y no por defecto. Desde el 2026-11-28 el cuerpo es
            // prosa que escribio un modelo, y aunque al proxy se le dice que
            // no copie el SMS, un modelo no obedece siempre. Con PRIVATE, si
            // la persona eligio ocultar el contenido sensible en la pantalla
            // de bloqueo, el sistema lo oculta. El titulo sigue viendose, que
            // es lo que la hace mirar el telefono.
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(abrirLaApp(identificador, alerta))
            .setAutoCancel(true)
            .build()

        gestor.notify(identificador, notificacion)
    }

    /**
     * Lo que ocurre al pulsar la alerta: se abre la app, y el detalle viaja en
     * el intent.
     *
     * **El detalle no esta en la notificacion, esta aqui.** Un intent de una
     * notificacion no se muestra en ninguna pantalla: lo recibe la actividad al
     * abrirse. Eso es lo que hace que la razon que escribio el modelo solo se
     * vea dentro de la app, que es la garantia que pidio jldssinella.
     *
     * Limite conocido: si la persona descarta la notificacion sin pulsarla, la
     * razon se pierde. No se guarda en disco a proposito, porque guardarla
     * seria otra copia de prosa que puede citar el mensaje.
     */
    private fun abrirLaApp(identificador: Int, alerta: Alerta): PendingIntent =
        PendingIntent.getActivity(
            contexto,
            identificador,
            Intent(contexto, DetectorActivity::class.java)
                .putExtra(EXTRA_TITULO, alerta.titulo)
                .putExtra(EXTRA_DETALLE, alerta.detalleEnLaApp),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    internal companion object {
        const val CANAL = "alertas"

        /** La etiqueta de la alerta, para que la app repita cual es. */
        const val EXTRA_TITULO = "pe.antiextorsion.app.TITULO_DE_LA_ALERTA"

        /** La razon que dio el clasificador. Solo se ve dentro de la app. */
        const val EXTRA_DETALLE = "pe.antiextorsion.app.DETALLE_DE_LA_ALERTA"
    }
}
