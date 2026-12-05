// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: este manejador decide que numeros salen
// del telefono hacia el servidor.
package pe.antiextorsion.app

import android.content.Context
import pe.antiextorsion.app.almacen.AlmacenDeReportes
import pe.antiextorsion.app.almacen.BaseDeDatos
import pe.antiextorsion.app.almacen.IdentidadDelDispositivo
import pe.antiextorsion.app.remoto.Ajustes
import pe.antiextorsion.app.remoto.TrabajoDeSincronizacion
import pe.antiextorsion.rules.Remitente
import pe.antiextorsion.rules.eventos.EventoDominio
import pe.antiextorsion.rules.eventos.Manejador
import pe.antiextorsion.rules.reporte.Reporte

/**
 * Encola el reporte de un veredicto de fraude y pide que salga (SPEC F5, T10).
 *
 * Es un manejador mas del mismo evento que la alerta (ADR-10), y va despues de
 * ella: la alerta local nunca espera al servidor. Aqui no se envia nada: se
 * guarda en la cola, que esta en disco, y el envio es de
 * [TrabajoDeSincronizacion], cuando hay red.
 *
 * Si decide reportar o no es de [Reporte.deVeredicto], probado en la JVM.
 *
 * @param huella la huella del mensaje, de la que sale el identificador del
 *   reporte. Se pasa aqui porque el evento no la lleva.
 */
internal class ManejadorDeReporte(
    private val contexto: Context,
    private val huella: String,
) : Manejador {

    override fun manejar(evento: EventoDominio) {
        if (evento !is EventoDominio.MensajeAnalizado || !Ajustes.hayServidor) {
            return
        }
        val reporte = Reporte.deVeredicto(
            remitente = Remitente.desde(evento.claveRemitente),
            huella = huella,
            veredicto = evento.veredicto,
            dispositivo = IdentidadDelDispositivo(contexto).uuid,
        ) ?: return

        AlmacenDeReportes(BaseDeDatos(contexto)).encolar(reporte, System.currentTimeMillis())
        TrabajoDeSincronizacion.programar(contexto)
    }
}
