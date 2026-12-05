#!/usr/bin/env bash
# Pruebas del servidor: prepara Postgres, aplica las migraciones en orden y
# corre cada prueba. Falla con codigo distinto de cero ante el primer error.
#
# Busca una base de datos en este orden:
#   1. PGURL, si viene en el entorno (es lo que usa GitHub Actions).
#   2. Docker, si el demonio responde.
#   3. Un cluster temporal local con initdb, si estan los binarios de Postgres.
#
# Uso:
#   server/tests/run.sh
#   PGURL=postgres://usuario:clave@host:puerto/base server/tests/run.sh
set -euo pipefail

raiz="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
contenedor="antiextorsion-pruebas-pg"
modo="externo"
datos=""
# Puerto al azar y no uno fijo: con un puerto fijo, una corrida anterior que
# todavia esta cerrandose hace fallar la siguiente, y el fallo parece de las
# pruebas cuando es del puerto.
puerto="$(( 55000 + RANDOM % 9000 ))"

limpiar() {
    case "${modo}" in
        docker)
            docker rm -f "${contenedor}" >/dev/null 2>&1 || true
            ;;
        local)
            if [[ -n "${datos}" ]]; then
                # El cluster vive en ${datos}/datos, no en ${datos}. Antes se
                # paraba el directorio equivocado, el `|| true` lo callaba y el
                # servidor quedaba corriendo sobre archivos ya borrados.
                pg_ctl_bin stop -D "${datos}/datos" -m immediate >/dev/null 2>&1 || true
                rm -rf "${datos}"
            fi
            ;;
    esac
}
trap limpiar EXIT

bin_postgres() {
    local d
    for d in /usr/lib/postgresql/*/bin /usr/local/pgsql/bin /usr/pgsql-*/bin; do
        if [[ -x "${d}/initdb" ]]; then
            echo "${d}"
            return 0
        fi
    done
    command -v initdb >/dev/null 2>&1 && dirname "$(command -v initdb)"
}

# Recibe los argumentos de pg_ctl por separado. Antes el arranque los pasaba
# todos en una sola cadena, y eso solo funcionaba como root, porque `su -c` la
# volvia a partir; para cualquier otro usuario pg_ctl recibia un unico
# argumento y respondia "no se especifico operacion" (2026-11-30).
pg_ctl_bin() {
    local b
    b="$(bin_postgres)"
    if [[ "$(id -u)" == "0" ]]; then
        su postgres -c "${b}/pg_ctl $(printf '%q ' "$@")"
    else
        "${b}/pg_ctl" "$@"
    fi
}

esperar_conexion() {
    local i
    for i in $(seq 1 60); do
        if psql "$1" -c 'SELECT 1' >/dev/null 2>&1; then
            return 0
        fi
        sleep 1
    done
    return 1
}

if [[ -n "${PGURL:-}" ]]; then
    echo "==> usando la base de datos de PGURL"
elif docker ps >/dev/null 2>&1; then
    echo "==> levantando Postgres en Docker"
    modo="docker"
    docker rm -f "${contenedor}" >/dev/null 2>&1 || true
    docker run -d --name "${contenedor}" \
        -e POSTGRES_PASSWORD=pruebas \
        -e POSTGRES_DB=antiextorsion \
        -p "${puerto}:5432" \
        postgres:16-alpine >/dev/null
    PGURL="postgres://postgres:pruebas@127.0.0.1:${puerto}/antiextorsion"
elif [[ -n "$(bin_postgres)" ]]; then
    echo "==> levantando un cluster temporal local"
    modo="local"
    bin="$(bin_postgres)"
    datos="$(mktemp -d /tmp/antiextorsion-pg.XXXXXX)"
    chmod 0777 "${datos}"
    if [[ "$(id -u)" == "0" ]]; then
        su postgres -c "${bin}/initdb -D ${datos}/datos -A trust -U postgres" >/dev/null
    else
        "${bin}/initdb" -D "${datos}/datos" -A trust -U postgres >/dev/null
    fi
    # En Git Bash, la ruta del socket va DENTRO de la cadena de -o y nadie la
    # traduce para el Postgres de Windows, que no encuentra /tmp/... y no
    # arranca. cygpath solo existe ahi; en Linux la ruta queda igual.
    socket="${datos}"
    command -v cygpath >/dev/null 2>&1 && socket="$(cygpath -m "${datos}")"
    pg_ctl_bin -D "${datos}/datos" -o "-p ${puerto} -k ${socket}" -l "${datos}/postgres.log" \
        -w start >/dev/null
    PGURL="postgres://postgres@127.0.0.1:${puerto}/postgres"
else
    echo "FALTA: no hay PGURL, ni Docker, ni binarios de Postgres." >&2
    echo "       Exporta PGURL con una base de pruebas, o instala Postgres." >&2
    exit 1
fi

if ! esperar_conexion "${PGURL}"; then
    echo "FALLO: la base de datos no acepto conexiones en 60 s" >&2
    [[ -n "${datos}" && -f "${datos}/postgres.log" ]] && tail -20 "${datos}/postgres.log" >&2
    exit 1
fi

echo "==> aplicando migraciones"
for m in "${raiz}"/server/migrations/*.sql; do
    echo "  -> $(basename "${m}")"
    psql "${PGURL}" -v ON_ERROR_STOP=1 -q -f "${m}"
done

echo "==> corriendo pruebas"
for t in "${raiz}"/server/tests/*_test.sql; do
    psql "${PGURL}" -v ON_ERROR_STOP=1 -q -f "${t}"
done

echo "==> pruebas del servidor OK"
