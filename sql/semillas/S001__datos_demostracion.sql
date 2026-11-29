-- RedDonantes · Datos semilla de demostración
-- TODOS LOS DATOS SON FICTICIOS: nombres, cédulas, teléfonos y hospitales no corresponden a personas
-- ni instituciones reales. Las fechas son relativas al día de carga para que la demo tenga unidades
-- vigentes, próximas a vencer y vencidas.
-- SUPUESTO de caducidad (propuesta sin validar): glóbulos rojos 42 días, plasma 365, plaquetas 5.
-- Ejecutar con el rol de migración, después de V001–V003, sobre un esquema sin datos de demo.

BEGIN;
SET LOCAL search_path = banco_sangre, pg_catalog;

-- Hospitales de demostración
INSERT INTO hospital (nombre, departamento_id, telefono)
SELECT h.nombre, d.id, h.telefono
FROM (VALUES
    ('Hospital de demostración A', 'Managua',    '2200-0001'),
    ('Hospital de demostración B', 'León',       '2200-0002'),
    ('Hospital de demostración C', 'Matagalpa',  '2200-0003'),
    ('Hospital de demostración D', 'Granada',    '2200-0004')
) AS h (nombre, departamento, telefono)
JOIN departamento AS d ON d.nombre = h.departamento;

-- Campañas de demostración
INSERT INTO campania (nombre, lugar, departamento_id, fecha_inicio, fecha_fin, meta_unidades, estado)
SELECT c.nombre, c.lugar, d.id, current_date + c.ini, current_date + c.fin, c.meta, c.estado
FROM (VALUES
    ('Campaña universitaria de demostración', 'Campus de demostración, Managua', 'Managua',   -45, -38, 40, 'FINALIZADA'),
    ('Jornada comunitaria de demostración',   'Parque central, León',            'León',      -10,  -8, 25, 'FINALIZADA'),
    ('Campaña de fin de año de demostración', 'Centro comunal, Matagalpa',       'Matagalpa',   5,  12, 30, 'PLANIFICADA')
) AS c (nombre, lugar, departamento, ini, fin, meta, estado)
JOIN departamento AS d ON d.nombre = c.departamento;

-- Donantes ficticios (cédulas con formato válido, inventadas)
INSERT INTO donante (cedula, nombres, apellidos, fecha_nacimiento, sexo, grupo_abo, factor_rh,
                     telefono, departamento_id, impedimento_hasta, impedimento_motivo,
                     activo, fecha_baja, motivo_baja)
SELECT p.cedula, p.nombres, p.apellidos, p.nacimiento, p.sexo, p.abo, p.rh,
       p.telefono, d.id, p.imp_hasta, p.imp_motivo,
       p.activo, p.baja, p.motivo_baja
