package pe.antiextorsion.rules.remoto

/**
 * Por que no se pudo obtener un veredicto.
 *
 * Existe como tipo propio, y no como un `null`, porque el SPEC obliga a
 * distinguir "el modelo dijo que es normal" de "no se pudo preguntar". Un
 * `null` convertido en OTRO seria el peor fallo posible de esta app: el
 * usuario no se enteraria de nada.
 */
public enum class MotivoDeFallo(public val explicacion: String) {
    /** No habia conexion cuando se intento. */
    SIN_RED("no habia conexion"),

    /** Se pidio y no contesto dentro del plazo (SPEC C3b). */
    TIEMPO_AGOTADO("el servicio no contesto a tiempo"),

    /** Contesto con un error. */
    ERROR_DEL_SERVIDOR("el servicio devolvio un error"),

    /**
     * Este telefono gasto su tope de consultas del dia (SPEC F2).
     *
     * Es un motivo propio y no un error del servidor porque **no es un fallo**:
     * el servicio funciono y dijo que no. Quien reintenta no debe gastar
     * intentos en esto, porque el tope se reinicia al dia siguiente y no hay
     * nada que arreglar mientras tanto.
     */
    TOPE_ALCANZADO("este telefono gasto su tope de consultas de hoy"),

    /** Contesto algo que no se pudo leer. */
    RESPUESTA_ILEGIBLE("la respuesta no se pudo leer"),

    /** Contesto una clase que no es ninguna de las tres del SPEC. */
    CLASE_DESCONOCIDA("la respuesta trae una clase que no existe"),

    /** Contesto una confianza que no esta entre 0 y 1. */
    CONFIANZA_FUERA_DE_RANGO("la respuesta trae una confianza imposible"),

    /** Algo fallo que no se habia previsto. */
    ERROR_INESPERADO("fallo algo que no se habia previsto"),
}

/** Lo que devuelve el clasificador remoto: un veredicto, o la razon de no tenerlo. */
public sealed interface RespuestaRemota {

    /** Hay veredicto. */
    public data class Exito(val veredicto: Veredicto) : RespuestaRemota

    /** No hay veredicto, por [motivo]. */
    public data class Fallo(val motivo: MotivoDeFallo) : RespuestaRemota
}

/**
 * Clasifica el texto de un SMS fuera del telefono.
 *
 * `core-rules` declara la interfaz y **no** la implementa: aqui no hay red ni
 * dependencias de Android (lo verifica `ReglaDeDependenciaTest`). La
 * implementacion real vive en `app` y habla con el proxy; en la JVM se prueba
 * con un falso.
 *
 * Recibe **solo el texto**, ya anonimizado por quien llama. No recibe el
 * remitente ni el identificador del dispositivo, y esa es la forma de
 * garantizar el criterio C11: lo que esta firma no acepta no puede salir del
 * telefono por este camino.
 *
 * El contrato es que **no lanza**: los fallos se devuelven como
 * [RespuestaRemota.Fallo]. [AnalizadorDeMensaje] igual atrapa lo que se
 * escape, porque el receptor de SMS corre en un `BroadcastReceiver`, donde una
 * excepcion sin atrapar mata el proceso.
 *
 * Es `fun interface` para que un falso de prueba sea una lambda y no una
 * clase de ocho lineas. No cambia nada del contrato.
 */
public fun interface ClasificadorRemoto {
    public fun clasificar(texto: String): RespuestaRemota
}
