-- RedDonantes · Crear una cuenta de aplicación por integrante (NO se versiona con contraseña)
-- Ejecutar con psql y el rol de migración, pasando las variables en la línea de comandos:
--   psql "$BD_URL_MIGRACION" -v cuenta=rd_victor -v clave="$(read -s -p 'Clave: ' c; echo "$c")" \
--        -f sql/admin/crear_cuenta_app.sql
-- En el SQL Editor de Supabase, sustituir :'cuenta' y :'clave' a mano y no guardar el texto.
-- Con el Session pooler, el usuario de conexión queda como rd_victor.<referencia_del_proyecto>.

\set ON_ERROR_STOP on

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L IN ROLE reddonantes_app', :'cuenta', :'clave') \gexec

-- Valores de sesión de la cuenta (los de un rol de grupo no se heredan).
SELECT format('ALTER ROLE %I SET search_path = banco_sangre', :'cuenta') \gexec
-- SUPUESTO: tiempos de espera; se ajustan en E, F1 y F2 (D09).
SELECT format('ALTER ROLE %I SET lock_timeout = %L', :'cuenta', '5s') \gexec
SELECT format('ALTER ROLE %I SET statement_timeout = %L', :'cuenta', '30s') \gexec
SELECT format('ALTER ROLE %I SET idle_in_transaction_session_timeout = %L', :'cuenta', '60s') \gexec
SELECT format('ALTER ROLE %I CONNECTION LIMIT 5', :'cuenta') \gexec

-- Revocar una cuenta (integrante que sale o credencial expuesta):
--   ALTER ROLE rd_victor NOLOGIN;            -- corta nuevos inicios de sesión
--   SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE usename = 'rd_victor';
--   DROP ROLE rd_victor;                     -- cuando ya no se necesite
-- Rotar: ALTER ROLE rd_victor PASSWORD '...';  (fuera del historial de comandos)
