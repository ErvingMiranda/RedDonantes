-- RedDonantes · Pruebas de V004: saldo de solicitudes y coordenadas de campaña
-- Ejecutar con una cuenta de aplicación (rd_*) sobre una base con V001–V004 y la semilla S001:
--   psql -X -q -v ON_ERROR_STOP=1 -f sql/pruebas/P002__saldo_y_coordenadas.sql
-- Cada caso espera un error con su SQLSTATE y un fragmento del mensaje, o que la sentencia se acepte.
-- Todo se revierte al final: la base queda como estaba.

BEGIN;
SET LOCAL search_path = banco_sangre, pg_catalog;

CREATE FUNCTION pg_temp.esperar_error(p_caso text, p_sql text, p_sqlstate text, p_fragmento text) RETURNS void
LANGUAGE plpgsql AS $$
BEGIN
    BEGIN
        EXECUTE p_sql;
    EXCEPTION WHEN OTHERS THEN
        IF SQLSTATE = p_sqlstate AND position(p_fragmento IN SQLERRM) > 0 THEN
            RAISE NOTICE 'OK   %  (%: %)', p_caso, SQLSTATE, SQLERRM;
            RETURN;
        END IF;
        RAISE EXCEPTION 'FALLA %: se esperaba % con «%» y llegó % (%)', p_caso, p_sqlstate, p_fragmento, SQLSTATE, SQLERRM;
    END;
    RAISE EXCEPTION 'FALLA %: la sentencia se ejecutó sin error', p_caso;
END;
$$;

CREATE FUNCTION pg_temp.esperar_exito(p_caso text, p_sql text) RETURNS void
LANGUAGE plpgsql AS $$
BEGIN
    EXECUTE p_sql;
    RAISE NOTICE 'OK   %  (aceptada)', p_caso;
EXCEPTION WHEN OTHERS THEN
    RAISE EXCEPTION 'FALLA %: se esperaba que se aceptara y llegó % (%)', p_caso, SQLSTATE, SQLERRM;
END;
$$;

CREATE FUNCTION pg_temp.comprobar(p_caso text, p_condicion boolean) RETURNS void
LANGUAGE plpgsql AS $$
BEGIN
    IF p_condicion IS NOT TRUE THEN
        RAISE EXCEPTION 'FALLA %', p_caso;
    END IF;
    RAISE NOTICE 'OK   %', p_caso;
END;
$$;

-- Solicitudes de la semilla por hospital: A (3 glóbulos rojos, 1 asignada), B (1 glóbulo rojo) y C (2 plasma).
CREATE FUNCTION pg_temp.solicitud(p_hospital text) RETURNS bigint
LANGUAGE sql AS $$
    SELECT s.id FROM banco_sangre.solicitud AS s
    JOIN banco_sangre.hospital AS h ON h.id = s.hospital_id
    WHERE h.nombre = 'Hospital de demostración ' || p_hospital;
$$;

CREATE FUNCTION pg_temp.tiene_saldo(p_hospital text, p_saldo integer, p_estado text) RETURNS boolean
LANGUAGE sql AS $$
    SELECT EXISTS (SELECT 1 FROM banco_sangre.v_solicitud_saldo AS v
                   WHERE v.solicitud_id = pg_temp.solicitud(p_hospital)
                     AND v.saldo = p_saldo AND v.estado = p_estado);
$$;

-- Precondiciones: los casos dependen del estado de la semilla.
SELECT pg_temp.comprobar('Precondición: ninguna solicitud con saldo negativo',
    NOT EXISTS (SELECT 1 FROM v_solicitud_saldo WHERE saldo < 0));
SELECT pg_temp.comprobar('Precondición: A con saldo 2, B con saldo 1 y C con saldo 2',
    pg_temp.tiene_saldo('A', 2, 'PARCIAL') AND pg_temp.tiene_saldo('B', 1, 'PENDIENTE')
    AND pg_temp.tiene_saldo('C', 2, 'PENDIENTE'));

