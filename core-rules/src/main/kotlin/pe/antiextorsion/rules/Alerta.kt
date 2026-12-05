package pe.antiextorsion.rules

import pe.antiextorsion.rules.remoto.Veredicto

/**
 * El contenido de la alerta que ve la persona (SPEC F3).
 *
 * Es texto, no una notificacion: construirlo aqui es lo que permite probar
 * que la alerta nunca afirma y que siempre explica. Mostrarlo es del lado
 * Android, y ahi no hay ninguna decision que probar.
 *
 * El [cuerpo] es lo que se ve en la notificacion, y **nunca lleva el texto del
 * mensaje**: una notificacion se ve en la pantalla de bloqueo, y repetir ahi un
 * SMS que puede traer datos de la persona seria sacarlo de donde estaba
 * guardado.
 *
 * [detalleEnLaApp] es lo que solo se ve **dentro de la app**, cuando la persona
 * pulsa la alerta. Existe desde el 2026-11-28 y por una razon concreta: con el
 * clasificador remoto, la razon la escribe un modelo, y a un modelo se le puede
 * pedir que no copie el mensaje pero no se le puede garantizar. Ponerla en el
 * cuerpo habria dejado esa prosa en la pantalla de bloqueo. jldssinella eligio
 * esta alternativa, que si es garantia.
 */
public data class Alerta(
    val titulo: String,
    val cuerpo: String,
    val detalleEnLaApp: String = "",
) {

    public companion object {

        /**
         * La alerta de [clasificacion], o `null` si no hay que alertar.
         *
         * Solo alertan las dos clases de fraude. `OTRO` no alerta ni cuando
         * encendio alguna senal suelta: el criterio C2 del SPEC es el de los
         * falsos positivos, y es el que demuestra que la app no molesta.
         */
        public fun de(clasificacion: Clasificacion): Alerta? =
            when (clasificacion.clase) {
                Clase.OTRO -> null
                Clase.EXTORSION, Clase.ESTAFA -> Alerta(
                    titulo = Explicacion.etiqueta(clasificacion.clase),
                    cuerpo = Explicacion.motivos(clasificacion).joinToString(separator = "\n"),
                )
            }

        /**
         * La alerta de [veredicto], o `null` si no hay que alertar.
         *
         * Mismo criterio que la otra: solo alertan las dos clases de fraude.
         *
         * **El cuerpo es una frase fija**, no la razon del modelo. La razon va
         * en [detalleEnLaApp] y se ve solo al abrir la app. Es la alternativa
         * que eligio jldssinella el 2026-11-28, y la que cumple de verdad la
         * promesa de que el texto del SMS no aparece en la pantalla de bloqueo:
         * las otras tres defensas (pedirselo al modelo, recortar el motivo,
         * VISIBILITY_PRIVATE) acotaban el daño sin impedirlo.
         *
         * El titulo si cambia con la clase, porque es lo que hace mirar el
         * telefono, y no lleva nada que el modelo haya escrito.
         *
         * Si el modelo no dio razon, el detalle lo dice. **No se calla ni se
         * rellena**: una pantalla no debe afirmar lo que no ha comprobado, y
         * tampoco debe esconder que no sabe por que esta avisando.
         */
        public fun de(veredicto: Veredicto): Alerta? =
            when (veredicto.clase) {
                Clase.OTRO -> null
                Clase.EXTORSION, Clase.ESTAFA -> Alerta(
                    titulo = Explicacion.etiqueta(veredicto.clase),
                    cuerpo = PULSA_PARA_VER,
                    detalleEnLaApp = veredicto.motivo.ifBlank { SIN_RAZON },
                )
            }

        /**
         * La frase fija de la notificacion. Dice que hacer y no describe el
         * mensaje, asi que da igual quien tenga el telefono delante.
         */
        public const val PULSA_PARA_VER: String =
            "Pulsa para ver por que se marco este mensaje."

        public const val SIN_RAZON: String =
            "El clasificador no explico por que. Revisa el mensaje con cuidado."
    }
}
