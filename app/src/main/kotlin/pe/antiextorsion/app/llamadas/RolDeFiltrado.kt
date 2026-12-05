// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: pide a la persona un rol del sistema
// que permite a esta app silenciar sus llamadas.
package pe.antiextorsion.app.llamadas

import android.app.Activity
import android.app.role.RoleManager
import android.content.Context

/**
 * El rol de filtrado de llamadas del sistema, que es lo que habilita a
 * [ServicioDeFiltrado].
 *
 * Sin este rol la app no ve ninguna llamada: no es un permiso que se pueda
 * pedir en una lista con los demas, es un rol que la persona concede en una
 * pantalla del sistema y que solo puede tener **una** app a la vez. Si la
 * persona ya le dio ese rol a otra app, el sistema le pregunta si quiere
 * cambiarla.
 *
 * El spike S1 del PLAN es justamente comprobar esto en el Galaxy A31: que la
 * pantalla del sistema aparezca y que el rol quede concedido. No se ha podido
 * verificar aqui, porque hace falta un telefono.
 */
internal object RolDeFiltrado {

    /** Si esta app tiene ahora mismo el rol. */
    internal fun loTenemos(contexto: Context): Boolean =
        gestor(contexto)?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true

    /**
     * Si el rol existe en este telefono. No en todos: un fabricante puede no
     * traerlo, y una tablet sin telefonia no lo tiene.
     */
    internal fun sePuedePedir(contexto: Context): Boolean =
        gestor(contexto)?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true

    /** Abre la pantalla del sistema donde la persona concede el rol. */
    internal fun pedir(actividad: Activity, codigo: Int) {
        val gestor = gestor(actividad) ?: return
        actividad.startActivityForResult(
            gestor.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING),
            codigo,
        )
    }

    private fun gestor(contexto: Context): RoleManager? =
        contexto.getSystemService(RoleManager::class.java)
}
