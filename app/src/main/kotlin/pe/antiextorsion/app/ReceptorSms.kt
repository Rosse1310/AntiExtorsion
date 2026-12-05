// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: este archivo recibe los SMS de la
// persona. Toca permisos y datos personales.
package pe.antiextorsion.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SmsMessage
import android.util.Log
import pe.antiextorsion.app.almacen.DiarioDeRecepcion
import pe.antiextorsion.app.remoto.Analista
import pe.antiextorsion.rules.Remitente
import pe.antiextorsion.rules.entrada.MensajeMultiparte

/**
 * Recibe los SMS entrantes, rearma los multiparte y los manda al analisis
 * (SPEC F1 y F2, revisado el 2026-11-28).
 *
 * Es un cascaron: lo que es regla vive en `core-rules` y se prueba alli; lo que
 * es cableado vive en [Analista]. Aqui solo esta lo que necesita al sistema:
 * sacar las piezas del intent, pedir tiempo con `goAsync` y escribir en el
 * registro.
 *
 * **Lo que cambio el 2026-11-28, y es el cambio grande del proyecto:** el texto
 * del mensaje **si sale del telefono**, anonimizado, hacia el proxy que
 * clasifica. Antes se clasificaba aqui con el motor de reglas y nada salia. El
 * motivo esta en `spec/ARQUITECTURA-API-IA.md`: un SMS de extorsion real salio
 * `OTRO` en el A31 porque el lexico no anticipo su vocabulario. La advertencia
 * verbal a los participantes es ahora mucho mas amplia (SPEC seccion 6).
 *
 * **Lo que se escribe en el registro no lleva el texto del mensaje**, solo la
 * clase y la confianza. Un registro con los SMS dentro seria una copia de los
 * mensajes de la persona legible por cualquiera con un cable.
 *
 * **Por que `goAsync`.** El analisis sale a la red y puede tardar hasta 5 s
 * (criterio C3b). `onReceive` corre en el hilo principal y tiene unos 10 s
 * antes de que el sistema de la app por colgada, asi que el trabajo va a otro
 * hilo y se le avisa al sistema cuando acaba. Sin esto, cada SMS con red lenta
 * seria un ANR.
 */
public class ReceptorSms : BroadcastReceiver() {

    override fun onReceive(contexto: Context, intent: Intent) {
        val diario = DiarioDeRecepcion(contexto)
        diario.anotarEmision()

        val partes = partesDe(intent)
        if (partes.isEmpty()) {
            anotar(diario, "no era un SMS entrante")
            return
        }

        // El contexto de la aplicacion y no el que llega: el que llega deja de
        // ser valido en cuanto `onReceive` devuelve, y a partir de aqui el
        // trabajo sigue en otro hilo.
        val aplicacion = contexto.applicationContext
        val remitente = Remitente.desde(partes.first().originatingAddress.orEmpty())
        val texto = MensajeMultiparte.unir(partes.map { it.messageBody.orEmpty() })

        val pendiente = goAsync()
        Thread {
            try {
                anotar(DiarioDeRecepcion(aplicacion), analizar(aplicacion, remitente, texto))
            } finally {
                // Siempre, aunque el analisis falle: si no, el sistema espera
                // a este receptor hasta que se le acaba el tiempo.
                pendiente.finish()
            }
        }.start()
    }

    /**
     * Analiza el mensaje y devuelve que se hizo con el, sin el texto.
     *
     * Un error inesperado (la base local, un manejador) se convierte en una
     * linea del diario en vez de tumbar la app: con la app caida no se
     * analizaria tampoco el mensaje siguiente. Solo se anota el tipo del
     * error, porque su mensaje podria arrastrar datos.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun analizar(aplicacion: Context, remitente: Remitente, texto: String): String {
        val analista = Analista(aplicacion)
        return try {
            analista.analizarNuevo(remitente, texto, System.currentTimeMillis())
        } catch (fallo: RuntimeException) {
            "mensaje sin analizar: error inesperado (${fallo.javaClass.simpleName})"
        } finally {
            analista.cerrar()
        }
    }

    /**
     * Las piezas del mensaje, o ninguna si el intent no es un SMS entrante.
     *
     * Se comprueba la accion aunque el receptor este declarado con un filtro:
     * un receptor exportado puede recibir cualquier intent que alguien le
     * mande, y el manifiesto ya exige el permiso del sistema, pero confiar en
     * una sola barrera es confiar en que nunca se edite el manifiesto.
     */
    private fun partesDe(intent: Intent): List<SmsMessage> =
        if (intent.action == Telephony.Sms.Intents.SMS_RECEIVED_ACTION) {
            Telephony.Sms.Intents.getMessagesFromIntent(intent)?.toList().orEmpty()
        } else {
            emptyList()
        }

    /** Deja el resultado donde la persona lo pueda ver, y en `adb logcat`. */
    private fun anotar(diario: DiarioDeRecepcion, resultado: String) {
        Log.i(ETIQUETA, resultado)
        diario.anotarResultado(resultado, System.currentTimeMillis())
    }

    private companion object {
        const val ETIQUETA = "ReceptorSms"
    }
}
