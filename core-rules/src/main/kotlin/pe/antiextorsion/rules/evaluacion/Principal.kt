package pe.antiextorsion.rules.evaluacion

import pe.antiextorsion.rules.Clasificador
import pe.antiextorsion.rules.DetectorSenales
import pe.antiextorsion.rules.Lexico
import java.io.File
import kotlin.system.exitProcess

/**
 * Dos formas de correr el clasificador desde la consola, sin Android.
 *
 *   ./gradlew evaluar -Pconjunto=ruta/al/conjunto.csv
 *   ./gradlew clasificar -Pmensaje="paga hoy o te buscamos"
 *
 * La primera mide C1 y C2 y devuelve codigo distinto de cero si los umbrales
 * del SPEC no se cumplen, de modo que la medicion es una comprobacion y no una
 * lectura. La segunda sirve para ver el detector decidir sobre un mensaje
 * cualquiera, con las senales que encendio.
 */
public object Principal {
    private const val SALIDA_ERROR = 1

    @JvmStatic
    public fun main(args: Array<String>) {
        val clasificador = Clasificador(DetectorSenales(Lexico.porDefecto()))

        when (args.firstOrNull()) {
            "evaluar" -> evaluar(clasificador, args.getOrNull(1))
            "clasificar" -> clasificar(clasificador, args.drop(1).joinToString(" "))
            else -> {
                println("uso: evaluar <ruta.csv> | clasificar <texto del mensaje>")
                exitProcess(SALIDA_ERROR)
            }
        }
    }

    private fun evaluar(clasificador: Clasificador, ruta: String?) {
        if (ruta.isNullOrBlank()) {
            println("falta la ruta del conjunto: ./gradlew evaluar -Pconjunto=ruta.csv")
            exitProcess(SALIDA_ERROR)
        }
        val archivo = File(ruta)
        if (!archivo.isFile) {
            println("no existe el archivo: $ruta")
            exitProcess(SALIDA_ERROR)
        }

        val mensajes = LectorCsv.leer(archivo.readText())
        val porId = mensajes.associateBy { it.id }
        val informe = Evaluador { id ->
            clasificador.clasificar(porId.getValue(id).texto).clase
        }.evaluar(mensajes)

        println(informe.comoTexto())

        val errores = informe.errores()
        if (errores.isNotEmpty()) {
            println("Mensajes mal clasificados (${errores.size}):")
            errores.forEach { error ->
                println(
                    "  [${error.mensaje.id}] esperada ${error.mensaje.etiqueta}, " +
                        "obtenida ${error.obtenida}",
                )
                println("      ${error.mensaje.texto.take(ANCHO_RECORTE)}")
            }
            println()
        }

        if (informe.incumplimientos().isNotEmpty()) {
            exitProcess(SALIDA_ERROR)
        }
    }

    private fun clasificar(clasificador: Clasificador, texto: String) {
        if (texto.isBlank()) {
            println("falta el mensaje: ./gradlew clasificar -Pmensaje=\"...\"")
            exitProcess(SALIDA_ERROR)
        }
        val r = clasificador.clasificar(texto)
        println("mensaje:   $texto")
        println("clase:     ${r.clase}")
        println("confianza: %.2f".format(r.confianza))
        println(
            "senales:   " + if (r.senales.isEmpty()) {
                "ninguna"
            } else {
                r.senales.joinToString()
            },
        )
    }

    private const val ANCHO_RECORTE = 100
}
