-- RedDonantes · Pruebas de restricciones y permisos (entrega A)
-- Ejecutar con una cuenta de aplicación (rd_*) sobre una base de prueba con V001–V003 y la semilla:
--   psql "$BD_URL_PRUEBA" -v ON_ERROR_STOP=1 -f sql/pruebas/P001__restricciones_y_permisos.sql
-- Cada caso espera un error concreto; si el error no ocurre, la prueba falla y se detiene.
-- Todo se revierte al final: la base queda como estaba.

BEGIN;
SET LOCAL search_path = banco_sangre, pg_catalog;

CREATE FUNCTION pg_temp.esperar_error(p_caso text, p_sql text, p_sqlstate text) RETURNS void
LANGUAGE plpgsql AS $$
BEGIN
    BEGIN
        EXECUTE p_sql;
    EXCEPTION WHEN OTHERS THEN
        IF SQLSTATE = p_sqlstate THEN
            RAISE NOTICE 'OK   %  (%: %)', p_caso, SQLSTATE, SQLERRM;
            RETURN;
        END IF;
        RAISE EXCEPTION 'FALLA %: se esperaba % y llegó % (%)', p_caso, p_sqlstate, SQLSTATE, SQLERRM;
    END;
    RAISE EXCEPTION 'FALLA %: la sentencia se ejecutó sin error', p_caso;
END;
$$;

-- Integridad: UNIQUE, CHECK y FK
SELECT pg_temp.esperar_error('Cédula duplicada',
    $q$INSERT INTO donante (cedula, nombres, apellidos, fecha_nacimiento, sexo, grupo_abo, factor_rh, departamento_id)
       VALUES ('001-150390-0001A', 'X', 'Y', DATE '1990-01-01', 'F', 'O', 'POSITIVO', 1)$q$, '23505');
SELECT pg_temp.esperar_error('Cédula con formato inválido',
    $q$INSERT INTO donante (cedula, nombres, apellidos, fecha_nacimiento, sexo, grupo_abo, factor_rh, departamento_id)
       VALUES ('12345', 'X', 'Y', DATE '1990-01-01', 'F', 'O', 'POSITIVO', 1)$q$, '23514');
SELECT pg_temp.esperar_error('Grupo ABO inexistente',
    $q$INSERT INTO donante (cedula, nombres, apellidos, fecha_nacimiento, sexo, grupo_abo, factor_rh, departamento_id)
       VALUES ('999-010101-9999Z', 'X', 'Y', DATE '1990-01-01', 'F', 'C', 'POSITIVO', 1)$q$, '23514');
SELECT pg_temp.esperar_error('Baja lógica sin motivo',
    $q$UPDATE donante SET activo = false, fecha_baja = current_date WHERE cedula = '001-220885-0002B'$q$, '23514');
SELECT pg_temp.esperar_error('Campaña con fechas invertidas',
    $q$INSERT INTO campania (nombre, lugar, departamento_id, fecha_inicio, fecha_fin, meta_unidades)
       VALUES ('X', 'Y', 1, current_date, current_date - 1, 10)$q$, '23514');
SELECT pg_temp.esperar_error('Campaña con meta cero',
    $q$INSERT INTO campania (nombre, lugar, departamento_id, fecha_inicio, fecha_fin, meta_unidades)
       VALUES ('X', 'Y', 1, current_date, current_date, 0)$q$, '23514');
SELECT pg_temp.esperar_error('Solicitud con cantidad cero',
    $q$INSERT INTO solicitud (hospital_id, componente, grupo_abo, factor_rh, fecha_solicitud, cantidad)
       SELECT id, 'PLASMA', 'O', 'POSITIVO', current_date, 0 FROM hospital LIMIT 1$q$, '23514');
SELECT pg_temp.esperar_error('Donación de donante inexistente',
    $q$INSERT INTO donacion (donante_id, fecha_donacion) VALUES (-1, current_date)$q$, '23503');

-- Donación sin unidades: se rechaza al confirmar (se fuerza la comprobación diferida).
SAVEPOINT sp_donacion;
INSERT INTO donacion (donante_id, fecha_donacion)
SELECT id, current_date FROM donante WHERE cedula = '001-220885-0002B';
SELECT pg_temp.esperar_error('Donación sin unidades al confirmar',
    $q$SET CONSTRAINTS tg_donacion_exigir_unidades IMMEDIATE$q$, '23514');
ROLLBACK TO SAVEPOINT sp_donacion;

-- Destinos de la unidad
SELECT pg_temp.esperar_error('Asignada sin solicitud',
    $q$UPDATE unidad_sanguinea SET destino = 'ASIGNADA', fecha_asignacion = now()
       WHERE destino = 'DISPONIBLE' AND componente = 'PLASMA'$q$, '23514');
