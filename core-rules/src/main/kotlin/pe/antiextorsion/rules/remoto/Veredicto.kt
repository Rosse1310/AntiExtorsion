package pe.antiextorsion.rules.remoto

import pe.antiextorsion.rules.Clase

/**
 * Lo que el modelo dijo de un mensaje, ya validado.
 *
 * Es deliberadamente distinto de `Clasificacion`, que es lo que devuelve el
 * motor de reglas. La diferencia no es cosmetica:
 *
 *  - `Clasificacion` carga un `Set<Senal>`, porque las reglas saben **que**
 *    encendio cada senal y la alerta las enumera (SPEC F3).
 *  - Un [Veredicto] carga un [motivo] en prosa, porque un modelo no enciende
 *    senales: da una razon. Mezclar los dos tipos haria que la pantalla
 *    tuviera que inventar senales que nadie detecto.
 *
 * [confianza] esta entre 0,0 y 1,0, garantizado por [LectorDeVeredicto]. OJO:
 * ya no se calcula contando senales, asi que el umbral de reporte heredado de
 * las reglas (0,90) no significa lo mismo y hay que reelegirlo midiendo.
 *
 * [motivo] puede quedar vacio si el modelo no dio ninguna razon. Se acepta
 * vacio a proposito: perder una deteccion de extorsion porque falto la
 * explicacion seria peor que alertar sin explicarla. La pantalla tiene que
 * decir que no hay razon, no inventarla.
 */
public data class Veredicto(
    val clase: Clase,
    val confianza: Double,
    val motivo: String,
)
