// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: este archivo decide con que
// credenciales se habla con el proxy.
package pe.antiextorsion.app.remoto

import pe.antiextorsion.app.BuildConfig

/**
 * Donde esta el proxy y con que clave se le habla (SPEC F2, tarea T24).
 *
 * **Que clave es esta y que clave no es.** Es la clave publica del hospedaje
 * (la "publishable key" del proyecto de Supabase), la que sirve para que la
 * puerta de entrada acepte la peticion. **No es la clave de la API de IA**, que
 * no entra en el APK ni en el repositorio y vive solo dentro del proxy como
 * variable de entorno (criterio C15, y el paso 4/6 del CI lo comprueba
 * buscandola en el APK).
 *
 * **Por que puede venir vacio.** Los valores salen de `local.properties`, que
 * no esta en git. El APK que construye el CI sale, entonces, **sin configurar**:
 * compila, se instala y detecta la recepcion de SMS, pero no clasifica. Eso es
 * deliberado y no un descuido: meter la direccion del proxy en el repositorio
 * la deja a la vista de cualquiera que clone, y meter la clave en un secreto
 * del CI es un paso que conviene dar a proposito, no de rebote.
 *
 * Cuando falta, [hayProxy] es false y la pantalla tiene que **decirlo**. Una
 * pantalla que dijera "deteccion activa" sin proxy configurado seria el mismo
 * fallo que ya se pago una vez en este proyecto.
 *
 * Como configurarlo, en `local.properties` de la raiz del repositorio:
 *
 * ```
 * PROXY_URL=https://<ref>.supabase.co/functions/v1/clasificar
 * PROXY_CLAVE=<la clave publica del proyecto>
 * ```
 */
internal object Ajustes {

    /** La direccion del proxy, o vacio si no se configuro. */
    internal val urlDelProxy: String = BuildConfig.PROXY_URL.trim()

    /** La clave publica del hospedaje, o vacio si no se configuro. */
    internal val claveDelProxy: String = BuildConfig.PROXY_CLAVE.trim()

    /**
     * Si hay a donde preguntar.
     *
     * Solo exige la direccion. La clave puede quedar vacia a proposito: si la
     * funcion se despliega sin exigir autenticacion, no hace falta, y exigirla
     * aqui impediria una prueba que si puede funcionar. Si el hospedaje la
     * exige y falta, la respuesta sera un 401 y el motivo del fallo lo dira.
     */
    internal val hayProxy: Boolean
        get() = urlDelProxy.isNotEmpty()

    /**
     * La direccion base del servidor de reportes y de la lista vetada (T10 y
     * T11), sin barra al final, o vacio si no se configuro. Habla con la misma
     * [claveDelProxy], porque es el mismo proyecto de Supabase.
     */
    internal val urlDelServidor: String = BuildConfig.SERVIDOR_URL.trim().trimEnd('/')

    /** Si hay a donde reportar y de donde descargar la lista. */
    internal val hayServidor: Boolean
        get() = urlDelServidor.isNotEmpty()
}
