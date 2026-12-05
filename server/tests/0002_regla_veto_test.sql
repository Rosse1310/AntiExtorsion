-- La regla de veto del SPEC F6, entera.
--
-- Convencion: una prueba es SQL que lanza una excepcion cuando el estado no es
-- el esperado. Se corre con psql -v ON_ERROR_STOP=1, asi que la primera
-- excepcion corta la corrida.

\set ON_ERROR_STOP on

-- C6: ningun numero se veta con menos de 3 dispositivos distintos.
DO $$
DECLARE
    v_vetados integer;
BEGIN
    TRUNCATE antiextorsion.reportes;

    PERFORM antiextorsion.registrar_reporte(
        gen_random_uuid(), '+51987654321', 'EXTORSION', 1.0,
        '11111111-1111-1111-1111-111111111111'
    );
    PERFORM antiextorsion.registrar_reporte(
        gen_random_uuid(), '+51987654321', 'EXTORSION', 1.0,
        '22222222-2222-2222-2222-222222222222'
    );

    SELECT count(*) INTO v_vetados FROM antiextorsion.numeros_vetados;
    IF v_vetados <> 0 THEN
        RAISE EXCEPTION 'con 2 dispositivos no deberia haber veto, hay %', v_vetados;
    END IF;

    PERFORM antiextorsion.registrar_reporte(
        gen_random_uuid(), '+51987654321', 'EXTORSION', 1.0,
        '33333333-3333-3333-3333-333333333333'
    );

    SELECT count(*) INTO v_vetados FROM antiextorsion.numeros_vetados;
    IF v_vetados <> 1 THEN
        RAISE EXCEPTION 'con 3 dispositivos deberia haber 1 veto, hay %', v_vetados;
    END IF;
END
$$;
\echo '  ok  C6: el veto necesita 3 dispositivos distintos'

-- C6: los reportes repetidos del mismo dispositivo no cuentan.
DO $$
DECLARE
    v_dispositivos bigint;
    v_vetados integer;
BEGIN
    TRUNCATE antiextorsion.reportes;

    FOR i IN 1..5 LOOP
        PERFORM antiextorsion.registrar_reporte(
            gen_random_uuid(), '+51987654321', 'EXTORSION', 1.0,
            '11111111-1111-1111-1111-111111111111'
        );
    END LOOP;

    SELECT count(*) INTO v_vetados FROM antiextorsion.numeros_vetados;
    IF v_vetados <> 0 THEN
        RAISE EXCEPTION '5 reportes de un solo dispositivo no deberian vetar';
    END IF;

    SELECT count(DISTINCT dispositivo) INTO v_dispositivos
    FROM antiextorsion.reportes WHERE numero = '+51987654321';
    IF v_dispositivos <> 1 THEN
        RAISE EXCEPTION 'deberia contar 1 dispositivo distinto, cuenta %', v_dispositivos;
    END IF;
END
$$;
\echo '  ok  C6: un dispositivo cuenta una sola vez por numero'

-- Idempotencia: el mismo id de reporte dos veces no cuenta dos veces.
-- Es lo que hace que reintentar el envio sin conexion no duplique nada.
DO $$
DECLARE
    v_id uuid := gen_random_uuid();
    v_filas integer;
    v_contado boolean;
    v_motivo text;
BEGIN
    TRUNCATE antiextorsion.reportes;

    PERFORM antiextorsion.registrar_reporte(
        v_id, '+51987654321', 'EXTORSION', 1.0,
        '11111111-1111-1111-1111-111111111111'
    );
    SELECT contado, motivo INTO v_contado, v_motivo
    FROM antiextorsion.registrar_reporte(
        v_id, '+51987654321', 'EXTORSION', 1.0,
        '11111111-1111-1111-1111-111111111111'
    );

    IF v_contado THEN
        RAISE EXCEPTION 'el segundo envio del mismo reporte no deberia contar';
    END IF;
    IF v_motivo <> 'duplicado' THEN
        RAISE EXCEPTION 'el motivo deberia ser duplicado, es %', v_motivo;
    END IF;

    SELECT count(*) INTO v_filas FROM antiextorsion.reportes;
    IF v_filas <> 1 THEN
        RAISE EXCEPTION 'deberia haber 1 fila, hay %', v_filas;
    END IF;
