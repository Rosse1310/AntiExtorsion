-- 0002: el log de reportes y la proyeccion del veto.
--
-- ADR-2: la tabla de reportes es un log al que solo se agrega, y la lista de
-- vetados es una VISTA que se calcula sobre ese log. No hay contador que
-- mantener. Por eso C5 ("la misma secuencia de reportes produce siempre el
-- mismo estado") es cierto por construccion y no por cuidado: el estado se
-- deriva de los hechos cada vez que se consulta.
--
-- REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
-- Motivo de la marca: este archivo toca numeros de telefono,
-- identificadores de dispositivo y permisos de acceso.

-- El rol que usa la app. En Supabase ya existe; esto lo crea en un Postgres
-- normal para que las mismas migraciones corran en los dos sitios (ADR-3).
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
        CREATE ROLE anon NOLOGIN;
    END IF;
END
$$;

-- ---------------------------------------------------------------------------
-- Parametros de la regla de veto (SPEC F6)
-- ---------------------------------------------------------------------------
-- En funciones y no en constantes sueltas, para que la vista y las pruebas
-- lean el mismo numero y no puedan desincronizarse.

CREATE FUNCTION antiextorsion.dispositivos_para_vetar() RETURNS integer
    LANGUAGE sql IMMUTABLE AS $$ SELECT 3 $$;

CREATE FUNCTION antiextorsion.dias_de_vigencia() RETURNS integer
    LANGUAGE sql IMMUTABLE AS $$ SELECT 365 $$;

CREATE FUNCTION antiextorsion.tope_diario_por_dispositivo() RETURNS integer
    LANGUAGE sql IMMUTABLE AS $$ SELECT 50 $$;

-- ---------------------------------------------------------------------------
-- El log
-- ---------------------------------------------------------------------------

CREATE TABLE antiextorsion.reportes (
    -- Generado por el cliente. Es lo que da idempotencia: reintentar el envio
    -- del mismo reporte no lo cuenta dos veces (SPEC, caso borde "sin
    -- conexion": nunca se pierde ni se duplica).
    id uuid PRIMARY KEY,

    -- Clave canonica E.164 de un movil peruano. El SPEC F6.5 excluye del
    -- reporte los codigos cortos y los remitentes alfanumericos; esta
    -- restriccion lo vuelve imposible tambien desde el servidor, no solo
    -- desde el cliente.
    numero text NOT NULL CONSTRAINT numero_es_movil_peruano CHECK (numero ~ '^\+51[0-9]{9}$'),

    clase text NOT NULL CHECK (clase IN ('EXTORSION', 'ESTAFA')),
    confianza numeric NOT NULL CHECK (confianza >= 0 AND confianza <= 1),

    -- UUID aleatorio generado en el telefono. No es ningun identificador del
    -- aparato ni de la persona (SPEC F5).
    dispositivo uuid NOT NULL,

    -- La fija el servidor, nunca el cliente: el SPEC lo exige porque el reloj
    -- del telefono puede estar desfasado.
    recibido_en timestamptz NOT NULL DEFAULT now(),

    -- El reporte llego pero excedia el tope diario del dispositivo. Se guarda
    -- en vez de tirarse, porque el SPEC F6.3 pide que quede registrado, y no
    -- cuenta para el veto.
    descartado_por_tope boolean NOT NULL DEFAULT false
);

COMMENT ON TABLE antiextorsion.reportes IS
    'Log al que solo se agrega. Nada actualiza ni borra una fila. Ver ADR-2.';

CREATE INDEX reportes_por_numero ON antiextorsion.reportes (numero)
    WHERE NOT descartado_por_tope;
-- El dia se define en UTC a proposito y no con el huso de la sesion: si
-- dependiera del huso, el tope diario daria resultados distintos segun quien
-- consulte, y C5 exige que el estado sea determinista.
CREATE INDEX reportes_por_dispositivo_y_dia
    ON antiextorsion.reportes (dispositivo, ((recibido_en AT TIME ZONE 'UTC')::date));

-- ---------------------------------------------------------------------------
-- Las correcciones del usuario (SPEC F4)
-- ---------------------------------------------------------------------------
-- Son opiniones con autor y fecha, nunca etiquetas definitivas. Por eso viven
-- en su propia tabla y no modifican nada del log de reportes.

CREATE TABLE antiextorsion.correcciones (
    id uuid PRIMARY KEY,
    numero text,
    texto text NOT NULL,
    etiqueta text NOT NULL CHECK (etiqueta IN ('EXTORSION', 'ESTAFA', 'SPAM', 'NORMAL')),
    dispositivo uuid NOT NULL,
    recibido_en timestamptz NOT NULL DEFAULT now()
);

COMMENT ON TABLE antiextorsion.correcciones IS
    'Opiniones de usuarios con autor y fecha. El texto del mensaje solo llega '
    'aqui porque la persona pulso la correccion (SPEC F4).';

-- ---------------------------------------------------------------------------
-- La proyeccion: los numeros vetados
-- ---------------------------------------------------------------------------

CREATE VIEW antiextorsion.numeros_vetados AS
SELECT
    numero,
    count(DISTINCT dispositivo) AS dispositivos,
    min(recibido_en) AS primer_reporte,
    max(recibido_en) AS ultimo_reporte,
    max(recibido_en) + (antiextorsion.dias_de_vigencia() || ' days')::interval AS vence_en
FROM antiextorsion.reportes
WHERE NOT descartado_por_tope
GROUP BY numero
HAVING
    -- Un dispositivo cuenta una sola vez por numero (SPEC F6.1 y F6.2).
    count(DISTINCT dispositivo) >= antiextorsion.dispositivos_para_vetar()
    -- El veto caduca a los 365 dias del ultimo reporte (SPEC F6.4).
    AND max(recibido_en) + (antiextorsion.dias_de_vigencia() || ' days')::interval > now();

COMMENT ON VIEW antiextorsion.numeros_vetados IS
    'Proyeccion sobre el log de reportes. No guarda estado: se recalcula.';

-- ---------------------------------------------------------------------------
-- Las funciones que usa la app
-- ---------------------------------------------------------------------------

-- Registra un reporte. Devuelve si conto para el veto y por que no, si no.
--
-- SECURITY DEFINER con search_path fijado: la app no toca las tablas
-- directamente, solo esta funcion, que valida. search_path se fija a proposito
-- para que un objeto creado en otro esquema no pueda suplantar a estos.
CREATE FUNCTION antiextorsion.registrar_reporte(
    p_id uuid,
    p_numero text,
    p_clase text,
    p_confianza numeric,
    p_dispositivo uuid
) RETURNS TABLE (contado boolean, motivo text)
    LANGUAGE plpgsql
    SECURITY DEFINER
    SET search_path = antiextorsion, pg_temp
AS $$
DECLARE
    v_hoy integer;
BEGIN
    IF EXISTS (SELECT 1 FROM antiextorsion.reportes WHERE id = p_id) THEN
        RETURN QUERY SELECT false, 'duplicado';
        RETURN;
    END IF;

    SELECT count(*) INTO v_hoy
    FROM antiextorsion.reportes
    WHERE dispositivo = p_dispositivo
      AND NOT descartado_por_tope
      AND (recibido_en AT TIME ZONE 'UTC')::date = (now() AT TIME ZONE 'UTC')::date;

    IF v_hoy >= antiextorsion.tope_diario_por_dispositivo() THEN
        INSERT INTO antiextorsion.reportes
            (id, numero, clase, confianza, dispositivo, descartado_por_tope)
        VALUES (p_id, p_numero, p_clase, p_confianza, p_dispositivo, true);
        RETURN QUERY SELECT false, 'tope_diario';
        RETURN;
    END IF;

    INSERT INTO antiextorsion.reportes (id, numero, clase, confianza, dispositivo)
    VALUES (p_id, p_numero, p_clase, p_confianza, p_dispositivo);
    RETURN QUERY SELECT true, NULL::text;
END
$$;

-- Registra una correccion. Es el unico camino por el que el texto de un
-- mensaje llega al servidor, y existe porque la persona pulso el boton.
CREATE FUNCTION antiextorsion.registrar_correccion(
    p_id uuid,
    p_numero text,
    p_texto text,
    p_etiqueta text,
    p_dispositivo uuid
) RETURNS boolean
    LANGUAGE plpgsql
    SECURITY DEFINER
    SET search_path = antiextorsion, pg_temp
AS $$
BEGIN
    INSERT INTO antiextorsion.correcciones
        (id, numero, texto, etiqueta, dispositivo)
    VALUES (p_id, p_numero, p_texto, p_etiqueta, p_dispositivo)
    ON CONFLICT (id) DO NOTHING;
    RETURN true;
END
$$;

-- La lista que el telefono descarga cada 6 horas (SPEC F7).
CREATE FUNCTION antiextorsion.listar_vetados()
    RETURNS TABLE (numero text, dispositivos bigint, vence_en timestamptz)
    LANGUAGE sql
    SECURITY DEFINER
    SET search_path = antiextorsion, pg_temp
AS $$
    SELECT v.numero, v.dispositivos, v.vence_en FROM antiextorsion.numeros_vetados v
$$;

-- ---------------------------------------------------------------------------
-- Permisos
-- ---------------------------------------------------------------------------
-- La clave que viaja en el APK no da acceso a las tablas, solo a las tres
-- funciones (ADR-8). Es la mitigacion que si se puede implementar; la
-- limitacion declarada es que cualquiera con el APK puede llamarlas.

ALTER TABLE antiextorsion.reportes ENABLE ROW LEVEL SECURITY;
ALTER TABLE antiextorsion.correcciones ENABLE ROW LEVEL SECURITY;

REVOKE ALL ON ALL TABLES IN SCHEMA antiextorsion FROM anon;
GRANT USAGE ON SCHEMA antiextorsion TO anon;
GRANT EXECUTE ON FUNCTION antiextorsion.registrar_reporte(uuid, text, text, numeric, uuid) TO anon;
GRANT EXECUTE ON FUNCTION antiextorsion.registrar_correccion(uuid, text, text, text, uuid) TO anon;
GRANT EXECUTE ON FUNCTION antiextorsion.listar_vetados() TO anon;
