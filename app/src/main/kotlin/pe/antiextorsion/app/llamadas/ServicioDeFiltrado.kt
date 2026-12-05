// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: este archivo decide si el telefono de
// la persona suena o se queda callado, y para decidirlo lee su agenda. Es el
// codigo con mas consecuencias de la app: un falso positivo aqui silencia una
// llamada que la persona esperaba.
package pe.antiextorsion.app.llamadas

import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log
import pe.antiextorsion.app.Agenda
import pe.antiextorsion.app.almacen.AlmacenDeVetados
import pe.antiextorsion.app.almacen.BaseDeDatos
import pe.antiextorsion.rules.Remitente
import pe.antiextorsion.rules.llamadas.DecisionDeLlamada
import pe.antiextorsion.rules.llamadas.FiltroDeLlamadas
import pe.antiextorsion.rules.llamadas.MotivoDeLaLlamada

/**
 * El enganche con el sistema para el filtrado de llamadas (SPEC F8).
 *
 * El sistema llama a [onScreenCall] mientras la llamada todavia no suena,
 * **solo** si la persona le dio a esta app el rol de filtrado de llamadas, y
 * **solo** para numeros que no estan en su agenda. La comprobacion de agenda
 * esta igual en [FiltroDeLlamadas]: es a proposito, porque la garantia de que
 * la agenda manda es una regla del dominio y no se delega al sistema.
 *
 * Aqui no hay ninguna decision: la toma la funcion pura de `core-rules`, que
 * tiene las doce combinaciones fijadas en pruebas. Este archivo solo traduce
 * entre el sistema y esa funcion.
 *
 * La respuesta es **silenciar**, nunca rechazar: la llamada queda en el
 * registro de llamadas, asi que la persona puede ver que la hubo y devolverla
 * si la app se equivoco. Rechazarla le quitaria esa salida.
 *
 * El sistema espera una respuesta rapida, en el hilo principal, asi que aqui
 * solo se hacen dos consultas puntuales: una a la agenda y una a la copia
 * local de la lista de vetados. Nada de red.
 */
public class ServicioDeFiltrado : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val decision = decidir(callDetails)
        val que = if (decision is DecisionDeLlamada.Silenciar) "silenciada" else "permitida"
        Log.i(ETIQUETA, "llamada $que, porque ${decision.motivo.explicacion}")
        respondToCall(callDetails, respuesta(decision))
    }

    private fun decidir(callDetails: Call.Details): DecisionDeLlamada {
        val numero = numeroDe(callDetails)
            ?: return DecisionDeLlamada.Permitir(MotivoDeLaLlamada.NO_SE_PUEDE_VETAR)
        val remitente = Remitente.desde(numero)
        return FiltroDeLlamadas.decidir(
            remitente = remitente,
            estaEnLaAgenda = Agenda(this).contiene(remitente),
            estaVetado = AlmacenDeVetados(BaseDeDatos(this)).contiene(remitente),
        )
    }

    /**
     * El numero de quien llama, o `null` si no hay uno utilizable.
     *
     * Una llamada con numero oculto llega sin identificador, o con uno que no
     * es un telefono. No se puede comparar con la lista, asi que pasa: esta
     * app veta numeros, y de un numero oculto no se sabe ninguno.
     */
    private fun numeroDe(callDetails: Call.Details): String? {
        val identificador = callDetails.handle
        return if (identificador?.scheme == ESQUEMA_TELEFONO) {
            identificador.schemeSpecificPart
        } else {
            null
        }
    }

    /**
     * Lo demas del constructor se queda en su valor por defecto a proposito:
     * no se rechaza la llamada, no se oculta del registro y no se suprime la
     * notificacion de llamada perdida.
     */
    private fun respuesta(decision: DecisionDeLlamada): CallResponse =
        CallResponse.Builder()
            .setSilenceCall(decision is DecisionDeLlamada.Silenciar)
            .build()

    private companion object {
        const val ETIQUETA = "ServicioDeFiltrado"
        const val ESQUEMA_TELEFONO = "tel"
    }
}