END
$$;
\echo '  ok  idempotencia: el mismo reporte dos veces cuenta una'

-- F6.3: el tope diario descarta el exceso y lo registra.
DO $$
DECLARE
    v_tope integer := antiextorsion.tope_diario_por_dispositivo();
    v_contado boolean;
    v_motivo text;
    v_descartados integer;
    v_contados integer;
BEGIN
    TRUNCATE antiextorsion.reportes;

    FOR i IN 1..v_tope LOOP
        PERFORM antiextorsion.registrar_reporte(
            gen_random_uuid(),
            '+5198765' || lpad(i::text, 4, '0'),
            'ESTAFA', 0.8,
            '11111111-1111-1111-1111-111111111111'
        );
    END LOOP;

    SELECT contado, motivo INTO v_contado, v_motivo
    FROM antiextorsion.registrar_reporte(
        gen_random_uuid(), '+51999999999', 'ESTAFA', 0.8,
        '11111111-1111-1111-1111-111111111111'
    );

    IF v_contado THEN
        RAISE EXCEPTION 'el reporte que excede el tope no deberia contar';
    END IF;
    IF v_motivo <> 'tope_diario' THEN
        RAISE EXCEPTION 'el motivo deberia ser tope_diario, es %', v_motivo;
    END IF;

    SELECT count(*) INTO v_descartados
    FROM antiextorsion.reportes WHERE descartado_por_tope;
    IF v_descartados <> 1 THEN
        RAISE EXCEPTION 'el exceso deberia quedar registrado, hay % filas', v_descartados;
    END IF;

    SELECT count(*) INTO v_contados
    FROM antiextorsion.reportes WHERE NOT descartado_por_tope;
    IF v_contados <> v_tope THEN
        RAISE EXCEPTION 'deberian contar % reportes, cuentan %', v_tope, v_contados;
    END IF;
END
$$;
\echo '  ok  F6.3: el tope diario descarta el exceso y lo registra'

-- F6.4: el veto caduca a los 365 dias del ultimo reporte.
-- Las fechas se insertan directamente porque la funcion no acepta fechas del
-- cliente a proposito: el SPEC exige que las fije el servidor.
DO $$
DECLARE
    v_vetados integer;
BEGIN
    TRUNCATE antiextorsion.reportes;

    INSERT INTO antiextorsion.reportes (id, numero, clase, confianza, dispositivo, recibido_en)
    SELECT
        gen_random_uuid(), '+51987654321', 'EXTORSION', 1.0,
        ('0000000' || d || '-0000-0000-0000-000000000000')::uuid,
        now() - interval '366 days'
    FROM generate_series(1, 3) AS d;

    SELECT count(*) INTO v_vetados FROM antiextorsion.numeros_vetados;
    IF v_vetados <> 0 THEN
        RAISE EXCEPTION 'un veto de hace 366 dias deberia haber caducado';
    END IF;

    -- Un reporte nuevo del mismo numero lo revive, porque la vigencia cuenta
    -- desde el ULTIMO reporte.
    PERFORM antiextorsion.registrar_reporte(
        gen_random_uuid(), '+51987654321', 'EXTORSION', 1.0,
        '00000004-0000-0000-0000-000000000000'
    );

    SELECT count(*) INTO v_vetados FROM antiextorsion.numeros_vetados;
    IF v_vetados <> 1 THEN
        RAISE EXCEPTION 'un reporte nuevo deberia reactivar el veto';
    END IF;
END
$$;
\echo '  ok  F6.4: el veto caduca a los 365 dias del ultimo reporte'

-- C5: la misma secuencia de reportes produce siempre el mismo estado.
DO $$
DECLARE
    v_primera text;
    v_segunda text;
