package pe.antiextorsion.rules.evaluacion

import pe.antiextorsion.rules.Clase
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * El formato del conjunto esta fijado en la guia de etiquetado:
 * id,texto,etiqueta,etiquetador,fecha,origen,conjunto
 *
 * El texto va entre comillas dobles, las comillas internas se doblan y puede
 * contener comas y saltos de linea, porque los SMS los contienen.
 */
class LectorCsvTest {
    private val cabecera = "id,texto,etiqueta,etiquetador,fecha,origen,conjunto"

    @Test
    fun `lee una fila simple`() {
        val mensajes = LectorCsv.leer("$cabecera\n1,\"hola\",OTRO,JL,2026-11-20,real,prueba")

        assertEquals(1, mensajes.size)
        assertEquals("1", mensajes[0].id)
        assertEquals("hola", mensajes[0].texto)
        assertEquals(Clase.OTRO, mensajes[0].etiqueta)
    }

    @Test
    fun `un texto entre comillas puede contener comas`() {
        val mensajes = LectorCsv.leer(
            "$cabecera\n1,\"paga hoy, o te buscamos\",EXTORSION,JL,,real,prueba",
        )

        assertEquals("paga hoy, o te buscamos", mensajes[0].texto)
    }

    @Test
    fun `las comillas internas vienen dobladas`() {
        val mensajes = LectorCsv.leer(
            "$cabecera\n1,\"dijo \"\"paga\"\" y colgo\",OTRO,JL,,real,prueba",
        )

        assertEquals("dijo \"paga\" y colgo", mensajes[0].texto)
    }

    @Test
    fun `un texto entre comillas puede contener saltos de linea`() {
        val mensajes = LectorCsv.leer(
            "$cabecera\n1,\"primera linea\nsegunda linea\",OTRO,JL,,real,prueba",
        )

        assertEquals("primera linea\nsegunda linea", mensajes[0].texto)
        assertEquals(1, mensajes.size)
    }

    @Test
    fun `salta las lineas en blanco`() {
        val mensajes = LectorCsv.leer(
            "$cabecera\n\n1,\"hola\",OTRO,JL,,real,prueba\n\n",
        )

        assertEquals(1, mensajes.size)
    }

    @Test
    fun `una etiqueta desconocida es un error con el numero de fila`() {
        val error = assertFailsWith<IllegalArgumentException> {
            LectorCsv.leer("$cabecera\n1,\"hola\",SPAM,JL,,real,prueba")
        }

        assertTrue(error.message!!.contains("SPAM"))
        assertTrue(error.message!!.contains("2"), "deberia decir en que fila: ${error.message}")
    }

    @Test
    fun `una cabecera distinta es un error`() {
        val error = assertFailsWith<IllegalArgumentException> {
            LectorCsv.leer("id,mensaje,clase\n1,\"hola\",OTRO")
        }

        assertTrue(error.message!!.contains("cabecera"))
    }

    @Test
    fun `una fila con menos columnas es un error con el numero de fila`() {
        val error = assertFailsWith<IllegalArgumentException> {
            LectorCsv.leer("$cabecera\n1,\"hola\",OTRO")
        }

        assertTrue(error.message!!.contains("2"))
    }

    @Test
    fun `un identificador repetido es un error`() {
        // Dos filas con el mismo id suelen ser el mismo mensaje pegado dos
        // veces, y eso infla la medicion sin que nadie lo note.
        val error = assertFailsWith<IllegalArgumentException> {
            LectorCsv.leer(
                "$cabecera\n1,\"hola\",OTRO,JL,,real,prueba\n1,\"chau\",OTRO,JL,,real,prueba",
            )
        }

        assertTrue(error.message!!.contains("repetido"))
    }

    @Test
    fun `un conjunto vacio es un error, no un informe perfecto`() {
        // Medir sobre cero mensajes daria metricas sin sentido que parecerian
        // buenas. Mejor fallar.
        assertFailsWith<IllegalArgumentException> { LectorCsv.leer(cabecera) }
    }
}
