import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.detekt)
}

/**
 * La direccion del proxy y la clave publica del hospedaje, desde
 * `local.properties`, que NO esta en git.
 *
 * Por que no estan en el repositorio: la direccion del proxy a la vista de
 * cualquiera que clone invita a gastarle el credito de la API, y una clave en
 * un archivo versionado acaba en el historial para siempre. Nada de esto es la
 * clave de la API de IA, que no sale del proxy (criterio C15).
 *
 * Consecuencia que hay que saber: el APK que construye el CI sale SIN
 * configurar, asi que compila e instala pero no clasifica. La pantalla lo dice.
 * Si manana el APK del CI tiene que clasificar, los valores entran como
 * secretos del repositorio y se leen aqui desde el entorno, que es lo que ya
 * hace `secreto`.
 */
val propiedadesLocales = Properties().apply {
    val archivo = rootProject.file("local.properties")
    if (archivo.exists()) {
        archivo.inputStream().use { load(it) }
    }
}

fun secreto(nombre: String): String {
    val valor = propiedadesLocales.getProperty(nombre) ?: System.getenv(nombre) ?: ""
    // Se rechaza en vez de escaparlo: un valor con comillas dentro romperia el
    // BuildConfig generado, y ni una URL ni una clave las llevan.
    require(valor.none { it == '"' || it == '\\' || it == '\n' }) {
        "$nombre no puede llevar comillas, barras invertidas ni saltos de linea"
    }
    return valor
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
}

android {
    namespace = "pe.antiextorsion.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "pe.antiextorsion.app"
        // El SPEC seccion 6 exige Android 10 o superior: API 29.
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        buildConfigField("String", "PROXY_URL", "\"${secreto("PROXY_URL")}\"")
        buildConfigField("String", "PROXY_CLAVE", "\"${secreto("PROXY_CLAVE")}\"")
        // T10 y T11: el servidor de reportes y de la lista vetada. Usa la
        // misma clave publica que el proxy, porque es el mismo proyecto.
        buildConfigField("String", "SERVIDOR_URL", "\"${secreto("SERVIDOR_URL")}\"")
    }

    buildFeatures {
        // El campo de prueba del filtrado de llamadas se enciende con
        // BuildConfig.DEBUG, y la direccion del proxy entra por aqui, asi que
        // la clase tiene que generarse. Se declara explicito y no por defecto,
        // porque el defecto cambio en AGP 8.
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    lint {
        // El PLAN seccion 3: el CI corta con cualquier hallazgo Fatal o Error.
        abortOnError = true
        checkDependencies = true

        // La unica regla apagada, y con motivo. Esta comprueba que la app se
        // pueda instalar en un Chromebook, y para eso pide declarar la
        // telefonia como no obligatoria. Seria mentira: sin telefonia esta app
        // no hace nada. El SPEC seccion 6 fija Android y un solo dispositivo
        // de prueba; ChromeOS esta fuera del alcance del proyecto.
        //
        // No se apaga ninguna regla mas. Si aparece otro hallazgo de error, se
        // arregla el codigo.
        disable += "PermissionImpliesUnsupportedChromeOsHardware"
    }
}

kotlin {
    jvmToolchain(17)
    compilerOptions {
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    implementation(project(":core-rules"))
}
