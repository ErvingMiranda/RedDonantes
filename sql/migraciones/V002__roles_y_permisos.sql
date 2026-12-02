-- RedDonantes · Entrega A · V002 · Roles y permisos mínimos
-- Se ejecuta con el rol de migración (en Supabase, "postgres" desde el SQL Editor o psql).
-- No crea cuentas con contraseña: las cuentas por integrante se crean con sql/admin/crear_cuenta_app.sql.
--
-- Separación de roles:
--   postgres (migración)    dueño del esquema; crea y altera tablas. Nunca lo usa la aplicación.
--   reddonantes_app         rol de grupo NOLOGIN con los permisos de la aplicación.
--   rd_<integrante>         cuentas LOGIN, una por integrante, miembros de reddonantes_app; revocables.

BEGIN;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_catalog.pg_roles WHERE rolname = 'reddonantes_app') THEN
        CREATE ROLE reddonantes_app NOLOGIN;
    END IF;
END;
$$;
COMMENT ON ROLE reddonantes_app IS
    'Permisos de la aplicación RedDonantes en banco_sangre: leer y escribir lo necesario, sin DDL ni borrados.';

-- Nadie más usa el esquema por defecto; en Supabase esto incluye anon, authenticated y service_role.
REVOKE ALL ON SCHEMA banco_sangre FROM PUBLIC;
REVOKE ALL ON ALL TABLES IN SCHEMA banco_sangre FROM PUBLIC;
REVOKE ALL ON ALL SEQUENCES IN SCHEMA banco_sangre FROM PUBLIC;
REVOKE ALL ON ALL FUNCTIONS IN SCHEMA banco_sangre FROM PUBLIC;

DO $$
DECLARE
    r text;
BEGIN
    FOREACH r IN ARRAY ARRAY['anon', 'authenticated', 'service_role'] LOOP
        IF EXISTS (SELECT 1 FROM pg_catalog.pg_roles WHERE rolname = r) THEN
            EXECUTE format('REVOKE ALL ON SCHEMA banco_sangre FROM %I', r);
            EXECUTE format('REVOKE ALL ON ALL TABLES IN SCHEMA banco_sangre FROM %I', r);
            EXECUTE format('REVOKE ALL ON ALL SEQUENCES IN SCHEMA banco_sangre FROM %I', r);
            EXECUTE format('REVOKE ALL ON ALL FUNCTIONS IN SCHEMA banco_sangre FROM %I', r);
        END IF;
    END LOOP;
END;
$$;

-- USAGE sin CREATE: la aplicación no puede crear objetos en el esquema.
GRANT USAGE ON SCHEMA banco_sangre TO reddonantes_app;

-- Catálogo de solo lectura.
GRANT SELECT ON banco_sangre.departamento TO reddonantes_app;

-- Sin DELETE en ninguna tabla: las bajas son lógicas y el historial se conserva.
GRANT SELECT, INSERT, UPDATE ON
    banco_sangre.donante,
    banco_sangre.campania,
    banco_sangre.hospital,
    banco_sangre.solicitud
TO reddonantes_app;

-- Donaciones: se registran y corrigen observaciones, pero no se cambia el donante ni la fecha.
GRANT SELECT, INSERT ON banco_sangre.donacion TO reddonantes_app;
GRANT UPDATE (campania_id, observaciones) ON banco_sangre.donacion TO reddonantes_app;

-- Unidades: se insertan con la donación; después solo cambia el destino.
GRANT SELECT, INSERT ON banco_sangre.unidad_sanguinea TO reddonantes_app;
GRANT UPDATE (destino, solicitud_id, fecha_asignacion, fecha_descarte, motivo_descarte)
    ON banco_sangre.unidad_sanguinea TO reddonantes_app;

GRANT SELECT ON banco_sangre.v_solicitud_saldo, banco_sangre.v_donante_ultima_donacion TO reddonantes_app;

-- Las columnas GENERATED ALWAYS AS IDENTITY usan secuencias propias.
GRANT USAGE ON ALL SEQUENCES IN SCHEMA banco_sangre TO reddonantes_app;

-- Las funciones de trigger se ejecutan al disparar; no hace falta EXECUTE para la aplicación.

COMMIT;
