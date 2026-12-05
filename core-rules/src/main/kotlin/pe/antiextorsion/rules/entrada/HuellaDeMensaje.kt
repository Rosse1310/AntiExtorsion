package pe.antiextorsion.rules.entrada

import pe.antiextorsion.rules.NormalizadorTexto
import pe.antiextorsion.rules.Remitente
import java.security.MessageDigest

/**
 * La huella de un mensaje: lo que el telefono guarda para no alertar dos
 * veces por el mismo mensaje (SPEC, caso borde de mensajes repetidos).
 *
 * Es un resumen, no el mensaje. Esa es la decision importante: para saber si
 * un mensaje ya se vio hay que guardar algo, y guardar el texto seria guardar
 * los SMS de la persona en el telefono sin que nadie lo haya pedido. Un
 * resumen de 64 caracteres hexadecimales sirve igual para comparar y no se
 * puede leer al reves.
 *
 * Se calcula sobre el texto **normalizado** porque el mismo mensaje reenviado
 * en mayusculas o con otras tildes es el mismo mensaje.
 */
public object HuellaDeMensaje {

    /** La huella del mensaje [texto] recibido de [remitente]. */
    public fun de(remitente: Remitente, texto: String): String {
        val entrada = remitente.clave + SEPARADOR + NormalizadorTexto.normalizar(texto)
        val resumen = MessageDigest.getInstance(ALGORITMO).digest(entrada.toByteArray())
        return resumen.joinToString(separator = "") { byte -> FORMATO.format(byte) }
    }

    private const val ALGORITMO = "SHA-256"

    /** Un byte nulo, que no puede aparecer en el numero ni en el texto. */
    private const val SEPARADOR = "\u0000"

    private const val FORMATO = "%02x"
}
