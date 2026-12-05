// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: este archivo arma lo que se envia al
// servidor. Toca numeros de telefono y el identificador del dispositivo.
package pe.antiextorsion.rules.reporte

/**
 * Arma el cuerpo JSON de la llamada a `registrar_reporte` del servidor.
 *
 * Se escribe a mano y no con una biblioteca de serializacion por una razon
 * concreta: con un serializador automatico, agregar un campo al [Reporte] lo
 * pondria en la peticion sin que nadie lo decida. Aqui cada campo que sale
 * del telefono esta escrito a mano, y los nombres son los de los parametros
 * de la funcion del servidor, asi que el contrato se lee de un golpe.
 */
public object CuerpoDeReporte {

    /**
     * El JSON de [reporte] para el dispositivo [dispositivo].
     *
     * Son los cinco parametros de `registrar_reporte(p_id, p_numero, p_clase,
     * p_confianza, p_dispositivo)`, y ni uno mas. El texto del mensaje no
     * esta aqui porque no esta en [Reporte] (criterio C8).
     */
    public fun json(reporte: Reporte, dispositivo: String): String =
        """
        {"p_id":"${escapar(reporte.idReporte)}",""" +
            """"p_numero":"${escapar(reporte.numero)}",""" +
            """"p_clase":"${reporte.clase.name}",""" +
            """"p_confianza":${reporte.confianza},""" +
            """"p_dispositivo":"${escapar(dispositivo)}"}"""

    /**
     * Escapa lo que JSON no admite dentro de una cadena.
     *
     * Hoy ningun campo que sale de aqui puede traer comillas, porque todos
     * son un uuid, un numero en E.164 o el nombre de una clase. Esta de todos
     * modos: el dia que alguien meta un campo nuevo, el escape ya esta.
     */
    public fun escapar(valor: String): String =
        valor
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
}
