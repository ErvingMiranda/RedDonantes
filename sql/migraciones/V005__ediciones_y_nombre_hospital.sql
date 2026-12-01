-- Las fichas abiertas conservan la versión que leyó el operador. Las filas existentes parten de cero.
BEGIN;
SET LOCAL search_path = banco_sangre, pg_catalog;

ALTER TABLE campania ADD COLUMN version bigint NOT NULL DEFAULT 0;
ALTER TABLE hospital ADD COLUMN version bigint NOT NULL DEFAULT 0;
COMMENT ON COLUMN campania.version IS 'Versión de edición que Hibernate comprueba al guardar la ficha.';
COMMENT ON COLUMN hospital.version IS 'Versión de edición que Hibernate comprueba al guardar la ficha.';

-- Las sesiones que todavía usan la versión anterior de la aplicación también invalidan las fichas abiertas.
CREATE FUNCTION incrementar_version_ficha() RETURNS trigger
LANGUAGE plpgsql SET search_path = pg_catalog AS $$
BEGIN
    NEW.version := OLD.version + 1;
    RETURN NEW;
END;
$$;
CREATE TRIGGER tg_campania_version BEFORE UPDATE ON campania
    FOR EACH ROW EXECUTE FUNCTION incrementar_version_ficha();
CREATE TRIGGER tg_hospital_version BEFORE UPDATE ON hospital
    FOR EACH ROW EXECUTE FUNCTION incrementar_version_ficha();

-- Dos altas pueden pasar la consulta previa a la vez. El índice decide también en ese caso.
-- Si ya hay nombres equivalentes, la migración se revierte entera para que el equipo revise esas filas.
CREATE UNIQUE INDEX uq_hospital_nombre_normalizado ON hospital (lower(trim(nombre)));
COMMIT;
