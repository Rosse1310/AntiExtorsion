-- Que los contadores del tope funcionen EJECUTANDOLOS COMO `service_role`.
--
-- Por que existe esta prueba: la 0003 ya comprobaba
-- `has_function_privilege('service_role', ...)` y pasaba en verde, pero tener
-- permiso para LLAMAR a una funcion no es lo mismo que que la funcion pueda
-- hacer su trabajo. La 0003 era SECURITY INVOKER, asi que escribia con los
-- permisos de quien llamaba, y `service_role` no los tiene sobre la tabla. El
-- fallo se escapo hasta el despliegue real y salio como un 42501 en los
-- registros de la funcion.
--
-- La leccion, y la razon de la forma de esta prueba: comprobar permisos con
-- has_*_privilege no sustituye a ejecutar de verdad con el rol que va a
-- ejecutar en produccion.
--
-- Convencion: una prueba es SQL que lanza una excepcion cuando el estado no es
-- el esperado. Se corre con psql -v ON_ERROR_STOP=1.

\set ON_ERROR_STOP on

-- El contador global, llamado como lo llama el proxy.
DO $$
DECLARE
    v_permitida boolean;
    v_cuenta integer;
BEGIN
    TRUNCATE antiextorsion.consultas_globales;

    BEGIN
        SET LOCAL ROLE service_role;
        v_permitida := antiextorsion.registrar_consulta_global(DATE '2026-11-30');
        RESET ROLE;
    EXCEPTION WHEN insufficient_privilege THEN
        RESET ROLE;
        RAISE EXCEPTION
            'service_role no pudo contar la consulta global: le falta SECURITY DEFINER o permisos sobre la tabla';
    END;

    IF NOT v_permitida THEN
        RAISE EXCEPTION 'la primera consulta global del dia tendria que permitirse';
    END IF;

    SELECT consultas INTO v_cuenta FROM antiextorsion.consultas_globales
    WHERE dia = DATE '2026-11-30';
    IF v_cuenta IS DISTINCT FROM 1 THEN
        RAISE EXCEPTION 'el contador global quedo en %, se esperaba 1', v_cuenta;
    END IF;

    RAISE NOTICE 'ok  F2: service_role cuenta de verdad en el contador global';
END
$$;

-- El contador por ficha, igual.
DO $$
DECLARE
    v_ficha uuid := '44444444-4444-4444-4444-444444444444';
    v_permitida boolean;
    v_cuenta integer;
BEGIN
    TRUNCATE antiextorsion.consultas_por_dia;

    BEGIN
        SET LOCAL ROLE service_role;
        v_permitida := antiextorsion.registrar_consulta(v_ficha, DATE '2026-11-30');
        RESET ROLE;
    EXCEPTION WHEN insufficient_privilege THEN
        RESET ROLE;
        RAISE EXCEPTION
            'service_role no pudo contar la consulta por ficha: le falta SECURITY DEFINER o permisos sobre la tabla';
    END;

    IF NOT v_permitida THEN
        RAISE EXCEPTION 'la primera consulta de la ficha tendria que permitirse';
    END IF;

    SELECT consultas INTO v_cuenta FROM antiextorsion.consultas_por_dia
    WHERE ficha = v_ficha AND dia = DATE '2026-11-30';
    IF v_cuenta IS DISTINCT FROM 1 THEN
        RAISE EXCEPTION 'el contador de la ficha quedo en %, se esperaba 1', v_cuenta;
    END IF;

    RAISE NOTICE 'ok  F2: service_role cuenta de verdad en el contador por ficha';
END
$$;

-- SECURITY DEFINER sin search_path fijado es un agujero: quien llama podria
-- anteponer un esquema suyo y ejecutar su codigo con los permisos del dueño.
DO $$
DECLARE
    v_nombre text;
    v_config text[];
BEGIN
    FOR v_nombre, v_config IN
        SELECT p.proname, p.proconfig
        FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
        WHERE n.nspname = 'antiextorsion' AND p.prosecdef
    LOOP
        IF v_config IS NULL
            OR NOT EXISTS (SELECT 1 FROM unnest(v_config) c WHERE c LIKE 'search\_path=%')
        THEN
            RAISE EXCEPTION
                'la funcion % es SECURITY DEFINER y no fija search_path', v_nombre;
        END IF;
    END LOOP;

    RAISE NOTICE 'ok  toda funcion SECURITY DEFINER fija su search_path';
END
$$;
