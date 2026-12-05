package pe.antiextorsion.rules.evaluacion

import pe.antiextorsion.rules.Clase

/**
 * Mide el clasificador contra un conjunto etiquetado y produce el [Informe]
 * con el que se responden C1 y C2 del SPEC.
 *
 * Recibe la clasificacion como una funcion de id a clase, y no el
 * [pe.antiextorsion.rules.Clasificador] directamente, para poder probar el
 * evaluador con predicciones fijas. Si el evaluador se equivocara, toda la
 * medicion del proyecto se equivocaria con el, y seria el ultimo lugar donde
 * alguien iria a buscar el error.
 */
public class Evaluador(private val clasificar: (String) -> Clase) {

    /** Evalua el conjunto. */
    public fun evaluar(mensajes: List<MensajeEtiquetado>): Informe {
        val matriz = mutableMapOf<Pair<Clase, Clase>, Int>()
        val errores = mutableListOf<Error>()

        mensajes.forEach { mensaje ->
            val obtenida = clasificar(mensaje.id)
            val celda = mensaje.etiqueta to obtenida
            matriz[celda] = (matriz[celda] ?: 0) + 1
            if (obtenida != mensaje.etiqueta) {
                errores.add(Error(mensaje, obtenida))
            }
        }

        return Informe(matriz, errores)
    }
}
