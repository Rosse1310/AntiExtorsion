package pe.antiextorsion.app

import android.content.Context
import pe.antiextorsion.app.almacen.ContadorDeVeredictos
import pe.antiextorsion.rules.eventos.EventoDominio
import pe.antiextorsion.rules.eventos.Manejador

/**
 * Suma cada veredicto del clasificador remoto a las cifras del panel de
 * inicio (ADR-10: un manejador mas del mismo evento que la alerta).
 *
 * Solo cuenta [EventoDominio.MensajeAnalizado], el del clasificador remoto,
 * que es el que decide de verdad desde el 2026-11-28. Si fallara, el
 * despachador sigue con los demas manejadores, asi que contar nunca puede
 * impedir que salga la alerta.
 */
internal class ManejadorDeConteo(private val contexto: Context) : Manejador {

    override fun manejar(evento: EventoDominio) {
        if (evento is EventoDominio.MensajeAnalizado) {
            ContadorDeVeredictos(contexto).sumar(evento.veredicto.clase)
        }
    }
}
