-- 0003: el tope de consultas por dispositivo y dia (SPEC F2).
--
-- REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
-- Motivo de la marca: este archivo guarda un identificador de
-- dispositivo y define permisos de acceso.
--
-- POR QUE EXISTE, y que cambia respecto de lo que habia.
--
-- El SPEC aprobado decia dos cosas que no podian ser verdad a la vez: que el
-- proxy aplica "un tope por dispositivo y dia" (F2) y que el cuerpo de la
-- consulta no lleva identificador de dispositivo (C11). Sin identificador no
-- hay "por dispositivo". jldssinella decidio el 2026-11-28 que quiere el tope,
-- asi que C11 cambia y esta tabla es la consecuencia.
--
-- LO QUE ESTA TABLA SI PUEDE SABER, dicho claro para que nadie se confunda
-- despues: que una ficha hizo N consultas el dia D. Puede agrupar las
-- consultas de un mismo telefono.
--
-- LO QUE NO PUEDE SABER:
--
--  - De quien es el telefono. La ficha es un UUID que genera la app la primera
--    vez: no es el IMEI, ni el Android ID, ni el numero de telefono.
--  - Que decia ningun mensaje. Aqui solo hay una cuenta; el texto no se guarda
--    en ningun sitio, ni aqui ni en los registros de la funcion.
--  - Que numeros ha reportado ese telefono. La ficha del proxy es DISTINTA del
--    identificador que usan los reportes, y se generan por separado. Si fueran
--    la misma, quien tuviera las dos tablas podria unir "este telefono consulto
--    40 veces" con "este telefono reporto el numero X".

-- El rol con el que se conecta el proxy. En Supabase ya existe; esto lo crea
-- en un Postgres normal para que las mismas migraciones corran en los dos
-- sitios, igual que 0002 hace con `anon` (ADR-3).
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'service_role') THEN
        CREATE ROLE service_role NOLOGIN;
    END IF;
END
$$;

CREATE TABLE antiextorsion.consultas_por_dia (
    ficha uuid NOT NULL,
    dia date NOT NULL,
    consultas integer NOT NULL DEFAULT 0,
    PRIMARY KEY (ficha, dia)
);

COMMENT ON TABLE antiextorsion.consultas_por_dia IS
    'Cuenta de consultas al clasificador por ficha de dispositivo y dia. No guarda textos.';

-- El tope, en una funcion y no en una constante suelta, por lo mismo que el
-- umbral de veto: que la funcion y las pruebas lean el mismo numero.
--
-- 200 al dia por telefono. Un telefono recibe decenas de SMS al dia, no
-- cientos, asi que esto no estorba al uso real; lo que corta es que alguien
-- con el APK descompilado dedique la tarde a gastar credito.
--
-- OJO: el tope NO es la proteccion principal del credito. La principal es el
-- limite de gasto de la cuenta de la API, que es un ajuste y es absoluto.
-- Esto solo reparte.
CREATE FUNCTION antiextorsion.tope_de_consultas_por_dia() RETURNS integer
    LANGUAGE sql IMMUTABLE AS $$ SELECT 200 $$;

-- Registra una consulta y dice si estaba permitida.
--
-- Es UNA sola sentencia y no un "lee, decide, escribe" por una razon que
-- importa: con dos pasos, dos consultas simultaneas del mismo telefono leerian
-- la misma cuenta y las dos se darian por permitidas. El INSERT ... ON CONFLICT
-- con RETURNING lo resuelve de forma atomica.
--
-- Devuelve false cuando la consulta pasa del tope. La cuenta sube igual, a
-- proposito: si no subiera, quien ya paso el tope podria seguir llamando sin
-- dejar rastro de cuanto insiste.
CREATE FUNCTION antiextorsion.registrar_consulta(p_ficha uuid, p_dia date DEFAULT NULL)
    RETURNS boolean
    LANGUAGE plpgsql
    SET search_path = antiextorsion, pg_temp
AS $$
DECLARE
    v_dia date := COALESCE(p_dia, CURRENT_DATE);
    v_consultas integer;
BEGIN
    INSERT INTO antiextorsion.consultas_por_dia (ficha, dia, consultas)
    VALUES (p_ficha, v_dia, 1)
    ON CONFLICT (ficha, dia)
        DO UPDATE SET consultas = antiextorsion.consultas_por_dia.consultas + 1
    RETURNING consultas INTO v_consultas;

    RETURN v_consultas <= antiextorsion.tope_de_consultas_por_dia();
END
$$;

