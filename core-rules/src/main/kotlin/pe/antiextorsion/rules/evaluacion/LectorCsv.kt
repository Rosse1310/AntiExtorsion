package pe.antiextorsion.rules.evaluacion

import pe.antiextorsion.rules.Clase

/**
 * Lee el conjunto etiquetado en el formato que fija la guia de etiquetado:
 *
 *     id,texto,etiqueta,etiquetador,fecha,origen,conjunto
 *
 * El texto va entre comillas dobles, las comillas internas se doblan y puede
 * contener comas y saltos de linea, porque los SMS reales los contienen.
 *
 * Todo lo que este mal es un error con el numero de fila, nunca una fila que
 * se salta en silencio: un conjunto al que le faltan mensajes sin que nadie se
 * entere produce una metrica que parece buena y no significa nada.
 */
public object LectorCsv {
    private const val CABECERA = "id,texto,etiqueta,etiquetador,fecha,origen,conjunto"
    private const val COLUMNAS = 7
    private const val COMILLA = '"'
    private const val COMA = ','

    /** Lee el conjunto. Falla si la cabecera, una etiqueta o una fila estan mal. */
    public fun leer(csv: String): List<MensajeEtiquetado> {
        val filas = separarFilas(csv)
        require(filas.isNotEmpty()) { "el archivo esta vacio" }
        require(filas.first().joinToString(",") == CABECERA) {
            "la cabecera no es la esperada.\n  esperada: $CABECERA\n  recibida: " +
                filas.first().joinToString(",")
        }

        val mensajes = filas.drop(1).mapIndexed { indice, campos ->
            val fila = indice + 2
            require(campos.size == COLUMNAS) {
                "la fila $fila tiene ${campos.size} columnas y deberia tener $COLUMNAS"
            }
            MensajeEtiquetado(
                id = campos[0].trim(),
                texto = campos[1],
                etiqueta = claseDe(campos[2].trim(), fila),
            )
        }

        require(mensajes.isNotEmpty()) {
            "el conjunto no tiene ningun mensaje: medir sobre cero mensajes no significa nada"
        }
        val repetido = mensajes.groupBy { it.id }.entries.firstOrNull { it.value.size > 1 }
        require(repetido == null) {
            "identificador repetido: ${repetido?.key}. Suele ser el mismo mensaje pegado " +
                "dos veces, y eso infla la medicion"
        }

        return mensajes
    }

    private fun claseDe(nombre: String, fila: Int): Clase =
        Clase.entries.firstOrNull { it.name == nombre.uppercase() }
            ?: throw IllegalArgumentException(
                "etiqueta desconocida en la fila $fila: $nombre. " +
                    "Las validas son ${Clase.entries.joinToString()}",
            )

    /**
     * Separa el CSV en filas de campos, respetando las comillas.
     *
     * Se hace a mano y no con `split` porque un `split` por comas y saltos de
     * linea destrozaria cualquier mensaje que contenga una coma, y los
     * mensajes reales estan llenos de comas.
     */
    private fun separarFilas(csv: String): List<List<String>> = Analizador(csv).analizar()

    /** Maquina de estados minima para el CSV: dentro o fuera de comillas. */
    private class Analizador(private val csv: String) {
        private val filas = mutableListOf<List<String>>()
        private var campos = mutableListOf<String>()
        private val campo = StringBuilder()
        private var entreComillas = false
        private var posicion = 0

        fun analizar(): List<List<String>> {
            while (posicion < csv.length) {
                procesar(csv[posicion])
                posicion++
            }
            cerrarFila()
            return filas
        }

        private fun procesar(caracter: Char) {
            when {
                entreComillas && caracter == COMILLA && siguienteEsComilla() -> {
                    campo.append(COMILLA)
                    posicion++
                }
                caracter == COMILLA -> entreComillas = !entreComillas
                entreComillas -> campo.append(caracter)
                caracter == COMA -> cerrarCampo()
                caracter == '\n' -> cerrarFila()
                caracter == '\r' -> Unit
                else -> campo.append(caracter)
            }
        }

        private fun siguienteEsComilla(): Boolean =
            posicion + 1 < csv.length && csv[posicion + 1] == COMILLA

        private fun cerrarCampo() {
            campos.add(campo.toString())
            campo.setLength(0)
        }

        /** Una fila vacia no es una fila: se salta sin romper la numeracion. */
        private fun cerrarFila() {
            cerrarCampo()
            if (campos.size > 1 || campos.first().isNotBlank()) {
                filas.add(campos)
            }
            campos = mutableListOf()
        }
    }
}