-- Asignación por UPDATE
SELECT pg_temp.esperar_exito('Asignación por UPDATE hasta completar B',
    $q$UPDATE unidad_sanguinea SET destino = 'ASIGNADA', solicitud_id = pg_temp.solicitud('B'), fecha_asignacion = now()
       WHERE id = (SELECT min(id) FROM unidad_sanguinea WHERE destino = 'DISPONIBLE' AND componente = 'GLOBULOS_ROJOS')$q$);
SELECT pg_temp.comprobar('B queda COMPLETA con saldo 0', pg_temp.tiene_saldo('B', 0, 'COMPLETA'));
SELECT pg_temp.esperar_error('Asignación por UPDATE a B ya completa',
    $q$UPDATE unidad_sanguinea SET destino = 'ASIGNADA', solicitud_id = pg_temp.solicitud('B'), fecha_asignacion = now()
       WHERE id = (SELECT min(id) FROM unidad_sanguinea WHERE destino = 'DISPONIBLE' AND componente = 'GLOBULOS_ROJOS')$q$,
    '23514', 'solo pidió 1');

-- Asignación por INSERT: una donación nueva de la prueba recibe las unidades.
INSERT INTO donacion (donante_id, fecha_donacion, observaciones)
SELECT id, current_date, 'Prueba P002' FROM donante WHERE cedula = '001-220885-0002B';

SELECT pg_temp.esperar_error('INSERT de una unidad ya ASIGNADA en B completa',
    $q$INSERT INTO unidad_sanguinea (donacion_id, componente, grupo_abo, factor_rh, fecha_vencimiento,
                                     destino, solicitud_id, fecha_asignacion)
       SELECT id, 'GLOBULOS_ROJOS', 'O', 'POSITIVO', current_date + 42, 'ASIGNADA', pg_temp.solicitud('B'), now()
       FROM donacion WHERE observaciones = 'Prueba P002'$q$,
    '23514', 'solo pidió 1');
SELECT pg_temp.esperar_exito('INSERT de una unidad ASIGNADA en C con saldo',
    $q$INSERT INTO unidad_sanguinea (donacion_id, componente, grupo_abo, factor_rh, fecha_vencimiento,
                                     destino, solicitud_id, fecha_asignacion)
       SELECT id, 'PLASMA', 'O', 'POSITIVO', current_date + 365, 'ASIGNADA', pg_temp.solicitud('C'), now()
       FROM donacion WHERE observaciones = 'Prueba P002'$q$);
SELECT pg_temp.comprobar('C queda PARCIAL con saldo 1', pg_temp.tiene_saldo('C', 1, 'PARCIAL'));
SELECT pg_temp.esperar_error('INSERT ASIGNADA en una solicitud de otro componente',
    $q$INSERT INTO unidad_sanguinea (donacion_id, componente, grupo_abo, factor_rh, fecha_vencimiento,
                                     destino, solicitud_id, fecha_asignacion)
       SELECT id, 'GLOBULOS_ROJOS', 'O', 'POSITIVO', current_date + 42, 'ASIGNADA', pg_temp.solicitud('C'), now()
       FROM donacion WHERE observaciones = 'Prueba P002'$q$,
    '23503', 'fk_unidad_solicitud');

-- Cantidad de la solicitud: A pasa a 2 asignadas de 3.
SELECT pg_temp.esperar_exito('Segunda asignación a A',
    $q$UPDATE unidad_sanguinea SET destino = 'ASIGNADA', solicitud_id = pg_temp.solicitud('A'), fecha_asignacion = now()
       WHERE id = (SELECT min(id) FROM unidad_sanguinea WHERE destino = 'DISPONIBLE' AND componente = 'GLOBULOS_ROJOS')$q$);
SELECT pg_temp.esperar_error('Bajar la cantidad de A por debajo de sus 2 asignadas',
    $q$UPDATE solicitud SET cantidad = 1 WHERE id = pg_temp.solicitud('A')$q$,
    '23514', 'no puede bajar a 1');