FROM (VALUES
    ('001-150390-0001A', 'Ana Lucía',   'Prueba Uno',     DATE '1990-03-15', 'F', 'O',  'NEGATIVO', '8800-0001', 'Managua',   NULL::date, NULL, true,  NULL::date, NULL),
    ('001-220885-0002B', 'Carlos',      'Prueba Dos',     DATE '1985-08-22', 'M', 'O',  'POSITIVO', '8800-0002', 'Managua',   NULL, NULL, true,  NULL, NULL),
    ('281-010195-0003C', 'María José',  'Prueba Tres',    DATE '1995-01-01', 'F', 'A',  'POSITIVO', '8800-0003', 'León',      NULL, NULL, true,  NULL, NULL),
    ('281-300792-0004D', 'José Luis',   'Prueba Cuatro',  DATE '1992-07-30', 'M', 'A',  'NEGATIVO', '8800-0004', 'León',      NULL, NULL, true,  NULL, NULL),
    ('441-120688-0005E', 'Rosa Elena',  'Prueba Cinco',   DATE '1988-06-12', 'F', 'B',  'POSITIVO', '8800-0005', 'Matagalpa', NULL, NULL, true,  NULL, NULL),
    ('441-050580-0006F', 'Pedro',       'Prueba Seis',    DATE '1980-05-05', 'M', 'B',  'NEGATIVO', '8800-0006', 'Matagalpa', NULL, NULL, true,  NULL, NULL),
    ('201-180999-0007G', 'Lucía',       'Prueba Siete',   DATE '1999-09-18', 'F', 'AB', 'POSITIVO', '8800-0007', 'Granada',   NULL, NULL, true,  NULL, NULL),
    ('201-250275-0008H', 'Jorge',       'Prueba Ocho',    DATE '1975-02-25', 'M', 'AB', 'NEGATIVO', '8800-0008', 'Granada',   NULL, NULL, true,  NULL, NULL),
    ('401-140301-0009J', 'Sofía',       'Prueba Nueve',   DATE '2001-03-14', 'F', 'O',  'POSITIVO', '8800-0009', 'Masaya',    current_date + 20, 'Impedimento temporal de demostración', true, NULL, NULL),
    ('161-090970-0010K', 'Manuel',      'Prueba Diez',    DATE '1970-09-09', 'M', 'A',  'POSITIVO', '8800-0010', 'Estelí',    NULL, NULL, false, current_date - 30, 'Baja de demostración a petición del donante'),
    ('001-031203-0011L', 'Valeria',     'Prueba Once',    DATE '2003-12-03', 'F', 'O',  'NEGATIVO', '8800-0011', 'Managua',   NULL, NULL, true,  NULL, NULL),
    ('121-271186-0012M', 'Andrés',      'Prueba Doce',    DATE '1986-11-27', 'M', 'O',  'POSITIVO', NULL,        'Chinandega', NULL, NULL, true,  NULL, NULL),
    ('001-070793-0013N', 'Ricardo',     'Prueba Trece',   DATE '1993-07-07', 'M', 'O',  'NEGATIVO', '8800-0013', 'Managua',   NULL, NULL, true,  NULL, NULL)
) AS p (cedula, nombres, apellidos, nacimiento, sexo, abo, rh, telefono, departamento,
        imp_hasta, imp_motivo, activo, baja, motivo_baja)
JOIN departamento AS d ON d.nombre = p.departamento;

-- Ayuda local de la semilla: registra una donación y sus unidades en la misma transacción.
CREATE FUNCTION pg_temp.registrar_donacion(p_cedula text, p_dias_atras integer,
                                           p_campania text, p_componentes text[])
RETURNS bigint
LANGUAGE plpgsql AS $$
DECLARE
    v_donacion bigint;
BEGIN
    INSERT INTO banco_sangre.donacion (donante_id, campania_id, fecha_donacion)
    SELECT d.id, (SELECT c.id FROM banco_sangre.campania AS c WHERE c.nombre = p_campania),
           current_date - p_dias_atras
    FROM banco_sangre.donante AS d
    WHERE d.cedula = p_cedula
    RETURNING id INTO v_donacion;

    INSERT INTO banco_sangre.unidad_sanguinea (donacion_id, componente, grupo_abo, factor_rh, fecha_vencimiento)
    SELECT v_donacion, c.componente, d.grupo_abo, d.factor_rh,
           current_date - p_dias_atras + CASE c.componente
               WHEN 'GLOBULOS_ROJOS' THEN 42
               WHEN 'PLASMA'         THEN 365
               WHEN 'PLAQUETAS'      THEN 5
           END
    FROM banco_sangre.donante AS d
    CROSS JOIN unnest(p_componentes) AS c (componente)
    WHERE d.cedula = p_cedula;

    RETURN v_donacion;
END;
$$;

