package pe.antiextorsion.rules

import kotlin.math.roundToInt

/**
 * El texto que ve la persona. Vive en `core-rules` y no en la app por dos
 * razones.
 *
 * La primera es el SPEC F3: la alerta tiene que decir *que* se encendio, en
 * lenguaje llano. Si eso vive en la pantalla, no se puede probar; aqui si, y
 * la prueba recorre las siete senales, de modo que agregar una octava sin
 * escribir su explicacion rompe la compilacion en vez de dejar a la persona
 * con una alerta que no explica nada.
 *
 * La segunda es que las etiquetas nunca afirman. El SPEC F3 obliga a
 * "Posible extorsionador" y "Posible estafador" porque la app se equivoca y
 * acusar a alguien por SMS no es un error reversible. Eso es una regla del
 * dominio, no una decision de diseno de pantalla.
 */
public object Explicacion {

    /** La etiqueta que ve la persona. Nunca afirma. */
    public fun etiqueta(clase: Clase): String =
        when (clase) {
            Clase.EXTORSION -> "Posible extorsionador"
            Clase.ESTAFA -> "Posible estafador"
            Clase.OTRO -> "Sin indicios de fraude"
        }

    /** Que se encendio, dicho como se lo dirias a una persona. */
    public fun motivo(senal: Senal): String =
        when (senal) {
            Senal.AMENAZA -> "Amenaza con hacerte dano a ti o a los tuyos"
            Senal.PLAZO -> "Te pone un plazo corto para que no te detengas a pensar"
            Senal.DINERO -> "Pide dinero o te indica donde pagarlo"
            Senal.SILENCIO -> "Te ordena no contarle esto a nadie"
            Senal.SUPLANTACION -> "Se hace pasar por un banco, una operadora o el Estado"
            Senal.ENLACE -> "Trae un enlace para que lo abras"
            Senal.PREMIO -> "Te ofrece un premio que nunca pediste"
        }

    /**
     * Los motivos de una clasificacion, en el orden en que se declararon las
     * senales. El orden es fijo a proposito: la misma clasificacion se tiene
     * que leer igual cada vez que se muestra.
     */
    public fun motivos(clasificacion: Clasificacion): List<String> =
        Senal.entries.filter { it in clasificacion.senales }.map(::motivo)

    /**
     * La confianza como porcentaje entero.
     *
     * Se formatea aqui, sin `Locale`, porque el resultado tiene que ser el
     * mismo en cualquier telefono: lo que se muestra en la pantalla es lo
     * mismo que se guarda y lo mismo que se compara despues en la medicion.
     */
    public fun confianzaEnPorcentaje(confianza: Double): String =
        "${(confianza * CIEN).roundToInt()}%"

    private const val CIEN = 100.0
}
