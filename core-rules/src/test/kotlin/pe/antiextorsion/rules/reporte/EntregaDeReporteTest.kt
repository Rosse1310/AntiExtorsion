package pe.antiextorsion.rules.reporte

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Que hace la cola con un reporte segun lo que contesto el servidor (SPEC F5,
 * casos borde de sin conexion y error del servidor).
 */
class EntregaDeReporteTest {

    @Test
    fun `un 200 saca el reporte de la cola`() {
        assertEquals(EntregaDeReporte.ENTREGADO, EntregaDeReporte.segun(200))
    }

    @Test
    fun `un 204 tambien es entregado`() {
        assertEquals(EntregaDeReporte.ENTREGADO, EntregaDeReporte.segun(204))
    }

    /**
     * Un error del servidor no es culpa del reporte: se vuelve a intentar.
     * Perder el reporte seria perder un voto de veto sin que nadie se entere.
     */
    @Test
    fun `un error del servidor se reintenta`() {
        assertEquals(EntregaDeReporte.REINTENTAR, EntregaDeReporte.segun(500))
        assertEquals(EntregaDeReporte.REINTENTAR, EntregaDeReporte.segun(503))
    }

    /** Una clave mal puesta o una funcion sin publicar se arreglan en el servidor. */
    @Test
    fun `un problema de configuracion del servidor se reintenta`() {
        assertEquals(EntregaDeReporte.REINTENTAR, EntregaDeReporte.segun(401))
        assertEquals(EntregaDeReporte.REINTENTAR, EntregaDeReporte.segun(404))
        assertEquals(EntregaDeReporte.REINTENTAR, EntregaDeReporte.segun(429))
    }

    /**
     * Un 400 es que el servidor rechazo los datos del reporte. Reintentar el
     * mismo reporte daria el mismo 400 para siempre, y la cola no se vaciaria.
     */
    @Test
    fun `un reporte que el servidor rechaza por sus datos se descarta`() {
        assertEquals(EntregaDeReporte.DESCARTAR, EntregaDeReporte.segun(400))
    }

    /** Sin respuesta (sin red, tiempo agotado) el codigo no existe. */
    @Test
    fun `sin respuesta se reintenta`() {
        assertEquals(EntregaDeReporte.REINTENTAR, EntregaDeReporte.segun(null))
    }
}