SELECT pg_temp.registrar_donacion('001-150390-0001A', 40, 'Campaña universitaria de demostración', ARRAY['GLOBULOS_ROJOS', 'PLASMA']);   -- GR O− vence en 2 días
SELECT pg_temp.registrar_donacion('001-220885-0002B', 39, 'Campaña universitaria de demostración', ARRAY['GLOBULOS_ROJOS', 'PLASMA']);
SELECT pg_temp.registrar_donacion('281-010195-0003C', 38, 'Campaña universitaria de demostración', ARRAY['GLOBULOS_ROJOS']);
SELECT pg_temp.registrar_donacion('281-300792-0004D', 10, 'Jornada comunitaria de demostración',   ARRAY['GLOBULOS_ROJOS', 'PLASMA', 'PLAQUETAS']); -- plaquetas vencidas
SELECT pg_temp.registrar_donacion('441-120688-0005E',  9, 'Jornada comunitaria de demostración',   ARRAY['GLOBULOS_ROJOS', 'PLASMA']);
SELECT pg_temp.registrar_donacion('441-050580-0006F',  4, NULL,                                    ARRAY['GLOBULOS_ROJOS', 'PLAQUETAS']); -- plaquetas vencen en 1 día
SELECT pg_temp.registrar_donacion('201-180999-0007G',  3, NULL,                                    ARRAY['GLOBULOS_ROJOS', 'PLASMA', 'PLAQUETAS']);
SELECT pg_temp.registrar_donacion('201-250275-0008H', 20, NULL,                                    ARRAY['PLASMA']);
SELECT pg_temp.registrar_donacion('001-031203-0011L', 45, 'Campaña universitaria de demostración', ARRAY['GLOBULOS_ROJOS']);   -- GR O− ya vencido
SELECT pg_temp.registrar_donacion('121-271186-0012M',  2, NULL,                                    ARRAY['GLOBULOS_ROJOS', 'PLASMA']);
SELECT pg_temp.registrar_donacion('001-070793-0013N', 15, NULL,                                    ARRAY['GLOBULOS_ROJOS', 'PLASMA']);   -- GR O− que se asigna abajo
SELECT pg_temp.registrar_donacion('161-090970-0010K', 200, NULL,                                   ARRAY['PLASMA']);    -- historial de un donante dado de baja

-- Solicitudes de demostración
INSERT INTO solicitud (hospital_id, componente, grupo_abo, factor_rh, prioridad, fecha_solicitud, cantidad)
SELECT h.id, s.componente, s.abo, s.rh, s.prioridad, current_date - s.dias, s.cantidad
FROM (VALUES
    ('Hospital de demostración A', 'GLOBULOS_ROJOS', 'O',  'NEGATIVO', 'URGENTE', 1, 3),
    ('Hospital de demostración B', 'GLOBULOS_ROJOS', 'AB', 'NEGATIVO', 'URGENTE', 0, 1),
    ('Hospital de demostración C', 'PLASMA',         'A',  'POSITIVO', 'NORMAL',  2, 2),
    ('Hospital de demostración D', 'PLAQUETAS',      'B',  'POSITIVO', 'NORMAL',  1, 1)
) AS s (hospital, componente, abo, rh, prioridad, dias, cantidad)
JOIN hospital AS h ON h.nombre = s.hospital;

-- Historial por unidad: una asignación parcial (1 de 3) y un descarte con motivo.
UPDATE unidad_sanguinea AS u
SET destino = 'ASIGNADA',
    solicitud_id = s.id,
    fecha_asignacion = now() - interval '1 hour'
FROM solicitud AS s, donacion AS n, donante AS d
WHERE s.componente = 'GLOBULOS_ROJOS' AND s.grupo_abo = 'O' AND s.factor_rh = 'NEGATIVO'
  AND n.id = u.donacion_id AND d.id = n.donante_id AND d.cedula = '001-070793-0013N'
  AND u.componente = 'GLOBULOS_ROJOS';

UPDATE unidad_sanguinea AS u
SET destino = 'DESCARTADA',
    fecha_descarte = now() - interval '2 days',
    motivo_descarte = 'Descarte de demostración: unidad vencida sin asignar'
FROM donacion AS n, donante AS d
WHERE n.id = u.donacion_id AND d.id = n.donante_id AND d.cedula = '281-300792-0004D'
  AND u.componente = 'PLAQUETAS';

COMMIT;
