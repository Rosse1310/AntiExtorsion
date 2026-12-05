package pe.antiextorsion.rules

/**
 * Tapa los telefonos y los numeros de cuenta del cuerpo de un mensaje, antes
 * de que el texto salga del telefono (SPEC C12, tarea T22).
 *
 * **Marcado para revision humana explicita: toca datos personales.** Es el
 * ultimo sitio por el que pasa el texto antes de salir del telefono, asi que
 * un error aqui se publica.
 *
 * ## Que tapa y que no, y por que importan las dos mitades
 *
 * Tapa de menos y se filtra el numero de la victima o del extorsionador. Tapa
 * de mas y desaparece lo que hay que clasificar: si el monto saliera como
 * `[CUENTA]`, el modelo recibiria "paga [CUENTA] soles" y perderia justo el
 * dato que convierte el mensaje en una exigencia. Por eso las reglas son
 * **estrechas y con forma reconocible**, no "todo numero largo":
 *
 *  1. Un numero que empieza con `+` es un telefono, aqui o de otro pais.
 *  2. Un movil peruano, con o sin el prefijo del pais, suelto o en grupos de
 *     tres.
 *  3. Cuatro o mas grupos de cuatro digitos: un CCI o una tarjeta.
 *  4. Una tira de diez digitos o mas sin espacios: una cuenta.
 *
 * El orden es parte de la regla: los telefonos primero, porque un movil con
 * prefijo tiene once o doce digitos y la regla 4 lo etiquetaria como cuenta.
 * La etiqueta no es cosmetica: `[CUENTA]` donde habia un telefono le dice al
 * modelo que piden depositar cuando piden llamar, y eso cambia la clase.
 *
 * ## Lo que deliberadamente **no** tapa
 *
 * Montos, plazos, fechas, horas y claves de un solo uso de seis digitos. Las
 * claves no hacen falta aqui: esos mensajes vienen de remitentes cortos y
 * alfanumericos, que nunca salen del telefono (C9). La garantia esta en el
 * triaje, y hay una prueba que lo fija ahi para que nadie la busque aqui.
 *
 * ## Limite conocido
 *
 * Una cuenta escrita en grupos que no sean de cuatro (por ejemplo "123 456
 * 7890") no se tapa. Ensanchar la regla para cubrirlo se comio los montos en
 * las pruebas, asi que el limite se deja escrito en vez de cambiarlo por un
 * falso positivo que arruina la clasificacion. La prueba
 * `no queda ninguna secuencia larga de digitos despues de anonimizar` es la
 * que avisaria si aparece un formato nuevo que se escapa.
 */
public object Anonimizador {

    private const val TELEFONO = "[TELEFONO]"
    private const val CUENTA = "[CUENTA]"

    /** Un numero con `+` delante: ningun numero de cuenta se escribe asi. */
    private val INTERNACIONAL = Regex("""\+\d(?:[ .\-]?\d){7,14}""")

    /** Movil peruano con el prefijo del pais: `51`, `0051`. */
    private val MOVIL_CON_PREFIJO = Regex("""(?<!\d)(?:0051|51)[ .\-]?9(?:[ .\-]?\d){8}(?!\d)""")

    /** Movil peruano suelto: nueve digitos que empiezan con 9. */
    private val MOVIL = Regex("""(?<!\d)9(?:[ .\-]?\d){8}(?!\d)""")

    /** Cuatro o mas grupos de cuatro digitos: un CCI o una tarjeta. */
    private val CUENTA_EN_GRUPOS = Regex("""(?<!\d)\d{4}(?:[ .\-]\d{4}){3,}(?!\d)""")

    /** Diez digitos o mas seguidos, con guiones o puntos pero sin espacios. */
    private val CUENTA_SEGUIDA = Regex("""(?<!\d)\d(?:[.\-]?\d){9,}(?!\d)""")

    private val REGLAS = listOf(
        INTERNACIONAL to TELEFONO,
        MOVIL_CON_PREFIJO to TELEFONO,
        CUENTA_EN_GRUPOS to CUENTA,
        MOVIL to TELEFONO,
        CUENTA_SEGUIDA to CUENTA,
    )

    /** Devuelve el texto con los telefonos y las cuentas sustituidos. */
    public fun anonimizar(texto: String): String =
        REGLAS.fold(texto) { parcial, (patron, etiqueta) ->
            patron.replace(parcial, etiqueta)
        }
}
