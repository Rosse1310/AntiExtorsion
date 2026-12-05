#!/usr/bin/env bash
# Pruebas del buscador de claves en el APK (SPEC C15, tarea T25).
#
#   scripts/tests/buscar-clave-en-apk_test.sh
#
# Se prueba el buscador y no el APK real: aqui no hay SDK de Android, asi que
# se arman zips de juguete con la misma forma que un APK. Es lo unico que se
# puede verificar ejecutando en este contenedor, y es lo que importa: que el
# paso del CI de verdad encuentre una clave cuando la hay y no grite cuando no.
#
# Las claves falsas se arman CONCATENANDO trozos en tiempo de ejecucion. Si
# estuvieran escritas enteras, el repositorio contendria cadenas con forma de
# clave, y los buscadores de secretos de GitHub las marcarian. El repositorio
# no debe contener ni claves falsas con forma de clave real.
set -euo pipefail

raiz="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
buscador="${raiz}/scripts/buscar-clave-en-apk.sh"

taller="$(mktemp -d)"
limpiar() { rm -rf "${taller}"; }
trap limpiar EXIT

fallos=0

afirmar() {
    local descripcion="$1" esperado="$2" obtenido="$3"
    if [[ "${esperado}" == "${obtenido}" ]]; then
        echo "  ok  ${descripcion}"
    else
        echo "  FALLO  ${descripcion}: esperaba codigo ${esperado}, dio ${obtenido}" >&2
        fallos=$((fallos + 1))
    fi
}

# Arma un zip con el nombre y el contenido que se le pasen, y devuelve su ruta.
#
# Usa `zip` si esta y si no `jar`, que viene con el JDK que el proyecto ya
# exige: Git Bash en Windows no trae `zip`.
#
# Si el zip no se crea, ABORTA. Antes no lo comprobaba, y sin `zip` las cuatro
# pruebas de "la clave se encuentra" pasaban en verde porque el buscador fallaba
# por no encontrar el archivo, no por encontrar la clave (2026-11-30).
apk_de_juguete() {
    local nombre="$1" archivo="$2" contenido="$3"
    local dir="${taller}/${nombre}"
    mkdir -p "${dir}/contenido"
    printf '%s' "${contenido}" > "${dir}/contenido/${archivo}"
    if command -v zip >/dev/null 2>&1; then
        (cd "${dir}/contenido" && zip -q -r "../${nombre}.apk" .)
    elif command -v jar >/dev/null 2>&1; then
        (cd "${dir}/contenido" && jar --create --no-manifest --file "../${nombre}.apk" .)
    fi
    if [[ ! -f "${dir}/${nombre}.apk" ]]; then
        echo "FALLA: no se pudo armar el APK de juguete '${nombre}'." >&2
        echo "       Hace falta 'zip' o 'jar' (viene con el JDK)." >&2
        exit 1
    fi
    echo "${dir}/${nombre}.apk"
}

codigo_de() {
    local salida
    salida="$("$@" 2>&1)" && echo 0 || echo $?
}

echo "==> pruebas del buscador de claves"

# Un APK limpio pasa. Lleva texto que se parece pero no lo es: la palabra
# "sk-" sola y un numero largo no son una clave, y un paso que grite con
# estos seria un paso que se desactiva a la semana.
limpio="$(apk_de_juguete limpio classes.dex 'pe.antiextorsion.app sk- 1234567890123456789012345678901234567890')"
afirmar "un APK sin claves pasa" 0 "$(codigo_de "${buscador}" "${limpio}")"

# Una clave de Anthropic se encuentra.
clave_anthropic="sk-ant-""api03-$(printf 'A%.0s' $(seq 95))"
con_anthropic="$(apk_de_juguete anthropic classes.dex "algo ${clave_anthropic} algo")"
afirmar "una clave de Anthropic se encuentra" 1 "$(codigo_de "${buscador}" "${con_anthropic}")"

# Una clave secreta generica tambien.
clave_generica="sk-""$(printf 'B%.0s' $(seq 48))"
con_generica="$(apk_de_juguete generica classes.dex "valor=${clave_generica}")"
afirmar "una clave secreta generica se encuentra" 1 "$(codigo_de "${buscador}" "${con_generica}")"

# Un JWT, que es la forma de la clave de servicio de Supabase.
jwt="eyJ""hbGciOiJIUzI1NiJ9.eyJ""yb2xlIjoic2VydmljZSJ9.$(printf 'C%.0s' $(seq 32))"
con_jwt="$(apk_de_juguete jwt res.arsc "SUPABASE=${jwt}")"
afirmar "un JWT de clave de servicio se encuentra" 1 "$(codigo_de "${buscador}" "${con_jwt}")"

# Una clave de Groq, que es el proveedor que usa el proxy. Empieza por "gsk_",
# con guion bajo, asi que el patron generico "sk-" no la ve (2026-11-30).
clave_groq="gs""k_$(printf 'D%.0s' $(seq 52))"
con_groq="$(apk_de_juguete groq classes.dex "valor=${clave_groq}")"
afirmar "una clave de Groq se encuentra" 1 "$(codigo_de "${buscador}" "${con_groq}")"

con_nombre_groq="$(apk_de_juguete nombre-groq classes.dex 'BuildConfig GROQ''_API_KEY')"
afirmar "el nombre de la variable de Groq en el binario se encuentra" 1 "$(codigo_de "${buscador}" "${con_nombre_groq}")"

# El nombre de la variable dentro del binario: si esta, alguien la metio.
con_nombre="$(apk_de_juguete nombre classes.dex 'BuildConfig ANTHROPIC''_API_KEY')"
afirmar "el nombre de la variable en el binario se encuentra" 1 "$(codigo_de "${buscador}" "${con_nombre}")"

# Lo mas importante de este archivo: si no hay APK, FALLA. Un "no encontre la
# clave" sobre un archivo que no existe es la clase de falso verde que este
# repositorio ya pago una vez.
afirmar "sin APK falla en vez de pasar" 1 "$(codigo_de "${buscador}" "${taller}/no-existe.apk")"

echo
if [[ "${fallos}" == "0" ]]; then
    echo "==> pruebas del buscador OK"
else
    echo "==> ${fallos} prueba(s) del buscador fallaron" >&2
    exit 1
fi
