package pe.antiextorsion.app.remoto

import pe.antiextorsion.rules.remoto.ClasificadorRemoto
import pe.antiextorsion.rules.remoto.MotivoDeFallo
import pe.antiextorsion.rules.remoto.RespuestaRemota
import pe.antiextorsion.rules.remoto.TopeDiario
import java.time.LocalDate
import java.time.ZoneId

/**
 * Envuelve un [ClasificadorRemoto] y corta cuando este telefono ya gasto su
 * tope de consultas del dia (SPEC F2).
 *
 * Va por fuera del tope de tiempo y del cliente, a proposito: cuando el tope
 * esta gastado no se abre un socket, no se arranca un hilo y no se espera
 * nada. Lo que devuelve es [MotivoDeFallo.TOPE_ALCANZADO], que **no** es un
 * error: el servicio no fallo, es que no se le pregunto.
 *
 * El dia se toma de la zona horaria del telefono, que es la que importa para
 * la persona que lo usa. Cambiarla reinicia la cuenta, y eso se acepta: esto
 * es un reparto de credito, no una medida de seguridad.
 */
internal class ClasificadorConTopeDiario(
    private val clasificador: ClasificadorRemoto,
    private val contador: ContadorDeConsultas,
    private val tope: Int = TopeDiario.POR_DEFECTO,
    private val zona: ZoneId = ZoneId.systemDefault(),
) : ClasificadorRemoto {

    override fun clasificar(texto: String): RespuestaRemota {
        val hoy = LocalDate.now(zona).toEpochDay()
        return if (contador.pedirPermiso(hoy, tope)) {
            clasificador.clasificar(texto)
        } else {
            RespuestaRemota.Fallo(MotivoDeFallo.TOPE_ALCANZADO)
        }
    }
}
