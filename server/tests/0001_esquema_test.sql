-- Comprueba que la migracion 0001 dejo el esquema creado.
--
-- Convencion de las pruebas del servidor: una prueba es SQL que lanza una
-- excepcion cuando el estado no es el esperado. Se ejecutan con
-- `psql -v ON_ERROR_STOP=1`, asi que la primera excepcion corta la corrida y
-- devuelve codigo distinto de cero. Sin dependencias ni extensiones.

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.schemata
        WHERE schema_name = 'antiextorsion'
    ) THEN
        RAISE EXCEPTION 'el esquema antiextorsion no existe';
    END IF;
END
$$;

\echo '  ok  0001_esquema_test'
