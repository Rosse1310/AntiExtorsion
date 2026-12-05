plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.detekt)
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    testImplementation(kotlin("test"))
    // Solo para la guardia de privacidad sobre la jerarquia de eventos.
    testImplementation(kotlin("reflect"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
    }
}

// Las dos formas de correr el clasificador desde la consola, sin Android.
//
//   ./gradlew evaluar -Pconjunto=ruta/al/conjunto.csv
//   ./gradlew clasificar -Pmensaje="paga hoy o te buscamos"
//
// `evaluar` devuelve codigo distinto de cero si los umbrales C1 y C2 del SPEC
// no se cumplen, de modo que la medicion sea una comprobacion y no una lectura.

private val CLASE_PRINCIPAL = "pe.antiextorsion.rules.evaluacion.Principal"

tasks.register<JavaExec>("evaluar") {
    group = "verification"
    description = "Mide el clasificador contra un conjunto etiquetado (C1 y C2 del SPEC)."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set(CLASE_PRINCIPAL)
    // Desde la raiz del repositorio, para que -Pconjunto=datos/prueba.csv sea
    // la ruta que el usuario escribe y no una relativa a este modulo.
    workingDir = rootDir
    args("evaluar", project.findProperty("conjunto")?.toString() ?: "")
}

tasks.register<JavaExec>("clasificar") {
    group = "verification"
    description = "Clasifica un solo mensaje y muestra sus senales."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set(CLASE_PRINCIPAL)
    args("clasificar", project.findProperty("mensaje")?.toString() ?: "")
}
