package pe.antiextorsion.rules

/**
 * Las siete senales de intencion del SPEC F2.
 *
 * Una senal no es una palabra: es un indicio de para que se escribio el
 * mensaje. Por eso el clasificador puntua senales y no palabras sueltas, y por
 * eso puede explicar su decision al usuario (SPEC F3 exige mostrar las senales
 * encendidas en lenguaje llano).
 */
public enum class Senal {
    /** Dano a la persona o a los suyos si no cumple. Define la extorsion. */
    AMENAZA,

    /** Urgencia con fecha limite. Aparece en extorsion y en estafa. */
    PLAZO,

    /** Monto o canal de pago. Aparece en extorsion y en estafa. */
    DINERO,

    /** Orden de no avisar a nadie. Exclusiva de la extorsion. */
    SILENCIO,

    /** Se hace pasar por un banco, una operadora o una entidad publica. */
    SUPLANTACION,

    /** Direccion web, acortador o dominio que imita una marca. */
    ENLACE,

    /** Recompensa que nadie pidio. */
    PREMIO,
}
