#!/usr/bin/env bash
# Falla si el APK contiene algo con forma de clave de API (SPEC C15, tarea T25).
#
#   scripts/buscar-clave-en-apk.sh [ruta-del-apk]
#
# Por que existe: la clave de la API vive SOLO en el proxy, nunca en el APK ni
# en el repositorio. Eso es una decision que hoy se cumple porque nadie la ha
# roto todavia, y una decision que depende de que nadie se equivoque no es una
# garantia. Este paso la convierte en una puerta del CI.
#
# Un APK es un zip, y las entradas van comprimidas, asi que buscar en el
# archivo tal cual solo encuentra lo que quedo sin comprimir. Se descomprime a
# un directorio temporal y se busca ahi tambien.
#
# Si el APK no esta, el script FALLA en vez de pasar en verde. Un "no encontre
# la clave" sobre un archivo que no existe es exactamente el error que este
# repositorio ya pago una vez: una pantalla afirmando algo que no comprobo.
set -euo pipefail

raiz="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
apk="${1:-${raiz}/app/build/outputs/apk/debug/app-debug.apk}"

# Cada patron, con por que esta. Si alguno da un falso positivo, se corrige el
# patron aqui y no se desactiva el paso.
patrones=(
    # Prefijo de las claves de la API de Anthropic.
    'sk-ant-'
    # Forma general de una clave secreta: `sk-` y una tira larga.
    'sk-[A-Za-z0-9_-]{32,}'
    # Un JWT de tres partes. Asi es la clave de servicio de Supabase.
    'eyJ[A-Za-z0-9_-]{10,}\.eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}'
    # El nombre de la variable dentro del binario: si esta, alguien la metio.
    'ANTHROPIC_API_KEY'
    # Groq, el proveedor que usa el proxy desde el 2026-11-29. Sus claves
    # empiezan por `gsk_`, con guion bajo, y el patron `sk-` no las veia.
    'gsk_[A-Za-z0-9]{20,}'
    'GROQ_API_KEY'
)

if [[ ! -f "${apk}" ]]; then
    echo "FALLA: no existe el APK en ${apk}" >&2
    echo "       Compilalo antes (./gradlew :app:assembleDebug) o pasa la ruta." >&2
    exit 1
fi

descomprimido="$(mktemp -d)"
limpiar() { rm -rf "${descomprimido}"; }
trap limpiar EXIT

# -o: sin esto, unzip pregunta y el CI se queda colgado esperando una tecla.
unzip -o -q "${apk}" -d "${descomprimido}" 2>/dev/null || true

encontrado=0
for patron in "${patrones[@]}"; do
    # Se busca en el APK entero y en lo descomprimido. `|| true` porque grep
    # devuelve 1 cuando no hay coincidencias, y aqui eso es el caso bueno.
    hallazgos="$(grep -r -a -o -E -l "${patron}" "${apk}" "${descomprimido}" 2>/dev/null || true)"
    if [[ -n "${hallazgos}" ]]; then
        encontrado=1
        echo "FALLA: el APK contiene algo con forma de clave." >&2
        echo "       Patron: ${patron}" >&2
        # Solo la ruta y los primeros caracteres: el registro del CI es
        # publico para quien vea la corrida, y volcar la clave entera ahi la
        # filtraria otra vez.
        while IFS= read -r archivo; do
            muestra="$(grep -a -o -E -m 1 "${patron}" "${archivo}" | cut -c1-12)"
            echo "       En: ${archivo#"${descomprimido}"/} (empieza por ${muestra}...)" >&2
        done <<< "${hallazgos}"
    fi
done

if [[ "${encontrado}" == "1" ]]; then
    echo >&2
    echo "La clave de la API no entra al APK: vive solo en el proxy, en una" >&2
    echo "variable de entorno. Saca el valor del codigo y de los recursos." >&2
    exit 1
fi

echo "OK: no hay nada con forma de clave en $(basename "${apk}")"
