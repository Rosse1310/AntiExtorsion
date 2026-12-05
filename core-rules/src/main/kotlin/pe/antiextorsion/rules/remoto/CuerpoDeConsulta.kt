// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: este archivo arma lo que sale del
// telefono hacia el proxy. Es el punto donde el texto de un SMS cruza la
// frontera del dispositivo.
package pe.antiextorsion.rules.remoto

/**
 * Arma el cuerpo JSON de la consulta al proxy (SPEC F2, criterio C11).
 *
 * Un campo, y uno solo: `texto`. Se escribe a mano y no con un serializador
 * por la misma razon que `CuerpoDeReporte`, y aqui pesa mas: con un
 * serializador automatico, agregar un campo a una clase de datos lo pondria en
 * la peticion sin que nadie lo decida. Lo que sale del telefono tiene que estar
 * escrito a mano, para que se lea de un golpe.
 *
 * Lo que NO lleva, y es el criterio C11 entero: el numero del remitente y el
 * identificador del dispositivo. Sin ellos el proxy no puede ligar un mensaje
 * con una persona. [json] recibe el texto y nada mas, asi que no puede meter lo
 * que no tiene.
 *
 * El proxy, por su lado, rechaza un cuerpo con cualquier clave de sobra. Las
 * dos mitades sostienen C11 por separado: la de aqui, para que no se mande; la
 * de alla, para que no se acepte si algun dia se manda.
 */
public object CuerpoDeConsulta {

    /**
     * El JSON de una consulta por [texto], que tiene que venir **ya
     * anonimizado** por [Anonimizador][pe.antiextorsion.rules.Anonimizador].
     */
    public fun json(texto: String): String = """{"texto":"${escapar(texto)}"}"""

    /**
     * Escapa lo que JSON no admite dentro de una cadena.
     *
     * Aqui no es una precaucion para el futuro, como en el reporte: es
     * imprescindible. El texto de un SMS lo escribio otra persona y puede traer
     * comillas, barras y saltos de linea. Sin escapar, un mensaje con una
     * comilla rompe el JSON, el proxy devuelve 400 y ese mensaje nunca se
     * clasifica: un falso negativo causado por el formato.
     *
     * Los caracteres de control por debajo de 0x20 van en forma `\u00XX`,
     * porque JSON no los admite crudos y un SMS puede traerlos.
     */
    internal fun escapar(valor: String): String =
        buildString(valor.length) {
            valor.forEach { c ->
                when {
                    c == '\\' -> append("\\\\")
                    c == '"' -> append("\\\"")
                    c == '\n' -> append("\\n")
                    c == '\r' -> append("\\r")
                    c == '\t' -> append("\\t")
                    c < ' ' -> append("\\u%04x".format(c.code))
                    else -> append(c)
                }
            }
        }
}