SELECT pg_temp.esperar_error('Descarte sin motivo',
    $q$UPDATE unidad_sanguinea SET destino = 'DESCARTADA', fecha_descarte = now()
       WHERE destino = 'DISPONIBLE' AND componente = 'PLASMA'$q$, '23514');
SELECT pg_temp.esperar_error('Asignada y descartada a la vez',
    $q$UPDATE unidad_sanguinea AS u SET destino = 'ASIGNADA', solicitud_id = s.id, fecha_asignacion = now(),
              fecha_descarte = now(), motivo_descarte = 'X'
       FROM solicitud AS s WHERE s.componente = u.componente AND u.destino = 'DISPONIBLE'$q$, '23514');
SELECT pg_temp.esperar_error('Componente distinto al de la solicitud',
    $q$UPDATE unidad_sanguinea AS u SET destino = 'ASIGNADA', solicitud_id = s.id, fecha_asignacion = now()
       FROM solicitud AS s WHERE s.componente = 'GLOBULOS_ROJOS' AND u.componente = 'PLASMA'
         AND u.destino = 'DISPONIBLE'$q$, '23503');
SELECT pg_temp.esperar_error('Unidad asignada vuelve a disponible',
    $q$UPDATE unidad_sanguinea SET destino = 'DISPONIBLE', solicitud_id = NULL, fecha_asignacion = NULL
       WHERE destino = 'ASIGNADA'$q$, '23514');
SELECT pg_temp.esperar_error('Unidad descartada pasa a asignada',
    $q$UPDATE unidad_sanguinea AS u SET destino = 'ASIGNADA', solicitud_id = s.id, fecha_asignacion = now(),
              fecha_descarte = NULL, motivo_descarte = NULL
       FROM solicitud AS s WHERE s.componente = u.componente AND u.destino = 'DESCARTADA'$q$, '23514');
SELECT pg_temp.esperar_error('Sobreasignación de una solicitud de 1',
    $q$UPDATE unidad_sanguinea AS u SET destino = 'ASIGNADA', solicitud_id = s.id, fecha_asignacion = now()
       FROM solicitud AS s
       WHERE s.componente = 'GLOBULOS_ROJOS' AND s.cantidad = 1
         AND u.componente = 'GLOBULOS_ROJOS' AND u.destino = 'DISPONIBLE'$q$, '23514');

-- Permisos mínimos de la cuenta de aplicación
SELECT pg_temp.esperar_error('Sin DELETE de donantes',
    $q$DELETE FROM donante WHERE cedula = '001-220885-0002B'$q$, '42501');
SELECT pg_temp.esperar_error('Sin DELETE de unidades',
    $q$DELETE FROM unidad_sanguinea WHERE destino = 'DESCARTADA'$q$, '42501');
SELECT pg_temp.esperar_error('Sin cambiar fecha de una donación',
    $q$UPDATE donacion SET fecha_donacion = current_date WHERE id = (SELECT min(id) FROM donacion)$q$, '42501');
SELECT pg_temp.esperar_error('Sin cambiar vencimiento de una unidad',
    $q$UPDATE unidad_sanguinea SET fecha_vencimiento = current_date + 100 WHERE id = (SELECT min(id) FROM unidad_sanguinea)$q$, '42501');
SELECT pg_temp.esperar_error('Sin escribir en el catálogo',
    $q$INSERT INTO departamento (nombre) VALUES ('Nuevo')$q$, '42501');
SELECT pg_temp.esperar_error('Sin crear tablas en el esquema',
    $q$CREATE TABLE banco_sangre.intrusa (id int)$q$, '42501');
SELECT pg_temp.esperar_error('Sin alterar tablas',
    $q$ALTER TABLE banco_sangre.donante ADD COLUMN x int$q$, '42501');

-- Caso válido: una donación con dos unidades y una asignación al saldo exacto.
SAVEPOINT sp_valido;
WITH d AS (
    INSERT INTO donacion (donante_id, fecha_donacion)
    SELECT id, current_date FROM donante WHERE cedula = '001-220885-0002B'
    RETURNING id
)
INSERT INTO unidad_sanguinea (donacion_id, componente, grupo_abo, factor_rh, fecha_vencimiento)
SELECT d.id, c, 'O', 'POSITIVO', current_date + 42 FROM d, unnest(ARRAY['GLOBULOS_ROJOS', 'PLASMA']) AS c;
SET CONSTRAINTS tg_donacion_exigir_unidades IMMEDIATE;
RELEASE SAVEPOINT sp_valido;

DO $$ BEGIN RAISE NOTICE 'Todas las pruebas pasaron; se revierte la transacción.'; END; $$;
ROLLBACK;
