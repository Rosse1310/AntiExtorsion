package pe.antiextorsion.rules

/**
 * El resultado de clasificar un mensaje.
 *
 * Carga las [senales] y no solo la [clase] porque el SPEC F3 exige que la
 * alerta le muestre al usuario que se encendio, en lenguaje llano. Una
 * clasificacion que no puede explicarse no sirve para alertar a nadie: la
 * persona tiene que poder juzgar si la app acerto.
 */
public data class Clasificacion(
    val clase: Clase,
    val confianza: Double,
    val senales: Set<Senal>,
)
