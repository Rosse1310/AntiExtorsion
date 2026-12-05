-- El tope de consultas por dispositivo y dia del SPEC F2.
--
-- Convencion: una prueba es SQL que lanza una excepcion cuando el estado no es
-- el esperado. Se corre con psql -v ON_ERROR_STOP=1.

\set ON_ERROR_STOP on

-- La primera consulta de un dispositivo se permite, y queda contada.
DO $$
DECLARE
    v_ficha uuid := '22222222-2222-2222-2222-222222222222';
    v_permitida boolean;
    v_cuenta integer;
BEGIN
    TRUNCATE antiextorsion.consultas_por_dia;

    v_permitida := antiextorsion.registrar_consulta(v_ficha, DATE '2026-11-28');
    IF NOT v_permitida THEN
        RAISE EXCEPTION 'la primera consulta del dia tendria que permitirse';
    END IF;

    SELECT consultas INTO v_cuenta FROM antiextorsion.consultas_por_dia
    WHERE ficha = v_ficha AND dia = DATE '2026-11-28';
    IF v_cuenta <> 1 THEN
        RAISE EXCEPTION 'la cuenta quedo en %, se esperaba 1', v_cuenta;
    END IF;

    RAISE NOTICE 'ok  F2: la primera consulta se permite y se cuenta';
END
$$;

-- La consulta que pasa del tope se rechaza, y la siguiente tambien.
DO $$
DECLARE
    v_ficha uuid := '33333333-3333-3333-3333-333333333333';
    v_tope integer := antiextorsion.tope_de_consultas_por_dia();
    v_permitida boolean;
BEGIN
    TRUNCATE antiextorsion.consultas_por_dia;

    -- Se deja la cuenta justo en el tope, sin dar mil vueltas al bucle.
    INSERT INTO antiextorsion.consultas_por_dia (ficha, dia, consultas)
    VALUES (v_ficha, DATE '2026-11-28', v_tope);

    v_permitida := antiextorsion.registrar_consulta(v_ficha, DATE '2026-11-28');
    IF v_permitida THEN
        RAISE EXCEPTION 'la consulta numero % tendria que pasarse del tope', v_tope + 1;
    END IF;

    v_permitida := antiextorsion.registrar_consulta(v_ficha, DATE '2026-11-28');
    IF v_permitida THEN
        RAISE EXCEPTION 'pasado el tope, la siguiente tampoco se permite';
    END IF;

    RAISE NOTICE 'ok  F2: pasado el tope se rechaza, y sigue rechazando';
END
$$;

-- La consulta justo en el tope SI se permite. El borde se fija con una prueba
-- para que nadie lo cambie de <= a < "limpiando" la condicion.
DO $$
DECLARE
    v_ficha uuid := '44444444-4444-4444-4444-444444444444';
    v_tope integer := antiextorsion.tope_de_consultas_por_dia();
    v_permitida boolean;
BEGIN
    TRUNCATE antiextorsion.consultas_por_dia;

    INSERT INTO antiextorsion.consultas_por_dia (ficha, dia, consultas)
    VALUES (v_ficha, DATE '2026-11-28', v_tope - 1);

    v_permitida := antiextorsion.registrar_consulta(v_ficha, DATE '2026-11-28');
    IF NOT v_permitida THEN
        RAISE EXCEPTION 'la consulta numero % es la del tope y se permite', v_tope;
    END IF;

    RAISE NOTICE 'ok  F2: la consulta que iguala el tope se permite';
END
$$;

-- El tope es por DIA: al dia siguiente se empieza de cero. Sin esto, un
-- telefono que gasto su cuota se quedaria sin clasificar para siempre.
DO $$
DECLARE
    v_ficha uuid := '55555555-5555-5555-5555-555555555555';
    v_tope integer := antiextorsion.tope_de_consultas_por_dia();
    v_permitida boolean;
BEGIN
    TRUNCATE antiextorsion.consultas_por_dia;

    INSERT INTO antiextorsion.consultas_por_dia (ficha, dia, consultas)
    VALUES (v_ficha, DATE '2026-11-28', v_tope);

    v_permitida := antiextorsion.registrar_consulta(v_ficha, DATE '2026-11-29');
    IF NOT v_permitida THEN
        RAISE EXCEPTION 'el tope es por dia, el 29 empieza de cero';
    END IF;

    RAISE NOTICE 'ok  F2: el tope se reinicia cada dia';
END
$$;

-- El tope es por DISPOSITIVO: que uno lo gaste no deja sin clasificar a otro.
DO $$
DECLARE
    v_gastada uuid := '66666666-6666-6666-6666-666666666666';
    v_nueva uuid := '77777777-7777-7777-7777-777777777777';
    v_tope integer := antiextorsion.tope_de_consultas_por_dia();
    v_permitida boolean;
BEGIN
    TRUNCATE antiextorsion.consultas_por_dia;

    INSERT INTO antiextorsion.consultas_por_dia (ficha, dia, consultas)
    VALUES (v_gastada, DATE '2026-11-28', v_tope);

    v_permitida := antiextorsion.registrar_consulta(v_nueva, DATE '2026-11-28');
    IF NOT v_permitida THEN
        RAISE EXCEPTION 'el tope de un dispositivo no puede afectar a otro';
    END IF;

    RAISE NOTICE 'ok  F2: el tope de un dispositivo no afecta a otro';
END
$$;

