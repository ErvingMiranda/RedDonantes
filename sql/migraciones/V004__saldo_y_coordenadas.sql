-- RedDonantes · Entrega A · V004 · Saldo de solicitudes y coordenadas de campaña
-- Corrige dos huecos de V001 señalados en la revisión del PR #1 (V001–V003 ya están aplicadas y no se tocan):
--   1. El saldo solo se controlaba al asignar por UPDATE: un INSERT directo como ASIGNADA o bajar
--      solicitud.cantidad podían dejar una solicitud con más unidades de las pedidas.
--   2. ck_campania_coordenadas aceptaba una sola coordenada, porque un CHECK que da NULL se cumple.
-- Ejecutar con el rol de migración (postgres). Si los datos actuales no cumplen las reglas, no se aplica nada.
-- SUPUESTO: la aplicación usa READ COMMITTED (el nivel predeterminado), del que dependen los bloqueos de abajo.

BEGIN;
SET LOCAL search_path = banco_sangre, pg_catalog;

-- 1a. Asignación de unidades ---------------------------------------------------

-- El control pasa de AFTER UPDATE a BEFORE INSERT OR UPDATE OF destino. Al correr antes que la FK,
-- bloquea la solicitud antes de que la FK tome su FOR KEY SHARE: dos asignaciones simultáneas a la
-- misma solicitud esperan en fila en lugar de interbloquearse.
DROP TRIGGER tg_unidad_controlar_saldo ON unidad_sanguinea;

CREATE OR REPLACE FUNCTION fn_unidad_controlar_saldo() RETURNS trigger
LANGUAGE plpgsql
SET search_path = banco_sangre, pg_catalog
AS $$
DECLARE
    v_cantidad  integer;
    v_asignadas integer;
BEGIN
    IF NEW.destino <> 'ASIGNADA' THEN
        RETURN NEW;
    END IF;
    -- Un cambio desde DESCARTADA o ASIGNADA lo rechaza tg_unidad_proteger_destino.
    IF TG_OP = 'UPDATE' THEN
        IF OLD.destino <> 'DISPONIBLE' THEN
            RETURN NEW;
        END IF;
    END IF;

    -- Si la solicitud no existe o es de otro componente, la rechaza la FK fk_unidad_solicitud.
    SELECT s.cantidad INTO v_cantidad
    FROM solicitud AS s
    WHERE s.id = NEW.solicitud_id AND s.componente = NEW.componente
    FOR UPDATE;
    IF NOT FOUND THEN
        RETURN NEW;
    END IF;

    -- La fila actual aún no está escrita; las procesadas antes en la misma sentencia sí se ven.
    SELECT count(*) INTO v_asignadas
    FROM unidad_sanguinea AS u
    WHERE u.solicitud_id = NEW.solicitud_id AND u.destino = 'ASIGNADA';

    IF v_asignadas + 1 > v_cantidad THEN
        RAISE EXCEPTION 'La solicitud % recibiría % unidades y solo pidió %.',
            NEW.solicitud_id, v_asignadas + 1, v_cantidad
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;
COMMENT ON FUNCTION fn_unidad_controlar_saldo() IS
    'Rechaza una asignación, por INSERT o por UPDATE, que dejaría la solicitud con más unidades de las pedidas.';

CREATE TRIGGER tg_unidad_controlar_saldo
    BEFORE INSERT OR UPDATE OF destino ON unidad_sanguinea
    FOR EACH ROW EXECUTE FUNCTION fn_unidad_controlar_saldo();

-- 1b. Cantidad de la solicitud -------------------------------------------------

CREATE FUNCTION fn_solicitud_proteger_cantidad() RETURNS trigger
LANGUAGE plpgsql
SET search_path = banco_sangre, pg_catalog
AS $$
DECLARE
    v_asignadas integer;
BEGIN
    IF NEW.cantidad >= OLD.cantidad THEN
        RETURN NEW;
    END IF;

    -- Bloquea la solicitud antes de contar: así espera a una asignación en curso y la cuenta al confirmarse.
    PERFORM 1 FROM solicitud AS s WHERE s.id = OLD.id FOR UPDATE;

    SELECT count(*) INTO v_asignadas
    FROM unidad_sanguinea AS u
    WHERE u.solicitud_id = OLD.id AND u.destino = 'ASIGNADA';

    IF NEW.cantidad < v_asignadas THEN
        RAISE EXCEPTION 'La solicitud % ya tiene % unidades asignadas; la cantidad no puede bajar a %.',
            OLD.id, v_asignadas, NEW.cantidad
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;
COMMENT ON FUNCTION fn_solicitud_proteger_cantidad() IS
    'Impide bajar la cantidad de una solicitud por debajo de las unidades que ya tiene asignadas.';

CREATE TRIGGER tg_solicitud_proteger_cantidad
    BEFORE UPDATE OF cantidad ON solicitud
    FOR EACH ROW EXECUTE FUNCTION fn_solicitud_proteger_cantidad();

-- 2. Coordenadas de campaña ----------------------------------------------------

-- Ambas coordenadas dentro de rango, o ninguna. IS NOT NULL evita que un NULL haga pasar el CHECK.
ALTER TABLE campania DROP CONSTRAINT ck_campania_coordenadas;
ALTER TABLE campania ADD CONSTRAINT ck_campania_coordenadas CHECK (
    (latitud IS NULL AND longitud IS NULL)
    OR (latitud IS NOT NULL AND longitud IS NOT NULL
        AND latitud BETWEEN -90 AND 90 AND longitud BETWEEN -180 AND 180)
);

COMMIT;
