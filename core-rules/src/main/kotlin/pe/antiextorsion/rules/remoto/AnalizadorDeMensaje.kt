package pe.antiextorsion.rules.remoto

import pe.antiextorsion.rules.Remitente
import pe.antiextorsion.rules.entrada.DecisionDeEntrada
import pe.antiextorsion.rules.entrada.FiltroDeEntrada
import pe.antiextorsion.rules.entrada.MotivoDeDescarte

/** En que termino un SMS entrante. */
public sealed interface ResultadoDelAnalisis {

    /** No salio del telefono, por [motivo]. Se anota en el diario, sin el texto. */
    public data class Omitido(val motivo: MotivoDeDescarte) : ResultadoDelAnalisis

    /** Hay veredicto del modelo. */
    public data class Clasificado(val veredicto: Veredicto) : ResultadoDelAnalisis

    /**
     * No hay veredicto todavia, por [motivo]. Queda en la cola (SPEC C13).
     *
     * **No es OTRO.** Esa es la unica razon por la que este caso existe como
     * estado propio: dar por normal un mensaje que no se pudo clasificar
     * dejaria al usuario sin saber nada.
     */
    public data class PendienteDeReintento(val motivo: MotivoDeFallo) : ResultadoDelAnalisis
}

/**
 * El triaje de un SMS entrante: decide si sale del telefono y, si sale, que
 * hacer con la respuesta.
 *
 * Es el unico camino de entrada. La decision de que se envia vive en
 * [FiltroDeEntrada], que es una funcion pura, y aqui se usa: si hubiera dos
 * sitios donde se decide, un cambio en uno dejaria el otro clasificando lo que
 * no debe.
 *
 * **No recibe si el numero esta en la agenda.** La exclusion por agenda se
 * quito el 2026-11-28: daba por supuesto que un contacto no puede extorsionar,
 * y un numero guardado despues de un primer contacto si puede. No recibir ese
 * dato es la unica forma de garantizar que no se use.
 */
public class AnalizadorDeMensaje(private val clasificador: ClasificadorRemoto) {

    /**
     * @param remitente quien manda el mensaje, ya normalizado.
     * @param texto el texto del SMS, ya rearmado y **ya anonimizado**.
     * @param yaVisto si la huella de numero mas texto ya estaba guardada.
     */
    public fun analizar(remitente: Remitente, texto: String, yaVisto: Boolean): ResultadoDelAnalisis =
        when (val decision = FiltroDeEntrada.decidir(remitente, texto.isBlank(), yaVisto)) {
            is DecisionDeEntrada.Descartar -> ResultadoDelAnalisis.Omitido(decision.motivo)
            DecisionDeEntrada.Clasificar -> interpretar(preguntar(texto))
        }

    /**
     * Atrapa lo que se escape de la implementacion. El receptor de SMS corre
     * en un `BroadcastReceiver`: una excepcion sin atrapar mata el proceso y la
     * app deja de recibir mensajes sin que nadie se entere.
     *
     * La excepcion se descarta a proposito y no se registra: su mensaje puede
     * arrastrar el texto del SMS, y ese texto no entra en ningun registro.
     */
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private fun preguntar(texto: String): RespuestaRemota =
        try {
            clasificador.clasificar(texto)
        } catch (e: Exception) {
            RespuestaRemota.Fallo(MotivoDeFallo.ERROR_INESPERADO)
        }

    private fun interpretar(respuesta: RespuestaRemota): ResultadoDelAnalisis =
        when (respuesta) {
            is RespuestaRemota.Exito -> ResultadoDelAnalisis.Clasificado(respuesta.veredicto)
            is RespuestaRemota.Fallo -> ResultadoDelAnalisis.PendienteDeReintento(respuesta.motivo)
        }
}
