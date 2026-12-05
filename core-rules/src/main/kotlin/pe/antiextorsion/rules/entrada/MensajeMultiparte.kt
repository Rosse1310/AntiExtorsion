package pe.antiextorsion.rules.entrada

/**
 * Un SMS de mas de 160 caracteres llega al telefono partido en varias piezas.
 *
 * Esta clase existe por una razon que no es cosmetica: el corte entre piezas
 * cae donde cae, a veces en medio de una palabra, asi que **se clasifica el
 * mensaje completo, nunca cada pieza**. Si se clasificara pieza por pieza, una
 * amenaza partida por la mitad desapareceria de las dos.
 */
public object MensajeMultiparte {

    /**
     * Une las piezas en el orden en que llegaron, sin meter nada entre ellas.
     *
     * Sin separador a proposito: el corte de un SMS multiparte no es un corte
     * de palabra ni de linea, asi que agregar un espacio inventaria una
     * separacion que el mensaje original no tiene.
     */
    public fun unir(partes: List<String>): String = partes.joinToString(separator = "")
}
