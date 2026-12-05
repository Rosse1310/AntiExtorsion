package pe.antiextorsion.app

import android.app.Activity
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import pe.antiextorsion.app.remoto.Ajustes
import pe.antiextorsion.app.remoto.ClasificadorConTopeDiario
import pe.antiextorsion.app.remoto.ClienteDeProxy
import pe.antiextorsion.app.remoto.ContadorDeConsultas
import pe.antiextorsion.app.remoto.TrabajoDeSincronizacion
import pe.antiextorsion.rules.Anonimizador
import pe.antiextorsion.rules.remoto.MotivoDeFallo
import pe.antiextorsion.rules.remoto.RespuestaRemota

/**
 * La pantalla principal: el panel de estado, las cifras y la prueba rapida,
 * donde se escribe un mensaje y se ve que clase le asigna la IA y por que.
 *
 * **La prueba rapida usa la IA desde el 2026-12-05**, decidido por la duena
 * de esta copia local: antes usaba el motor de reglas, que podia contradecir
 * a la IA en plena demostracion. Lo escrito aqui sale del telefono
 * **anonimizado**, por el mismo proxy y con el mismo tope diario que los SMS,
 * y la pantalla lo dice. No se reporta al servidor ni suma a las cifras,
 * porque no es un SMS que haya llegado. El motor de reglas sigue en
 * `core-rules` como linea base de medicion (F2b, `./gradlew evaluar`).
 *
 * Esta actividad solo orquesta. Como se ve un resultado es de
 * [PanelDeResultado], los permisos de la deteccion automatica son de
 * [PanelDeDeteccion] y el rol de filtrado de llamadas es de
 * [PanelDeLlamadas].
 */
public class DetectorActivity : Activity() {