SELECT pg_temp.esperar_exito('Bajar la cantidad de A hasta sus 2 asignadas',
    $q$UPDATE solicitud SET cantidad = 2 WHERE id = pg_temp.solicitud('A')$q$);
SELECT pg_temp.comprobar('A queda COMPLETA con saldo 0', pg_temp.tiene_saldo('A', 0, 'COMPLETA'));
SELECT pg_temp.esperar_exito('Subir la cantidad de A',
    $q$UPDATE solicitud SET cantidad = 4 WHERE id = pg_temp.solicitud('A')$q$);
SELECT pg_temp.comprobar('Ninguna solicitud queda con saldo negativo',
    NOT EXISTS (SELECT 1 FROM v_solicitud_saldo WHERE saldo < 0));

-- Coordenadas de campaña: ambas dentro de rango, o ninguna.
SELECT pg_temp.esperar_error('Campaña solo con latitud',
    $q$INSERT INTO campania (nombre, lugar, departamento_id, fecha_inicio, fecha_fin, meta_unidades, latitud)
       SELECT 'Prueba P002', 'Lugar P002', id, current_date, current_date, 10, 12.136389
       FROM departamento WHERE nombre = 'Managua'$q$,
    '23514', 'ck_campania_coordenadas');
SELECT pg_temp.esperar_error('Campaña solo con longitud',
    $q$INSERT INTO campania (nombre, lugar, departamento_id, fecha_inicio, fecha_fin, meta_unidades, longitud)
       SELECT 'Prueba P002', 'Lugar P002', id, current_date, current_date, 10, -86.251389
       FROM departamento WHERE nombre = 'Managua'$q$,
    '23514', 'ck_campania_coordenadas');
SELECT pg_temp.esperar_error('Latitud fuera de rango',
    $q$INSERT INTO campania (nombre, lugar, departamento_id, fecha_inicio, fecha_fin, meta_unidades, latitud, longitud)
       SELECT 'Prueba P002', 'Lugar P002', id, current_date, current_date, 10, 95, -86.251389
       FROM departamento WHERE nombre = 'Managua'$q$,
    '23514', 'ck_campania_coordenadas');
SELECT pg_temp.esperar_error('Longitud fuera de rango',
    $q$INSERT INTO campania (nombre, lugar, departamento_id, fecha_inicio, fecha_fin, meta_unidades, latitud, longitud)
       SELECT 'Prueba P002', 'Lugar P002', id, current_date, current_date, 10, 12.136389, -200
       FROM departamento WHERE nombre = 'Managua'$q$,
    '23514', 'ck_campania_coordenadas');
SELECT pg_temp.esperar_exito('Campaña con ambas coordenadas válidas',
    $q$INSERT INTO campania (nombre, lugar, departamento_id, fecha_inicio, fecha_fin, meta_unidades, latitud, longitud)
       SELECT 'Prueba P002 con coordenadas', 'Lugar P002', id, current_date, current_date, 10, 12.136389, -86.251389
       FROM departamento WHERE nombre = 'Managua'$q$);
SELECT pg_temp.esperar_exito('Campaña sin coordenadas',
    $q$INSERT INTO campania (nombre, lugar, departamento_id, fecha_inicio, fecha_fin, meta_unidades)
       SELECT 'Prueba P002 sin coordenadas', 'Lugar P002', id, current_date, current_date, 10
       FROM departamento WHERE nombre = 'Managua'$q$);
SELECT pg_temp.esperar_error('UPDATE que deja una sola coordenada',
    $q$UPDATE campania SET longitud = NULL WHERE nombre = 'Prueba P002 con coordenadas'$q$,
    '23514', 'ck_campania_coordenadas');

DO $$ BEGIN RAISE NOTICE 'Todas las pruebas pasaron; se revierte la transacción.'; END; $$;
ROLLBACK;
