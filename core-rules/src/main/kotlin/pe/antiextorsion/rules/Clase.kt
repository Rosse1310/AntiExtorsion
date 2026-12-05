package pe.antiextorsion.rules

/**
 * Clase de un mensaje segun el SPEC seccion F1.
 *
 * Las etiquetas que ve el usuario nunca afirman: el SPEC seccion F3 exige
 * "Posible extorsionador" y "Posible estafador".
 */
public enum class Clase {
    EXTORSION,
    ESTAFA,
    OTRO,
}