-- La tabla NO guarda texto. Es una prueba de forma, no de contenido: si
-- manana alguien agrega una columna de texto "para depurar", esto falla.
DO $$
DECLARE
    v_columnas text;
BEGIN
    SELECT string_agg(column_name, ',' ORDER BY ordinal_position)
    INTO v_columnas
    FROM information_schema.columns
    WHERE table_schema = 'antiextorsion' AND table_name = 'consultas_por_dia';

    IF v_columnas <> 'ficha,dia,consultas' THEN
        RAISE EXCEPTION 'las columnas del contador son %, y solo pueden ser ficha,dia,consultas', v_columnas;
    END IF;

    RAISE NOTICE 'ok  C12: el contador del proxy no tiene donde guardar texto';
END
$$;

-- ADR-8: la clave que viaja en el APK no puede tocar el contador.
DO $$
BEGIN
    IF has_table_privilege('anon', 'antiextorsion.consultas_por_dia', 'SELECT') THEN
        RAISE EXCEPTION 'anon puede leer el contador y no deberia';
    END IF;
    IF has_function_privilege('anon', 'antiextorsion.registrar_consulta(uuid, date)', 'EXECUTE') THEN
        RAISE EXCEPTION 'anon puede llamar a registrar_consulta y no deberia';
    END IF;

    RAISE NOTICE 'ok  ADR-8: anon no alcanza el contador del proxy';
END
$$;

-- El tope global del dia: cuenta todo junto, sin identificadores.
DO $$
DECLARE
    v_tope integer := antiextorsion.tope_global_por_dia();
    v_permitida boolean;
BEGIN
    TRUNCATE antiextorsion.consultas_globales;

    v_permitida := antiextorsion.registrar_consulta_global(DATE '2026-11-28');
    IF NOT v_permitida THEN
        RAISE EXCEPTION 'la primera consulta global del dia tendria que permitirse';
    END IF;

    INSERT INTO antiextorsion.consultas_globales (dia, consultas)
    VALUES (DATE '2026-11-28', v_tope)
    ON CONFLICT (dia) DO UPDATE SET consultas = v_tope;

    v_permitida := antiextorsion.registrar_consulta_global(DATE '2026-11-28');
    IF v_permitida THEN
        RAISE EXCEPTION 'pasado el tope global tendria que rechazar';
    END IF;

    v_permitida := antiextorsion.registrar_consulta_global(DATE '2026-11-29');
    IF NOT v_permitida THEN
        RAISE EXCEPTION 'el tope global tambien se reinicia cada dia';
    END IF;

    RAISE NOTICE 'ok  F2: el tope global corta el dia y se reinicia al siguiente';
END
$$;

-- El tope global es mas alto que el de un solo dispositivo. Si fuera al
-- contrario, el de la ficha no se alcanzaria nunca y nadie se enteraria de
-- que esta mal puesto.
DO $$
BEGIN
    IF antiextorsion.tope_global_por_dia() <= antiextorsion.tope_de_consultas_por_dia() THEN
        RAISE EXCEPTION 'el tope global (%) tiene que ser mayor que el de una ficha (%)',
            antiextorsion.tope_global_por_dia(), antiextorsion.tope_de_consultas_por_dia();
    END IF;

    RAISE NOTICE 'ok  F2: el tope global es mayor que el de un dispositivo';
END
$$;

-- La tabla global no guarda identificadores NI textos: solo dia y cuenta.
DO $$
DECLARE
    v_columnas text;
BEGIN
    SELECT string_agg(column_name, ',' ORDER BY ordinal_position)
    INTO v_columnas
    FROM information_schema.columns
    WHERE table_schema = 'antiextorsion' AND table_name = 'consultas_globales';

    IF v_columnas <> 'dia,consultas' THEN
        RAISE EXCEPTION 'las columnas del contador global son %, y solo pueden ser dia,consultas', v_columnas;
    END IF;

    RAISE NOTICE 'ok  C11: el contador global no tiene donde guardar un identificador';
END
$$;

-- ADR-8: la clave del APK no alcanza tampoco el contador global.
DO $$
BEGIN
    IF has_function_privilege('anon', 'antiextorsion.registrar_consulta_global(date)', 'EXECUTE') THEN
        RAISE EXCEPTION 'anon puede llamar a registrar_consulta_global y no deberia';
    END IF;

    RAISE NOTICE 'ok  ADR-8: anon no alcanza el contador global';
END
$$;

-- El proxy SI puede llamar a los dos contadores. El REVOKE a PUBLIC se lo
-- quitaba tambien a service_role, y sin este GRANT el tope no funcionaria en
-- produccion aunque las pruebas de arriba pasaran.
DO $$
BEGIN
    IF NOT has_function_privilege('service_role', 'antiextorsion.registrar_consulta(uuid, date)', 'EXECUTE') THEN
        RAISE EXCEPTION 'service_role no puede llamar a registrar_consulta y el proxy la necesita';
    END IF;
    IF NOT has_function_privilege('service_role', 'antiextorsion.registrar_consulta_global(date)', 'EXECUTE') THEN
        RAISE EXCEPTION 'service_role no puede llamar a registrar_consulta_global y el proxy la necesita';
    END IF;
    IF NOT has_schema_privilege('service_role', 'antiextorsion', 'USAGE') THEN
        RAISE EXCEPTION 'service_role no tiene USAGE sobre el esquema antiextorsion';
    END IF;

    RAISE NOTICE 'ok  el proxy puede llamar a los dos contadores';
END
$$;