    private lateinit var entrada: EditText
    private lateinit var analizar: Button
    private lateinit var alertaTitulo: TextView
    private lateinit var alertaDetalle: TextView
    private lateinit var resultado: PanelDeResultado
    private lateinit var estado: PanelDeEstado
    private lateinit var cifras: PanelDeCifras
    private lateinit var deteccion: PanelDeDeteccion
    private lateinit var llamadas: PanelDeLlamadas

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // La tarjeta de cabecera del panel ya dice el nombre de la app; la
        // barra de titulo del sistema lo repetia y ocupaba espacio.
        actionBar?.hide()
        setContentView(construirPantalla())
        resultado.limpiar()
        mostrarLaAlerta()
        // SPEC F7: la lista vetada se descarga al iniciar y cada 6 horas. La
        // vuelta inmediata envia tambien los reportes que quedaran en cola.
        TrabajoDeSincronizacion.programar(this)
        TrabajoDeSincronizacion.programarPeriodico(this)
    }

    /**
     * Si la app se abrio pulsando una notificacion, el intent trae la razon que
     * dio el clasificador y aqui se muestra.
     *
     * Es el otro extremo de la decision del 2026-11-28: la notificacion lleva
     * una frase fija, y la razon, que la escribio un modelo y podria citar el
     * mensaje, se ve solo aqui dentro.
     *
     * Se lee en `onCreate` y no en `onNewIntent` porque esta actividad usa el
     * modo de lanzamiento normal: pulsar la notificacion crea una instancia
     * nueva, asi que `onNewIntent` no llegaria a ejecutarse nunca.
     */
    private fun mostrarLaAlerta() {
        val detalle = intent?.getStringExtra(Alertas.EXTRA_DETALLE).orEmpty()
        if (detalle.isBlank()) {
            alertaTitulo.visibility = View.GONE
            alertaDetalle.visibility = View.GONE
            return
        }
        alertaTitulo.text = intent?.getStringExtra(Alertas.EXTRA_TITULO).orEmpty()
        alertaDetalle.text = getString(R.string.alerta_detalle_cuerpo, detalle)
        alertaTitulo.visibility = View.VISIBLE
        alertaDetalle.visibility = View.VISIBLE
    }

    override fun onResume() {
        super.onResume()
        refrescarTodo()
    }

    private fun refrescarTodo() {
        estado.refrescar()
        cifras.refrescar()
        deteccion.refrescar()
        llamadas.refrescar()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refrescarTodo()
    }

    private fun construirPantalla(): ViewGroup {
        entrada = EditText(this).apply {
            setHint(R.string.detector_pista)
            minLines = LINEAS_DE_ENTRADA
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            gravity = Gravity.TOP or Gravity.START
        }
        alertaTitulo = Vistas.texto(this, tamano = Vistas.TAMANO_ETIQUETA)
        alertaDetalle = Vistas.texto(this, tamano = Vistas.TAMANO_CUERPO)
        resultado = PanelDeResultado(this)
        estado = PanelDeEstado(this)
        cifras = PanelDeCifras(this)
        deteccion = PanelDeDeteccion(this)
        llamadas = PanelDeLlamadas(this)

        // El orden es el de la maqueta aprobada el 2026-12-04: lo que la
        // persona quiere saber al abrir (si esta protegida y que ha llegado)
        // arriba, la prueba manual despues, y los botones de ajustes al final.
        val columna = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val margen = Vistas.enPixeles(this@DetectorActivity, Vistas.MARGEN_DP)
            setPadding(margen, margen, margen, margen)
            addView(alertaTitulo)
            addView(alertaDetalle)
            addView(estado.vista)
            addView(cifras.vista, Vistas.conMargenArriba(context))
            addView(seccion(R.string.detector_titulo))
            addView(Vistas.texto(context, R.string.detector_ayuda, Vistas.TAMANO_AVISO))
            addView(entrada)
            analizar = Vistas.boton(context, R.string.detector_analizar) { analizar() }
            addView(analizar)
            addView(resultado.vista)
            addView(seccion(R.string.inicio_ajustes))
            addView(deteccion.vista)
            addView(llamadas.vista)
        }

        return ScrollView(this).apply {
            addView(columna)
            // Desde Android 15, con targetSdk 35, el sistema dibuja la app de
            // borde a borde y la cabecera quedaba tapada por la barra de estado
            // (visto en el emulador el 2026-12-04). Aqui se deja ese hueco.
            // En Android 10 (minSdk) el sistema nunca dibuja de borde a borde,
            // y por eso basta con hacerlo desde Android 11, donde existe la API.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                setOnApplyWindowInsetsListener { vista, bordes ->
                    val tipos = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                    val barras = bordes.getInsets(tipos)
                    vista.setPadding(barras.left, barras.top, barras.right, barras.bottom)
                    bordes
                }
            }
        }
    }

    /** El titulo de una seccion, en negrita y con aire encima para separarla de la anterior. */
    private fun seccion(titulo: Int): TextView =
        Vistas.texto(this, titulo, Vistas.TAMANO_ETIQUETA).apply {
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = Vistas.conMargenArriba(context, MARGEN_DE_SECCION_DP)
        }

    private fun analizar() {
        val texto = entrada.text.toString()
        when {
            texto.isBlank() -> resultado.limpiar()
            !Ajustes.hayProxy -> resultado.sinClasificador()
            else -> preguntarALaIa(texto)
        }
    }

    /**
     * Pregunta al proxy en otro hilo, porque la red no puede correr en el
     * principal, y pinta la respuesta al volver.
     *
     * El texto se anonimiza antes de salir, igual que el de un SMS. Pasa por
     * el tope diario de consultas, para que la prueba manual no gaste mas
     * credito que el que se le permite a un telefono.
     *
     * Las esperas son mas largas que las del receptor de SMS: aqui no hay un
     * tope de 5 s que cuidar, y la primera consulta del dia puede tardar mas
     * de 4 s mientras el proxy arranca (medido el 2026-12-04).
     */
    // La excepcion no se registra: su mensaje podria arrastrar el texto.
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private fun preguntarALaIa(texto: String) {
        resultado.analizando()
        analizar.isEnabled = false
        val anonimizado = Anonimizador.anonimizar(texto)
        Thread {
            val respuesta = try {
                ClasificadorConTopeDiario(
                    ClienteDeProxy(
                        esperaDeConexionMillis = ESPERA_DE_CONEXION_MILLIS,
                        esperaDeLecturaMillis = ESPERA_DE_LECTURA_MILLIS,
                    ),
                    ContadorDeConsultas(applicationContext),
                ).clasificar(anonimizado)
            } catch (fallo: RuntimeException) {
                RespuestaRemota.Fallo(MotivoDeFallo.ERROR_INESPERADO)
            }
            runOnUiThread {
                if (!isDestroyed) {
                    analizar.isEnabled = true
                    when (respuesta) {
                        is RespuestaRemota.Exito -> resultado.mostrar(respuesta.veredicto)
                        is RespuestaRemota.Fallo -> resultado.fallo(respuesta.motivo)
                    }
                }
            }
        }.start()
    }

    private companion object {
        const val LINEAS_DE_ENTRADA = 4
        const val MARGEN_DE_SECCION_DP = 24
        const val ESPERA_DE_CONEXION_MILLIS = 10_000
        const val ESPERA_DE_LECTURA_MILLIS = 20_000
    }
}
