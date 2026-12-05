-- 0001: espacio de nombres del servidor.
--
-- El esquema real (log de reportes, proyeccion de vetados, correcciones) es la
-- tarea T9 del PLAN, dia 4. Esta migracion solo crea el espacio de nombres para
-- que el andamiaje de T0 tenga algo que aplicar y algo que comprobar.

CREATE SCHEMA IF NOT EXISTS antiextorsion;

COMMENT ON SCHEMA antiextorsion IS
    'Log de eventos y proyecciones de la app antiextorsion. Ver SPEC.md F6.';