BEGIN
    TRUNCATE antiextorsion.reportes;
    INSERT INTO antiextorsion.reportes (id, numero, clase, confianza, dispositivo, recibido_en)
    SELECT
        ('00000000-0000-0000-0000-' || lpad(d::text, 12, '0'))::uuid,
        '+5198765432' || (d % 3),
        'EXTORSION', 1.0,
        ('0000000' || (d % 4) || '-0000-0000-0000-000000000000')::uuid,
        '2026-11-01 10:00:00+00'::timestamptz + (d || ' minutes')::interval
    FROM generate_series(1, 12) AS d;

    SELECT string_agg(numero || ':' || dispositivos, ',' ORDER BY numero)
    INTO v_primera FROM antiextorsion.numeros_vetados;

    -- Se borra y se vuelve a aplicar exactamente la misma secuencia.
    TRUNCATE antiextorsion.reportes;
    INSERT INTO antiextorsion.reportes (id, numero, clase, confianza, dispositivo, recibido_en)
    SELECT
        ('00000000-0000-0000-0000-' || lpad(d::text, 12, '0'))::uuid,
        '+5198765432' || (d % 3),
        'EXTORSION', 1.0,
        ('0000000' || (d % 4) || '-0000-0000-0000-000000000000')::uuid,
        '2026-11-01 10:00:00+00'::timestamptz + (d || ' minutes')::interval
    FROM generate_series(1, 12) AS d;

    SELECT string_agg(numero || ':' || dispositivos, ',' ORDER BY numero)
    INTO v_segunda FROM antiextorsion.numeros_vetados;

    IF v_primera IS DISTINCT FROM v_segunda THEN
        RAISE EXCEPTION 'el estado no es determinista: % vs %', v_primera, v_segunda;
    END IF;
    IF v_primera IS NULL THEN
        RAISE EXCEPTION 'la secuencia de prueba no veto nada: revisa la prueba';
    END IF;
END
$$;
\echo '  ok  C5: la misma secuencia produce el mismo estado'

-- F6.5: un codigo corto o un remitente alfanumerico no se pueden reportar.
DO $$
DECLARE
    v_rechazado boolean := false;
BEGIN
    TRUNCATE antiextorsion.reportes;
    BEGIN
        PERFORM antiextorsion.registrar_reporte(
            gen_random_uuid(), '12345', 'ESTAFA', 1.0,
            '11111111-1111-1111-1111-111111111111'
        );
    EXCEPTION WHEN check_violation THEN
        v_rechazado := true;
    END;

    IF NOT v_rechazado THEN
        RAISE EXCEPTION 'un codigo corto no deberia poder reportarse';
    END IF;

    v_rechazado := false;
    BEGIN
        PERFORM antiextorsion.registrar_reporte(
            gen_random_uuid(), 'BCP', 'ESTAFA', 1.0,
            '11111111-1111-1111-1111-111111111111'
        );
    EXCEPTION WHEN check_violation THEN
        v_rechazado := true;
    END;

    IF NOT v_rechazado THEN
        RAISE EXCEPTION 'un remitente alfanumerico no deberia poder reportarse';
    END IF;
END
$$;
\echo '  ok  F6.5: codigos cortos y alfanumericos no se reportan'

-- La clave del APK no da acceso a las tablas, solo a las funciones (ADR-8).
DO $$
DECLARE
    v_permisos integer;
BEGIN
    SELECT count(*) INTO v_permisos
    FROM information_schema.role_table_grants
    WHERE grantee = 'anon' AND table_schema = 'antiextorsion';

    IF v_permisos <> 0 THEN
        RAISE EXCEPTION 'anon no deberia tener ningun permiso sobre las tablas, tiene %',
            v_permisos;
    END IF;
END
$$;
\echo '  ok  ADR-8: anon no tiene acceso directo a las tablas'

-- Limpieza: las pruebas no dejan datos detras.
TRUNCATE antiextorsion.reportes;
TRUNCATE antiextorsion.correcciones;
\echo '  ok  0002_regla_veto_test'
