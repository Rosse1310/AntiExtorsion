package pe.antiextorsion.rules.llamadas

import pe.antiextorsion.rules.Remitente

/**
 * Prepara la lista que manda el servidor para guardarla en el telefono (SPEC
 * F7, T11).
 *
 * La copia local se compara con [Remitente.clave], asi que aqui todo se lleva
 * a esa forma. Lo que no es un movil que se pueda vetar se descarta: no
 * serviria para silenciar ninguna llamada, y el servidor no deberia mandarlo.
 */
public object ListaDeVetados {

    public fun normalizar(numeros: List<String>): Set<String> =
        numeros
            .map { Remitente.desde(it) }
            .filter { it.esReportable }
            .map { it.clave }
            .toSet()
}
