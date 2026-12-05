#!/usr/bin/env bash
# CI en un comando. Lo corre GitHub Actions y lo corres tu antes de cada PR.
#
#   scripts/ci.sh
#
# Pasos, en orden, cortando al primer fallo:
#   1. detekt            analisis estatico. Cero hallazgos de severidad error.
#   2. Android Lint      corta con cualquier hallazgo Fatal o Error.
#   3. compilacion       el compilador de Kotlin es el verificador de tipos,
#                        con allWarningsAsErrors.
#   4. clave en el APK   falla si el binario contiene algo con forma de clave
#                        de API (SPEC C15). La clave vive solo en el proxy.
#   5. pruebas            core-rules completo, el buscador de claves y el
#                        contrato del proxy.
#   6. pruebas SQL       la regla de veto, en Postgres.
#
# Los pasos 2, 3 y 4 del modulo Android necesitan el SDK de Android. Si no esta,
# el script se detiene y lo dice. Para correr solo lo que no necesita el SDK,
# exporta CI_SIN_ANDROID=1: entonces termina diciendo "CI PARCIAL" y deja claro
# que se omitio, en vez de pasar en verde como si hubiera corrido todo.
set -euo pipefail

raiz="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "${raiz}"

sdk_android() {
    [[ -n "${ANDROID_HOME:-}" && -d "${ANDROID_HOME}" ]] && return 0
    [[ -n "${ANDROID_SDK_ROOT:-}" && -d "${ANDROID_SDK_ROOT}" ]] && return 0
    [[ -f "${raiz}/local.properties" ]] && grep -q '^sdk.dir=' "${raiz}/local.properties" && return 0
    return 1
}

paso() { echo; echo "=== $* ==="; }

con_android=1
if ! sdk_android; then
    if [[ "${CI_SIN_ANDROID:-}" == "1" ]]; then
        con_android=0
    else
        echo "FALTA: no se encontro el SDK de Android." >&2
        echo "       Define ANDROID_HOME, o sdk.dir en local.properties." >&2
        echo "       Para correr solo lo que no lo necesita: CI_SIN_ANDROID=1 scripts/ci.sh" >&2
        exit 1
    fi
fi

if [[ "${con_android}" == "1" ]]; then
    paso "1/6 detekt"
    ./gradlew detekt

    paso "2/6 Android Lint"
    ./gradlew :app:lintDebug

    paso "3/6 compilacion del APK de depuracion"
    ./gradlew :app:assembleDebug

    # Va DESPUES de compilar, porque busca en el APK que se acaba de producir.
    # Si el APK no esta, el buscador falla en vez de pasar en verde.
    paso "4/6 la clave de la API no esta en el APK"
    "${raiz}/scripts/buscar-clave-en-apk.sh"
else
    # detekt SI corre entero sin el SDK de Android: analiza las fuentes y no
    # necesita android.jar. Lo que necesita es un JDK 17, que es el toolchain
    # del modulo app. Antes aqui solo se analizaba core-rules, y por eso cinco
    # hallazgos de detekt en codigo de `app` se escaparon hasta el CI
    # (2026-11-28, PR #29), que cuesta cinco minutos por intento.
    paso "1/6 detekt"
    ./gradlew detekt

    echo "OMITIDO 2/6 Android Lint: falta el SDK de Android"
    echo "OMITIDO 3/6 compilacion del APK: falta el SDK de Android"
    echo "OMITIDO 4/6 busqueda de la clave en el APK: no hay APK que mirar"
fi

paso "5/6 pruebas JVM"
./gradlew :core-rules:test

# El buscador de claves es un script de shell, asi que sus pruebas no las
# corre Gradle. Van aqui para que una corrida del CI las ejecute siempre: un
# buscador roto no avisa de que esta roto, se queda callado en verde.
"${raiz}/scripts/tests/buscar-clave-en-apk_test.sh"

# El contrato del proxy es TypeScript, asi que tampoco lo corre Gradle. Es lo
# que impone el criterio C11 en el servidor, de modo que no puede quedarse sin
# ejecutar: si falta Node o es demasiado viejo para leer TypeScript, el CI se
# pone rojo y lo dice, en vez de omitirlo en silencio.
echo
echo "--- contrato del proxy ---"
if ! command -v node >/dev/null 2>&1; then
    echo "FALLA: no hay node, y las pruebas del contrato del proxy lo necesitan." >&2
    echo "       Hace falta Node 22.18 o mas nuevo, que lee TypeScript sin compilar." >&2
    exit 1
fi
# Un Node viejo no dice "soy viejo": tira ERR_UNKNOWN_FILE_EXTENSION ".ts", que
# parece un fallo del contrato y no del entorno (2026-11-30, Node 20.19).
if ! node -e 'const [a,b]=process.versions.node.split(".").map(Number); process.exit(a>22||(a===22&&b>=18)?0:1)'; then
    echo "FALLA: Node $(node --version) es demasiado viejo para las pruebas del contrato del proxy." >&2
    echo "       Hace falta Node 22.18 o mas nuevo, que lee TypeScript sin compilar." >&2
    exit 1
fi
node --test "${raiz}/proxy/supabase/functions/clasificar/contrato_test.ts"

paso "6/6 pruebas SQL del servidor"
"${raiz}/server/tests/run.sh"

echo
if [[ "${con_android}" == "1" ]]; then
    echo "CI OK"
else
    echo "CI PARCIAL: paso todo lo que no necesita el SDK de Android."
    echo "            Los pasos 2, 3 y 4 NO se ejecutaron. En particular, la"
    echo "            busqueda de la clave en el APK no se comprobo aqui."
fi