-- ---------------------------------------------------------------------------
-- El tope global del dia
-- ---------------------------------------------------------------------------
-- Este cuenta TODAS las consultas del dia juntas, sin mirar de quien son, y
-- por eso no necesita ningun identificador: no toca C11.
--
-- Son dos topes con trabajos distintos, y conviene no confundirlos:
--
--  - El de arriba, por ficha, REPARTE: evita que un telefono se coma la cuota
--    de los demas. Para funcionar necesita distinguir dispositivos.
--  - Este PROTEGE EL CREDITO: pase lo que pase, el proxy no hace mas de N
--    llamadas al modelo en un dia. Funciona igual contra alguien que
--    descompile el APK, porque no depende de que el cliente se identifique ni
--    de que diga la verdad.
--
-- Ninguno de los dos sustituye al limite de gasto de la cuenta de la API, que
-- es un ajuste de la cuenta y es el unico tope absoluto.

CREATE TABLE antiextorsion.consultas_globales (
    dia date PRIMARY KEY,
    consultas integer NOT NULL DEFAULT 0
);

COMMENT ON TABLE antiextorsion.consultas_globales IS
    'Cuenta de todas las consultas al clasificador por dia. Sin identificadores y sin textos.';

-- 5000 al dia. Con el salon de prueba del SPEC (unos treinta telefonos y
-- decenas de SMS al dia cada uno) sobra de largo, y a la vez acota el gasto
-- de un dia malo a unos centavos segun la estimacion de coste por mensaje.
CREATE FUNCTION antiextorsion.tope_global_por_dia() RETURNS integer
    LANGUAGE sql IMMUTABLE AS $$ SELECT 5000 $$;

-- Igual que la de la ficha: una sola sentencia, por la misma razon de carrera.
CREATE FUNCTION antiextorsion.registrar_consulta_global(p_dia date DEFAULT NULL)
    RETURNS boolean
    LANGUAGE plpgsql
    SET search_path = antiextorsion, pg_temp
AS $$
DECLARE
    v_dia date := COALESCE(p_dia, CURRENT_DATE);
    v_consultas integer;
BEGIN
    INSERT INTO antiextorsion.consultas_globales (dia, consultas)
    VALUES (v_dia, 1)
    ON CONFLICT (dia)
        DO UPDATE SET consultas = antiextorsion.consultas_globales.consultas + 1
    RETURNING consultas INTO v_consultas;

    RETURN v_consultas <= antiextorsion.tope_global_por_dia();
END
$$;

-- Permisos: la tabla y la funcion quedan fuera del alcance de `anon`, que es
-- el rol de la clave que viaja en el APK (ADR-8). Al contador lo toca SOLO el
-- proxy, con la clave de servicio, que no entra nunca en el APK ni en git.
--
-- El REVOKE a PUBLIC no es redundante, y lo descubrio la prueba: Postgres da
-- EXECUTE de toda funcion nueva a PUBLIC, asi que revocarsela solo a `anon` la
-- dejaba igual de accesible. Quitarsela a PUBLIC es lo que la cierra; despues
-- se le da a quien tenga que llamarla, y aqui no es nadie mas que el dueño,
-- que es con quien se conecta la clave de servicio.
ALTER TABLE antiextorsion.consultas_por_dia ENABLE ROW LEVEL SECURITY;
ALTER TABLE antiextorsion.consultas_globales ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON antiextorsion.consultas_por_dia FROM anon;
REVOKE ALL ON antiextorsion.consultas_globales FROM anon;
REVOKE ALL ON FUNCTION antiextorsion.registrar_consulta(uuid, date) FROM PUBLIC;
REVOKE ALL ON FUNCTION antiextorsion.registrar_consulta(uuid, date) FROM anon;
REVOKE ALL ON FUNCTION antiextorsion.registrar_consulta_global(date) FROM PUBLIC;
REVOKE ALL ON FUNCTION antiextorsion.registrar_consulta_global(date) FROM anon;

-- Y se le da a `service_role`, que es el rol con el que se conecta el proxy.
-- Hace falta decirlo: `service_role` se salta las politicas de fila, pero no
-- el permiso de ejecutar una funcion, y el REVOKE a PUBLIC de arriba se lo
-- habria quitado tambien a el.
--
-- La clave de ese rol vive SOLO en el proxy, como variable de entorno que
-- Supabase le da hecha (SUPABASE_SERVICE_ROLE_KEY). No entra en el APK ni en
-- el repositorio.
--
-- OJO, paso manual que no es SQL: para que el proxy pueda llamar a estas
-- funciones, el esquema `antiextorsion` tiene que estar en la lista de
-- "Exposed schemas" del panel de Supabase, en Settings > API. Por defecto
-- solo esta `public`, y sin eso la llamada falla aunque los permisos esten
-- bien. Verificado en la documentacion de Supabase el 2026-11-28.
GRANT USAGE ON SCHEMA antiextorsion TO service_role;
GRANT EXECUTE ON FUNCTION antiextorsion.registrar_consulta(uuid, date) TO service_role;
GRANT EXECUTE ON FUNCTION antiextorsion.registrar_consulta_global(date) TO service_role;
