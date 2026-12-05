// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: este archivo decide que sale del
// telefono hacia el servidor. Toca numeros de telefono y el identificador del
// dispositivo.
package pe.antiextorsion.rules.reporte

import pe.antiextorsion.rules.Clase
import pe.antiextorsion.rules.Clasificacion
import pe.antiextorsion.rules.Remitente
import pe.antiextorsion.rules.entrada.HuellaDeMensaje
import pe.antiextorsion.rules.remoto.Veredicto
import java.util.UUID

/**
 * Lo que el telefono le cuenta al servidor cuando un mensaje parece fraude
 * (SPEC F5).
 *
 * Fijate en lo que **no** tiene: el texto del mensaje. Esa ausencia es el
 * criterio C8 del SPEC, y esta puesta en el tipo a proposito. Si el texto no
 * esta en el dato, no puede acabar en la peticion por descuido.
 */
public data class Reporte(
    val idReporte: String,
    val numero: String,
    val clase: Clase,
    val confianza: Double,
) {

    public companion object {

        /**
         * El umbral de confianza del SPEC F5.
         *
         * **Decision abierta.** Con la formula de confianza del SPEC, 0,90
         * solo lo alcanzan 10 de las 128 combinaciones de senales, y todas
         * exigen que se encienda *toda* la clase. Eso hace casi imposible
         * demostrar el veto con 3 dispositivos. Propuse bajarlo a 0,70 y esta
         * esperando respuesta; hasta entonces aqui manda el SPEC.
         */
        public const val UMBRAL_POR_DEFECTO: Double = 0.90

        /**
         * El reporte de [clasificacion], o `null` si no hay que reportar.
         *
         * Recibe el [texto] solo para calcular el identificador, y no lo
         * guarda. Es la unica forma de que el identificador sea el mismo
         * cuando se reintenta el mismo mensaje.
         */
        public fun de(
            remitente: Remitente,
            texto: String,
            clasificacion: Clasificacion,
            dispositivo: String,
            umbral: Double = UMBRAL_POR_DEFECTO,
        ): Reporte? =
            if (seDebeReportar(remitente, clasificacion, umbral)) {
                Reporte(
                    idReporte = identificador(remitente, texto, dispositivo),
                    numero = remitente.clave,
                    clase = clasificacion.clase,
                    confianza = clasificacion.confianza,
                )
            } else {
                null
            }

        /**
         * El reporte de un [veredicto] del modelo, o `null` si no hay que
         * reportar (SPEC F5 y T10, revisados el 2026-11-28: el reporte sale
         * del veredicto del modelo, no de las reglas).
         *
         * Recibe la [huella] del mensaje y no su texto: quien llama ya la
         * calculo, y asi el texto ni siquiera pasa por aqui. El identificador
         * sale igual que en [de], para que el mismo mensaje no cuente dos
         * veces aunque llegue por los dos caminos.
         */
        public fun deVeredicto(
            remitente: Remitente,
            huella: String,
            veredicto: Veredicto,
            dispositivo: String,
            umbral: Double = UMBRAL_POR_DEFECTO,
        ): Reporte? =
            if (remitente.esReportable &&
                veredicto.clase != Clase.OTRO &&
                veredicto.confianza >= umbral
            ) {
                Reporte(
                    idReporte = identificadorDeHuella(huella, dispositivo),
                    numero = remitente.clave,
                    clase = veredicto.clase,
                    confianza = veredicto.confianza,
                )
            } else {
                null
            }

        /**
         * Tres condiciones, y las tres son del SPEC: que el numero se pueda
         * vetar, que el mensaje sea fraude, y que la confianza alcance el
         * umbral. Un codigo corto o un remitente con letras no se reportan
         * aunque su mensaje parezca lo peor: no se pueden bloquear ni vetar.
         */
        public fun seDebeReportar(
            remitente: Remitente,
            clasificacion: Clasificacion,
            umbral: Double = UMBRAL_POR_DEFECTO,
        ): Boolean =
            remitente.esReportable &&
                clasificacion.clase != Clase.OTRO &&
                clasificacion.confianza >= umbral

        /**
         * El identificador del reporte, derivado del mensaje **y del
         * dispositivo**. Las dos mitades importan, y por motivos opuestos:
         *
         *  - Derivarlo del mensaje es lo que da idempotencia. El servidor
         *    descarta un identificador que ya vio, asi que un reintento
         *    despues de quedarse sin conexion no cuenta dos veces.
         *
         *  - Meter el dispositivo es lo que **no** rompe el veto. Dos
         *    telefonos que reciben el mismo mensaje son dos votos distintos
         *    (C6). Si el identificador saliera solo del mensaje, el servidor
         *    descartaria el segundo como duplicado y un numero nunca juntaria
         *    los 3 votos.
         */
        private fun identificador(remitente: Remitente, texto: String, dispositivo: String): String =
            identificadorDeHuella(HuellaDeMensaje.de(remitente, texto), dispositivo)

        private fun identificadorDeHuella(huella: String, dispositivo: String): String {
            val semilla = huella + SEPARADOR + dispositivo
            return UUID.nameUUIDFromBytes(semilla.toByteArray()).toString()
        }

        /** Un byte nulo, que no aparece ni en la huella ni en un uuid. */
        private const val SEPARADOR = "\u0000"
    }
}
