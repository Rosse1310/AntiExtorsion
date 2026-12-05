package pe.antiextorsion.rules.evaluacion

import pe.antiextorsion.rules.Clase

/** Un mensaje del conjunto, con la etiqueta que le puso una persona. */
public data class MensajeEtiquetado(
    val id: String,
    val texto: String,
    val etiqueta: Clase,
)
