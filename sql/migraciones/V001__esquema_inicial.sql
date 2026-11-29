-- RedDonantes · Entrega A · V001 · Esquema inicial banco_sangre
-- Simulación académica (caso Cruz Blanca, Nicaragua). Datos ficticios y reglas simuladas.
-- Se ejecuta una sola vez, con el rol de migración, sobre una base sin el esquema.
-- Marcas: "SUPUESTO" = decisión provisional que falta validar (ver NOTAS-entrega-A.md).

BEGIN;

CREATE SCHEMA banco_sangre;
COMMENT ON SCHEMA banco_sangre IS
    'Esquema de RedDonantes: simulación académica de un banco de sangre. No se expone por la Data API de Supabase.';

SET LOCAL search_path = banco_sangre, pg_catalog;

-- ---------------------------------------------------------------------------
-- Catálogo de departamentos
-- ---------------------------------------------------------------------------
CREATE TABLE departamento (
    id      integer      GENERATED ALWAYS AS IDENTITY,
    nombre  varchar(60)  NOT NULL,
    CONSTRAINT pk_departamento PRIMARY KEY (id),
    CONSTRAINT uq_departamento_nombre UNIQUE (nombre),
    CONSTRAINT ck_departamento_nombre CHECK (btrim(nombre) <> '')
);
COMMENT ON TABLE departamento IS
    'Catálogo de departamentos y regiones autónomas de Nicaragua, usado por donantes, campañas y hospitales.';
COMMENT ON COLUMN departamento.id IS 'Identificador estable del departamento.';
COMMENT ON COLUMN departamento.nombre IS 'Nombre oficial del departamento o región autónoma.';

-- ---------------------------------------------------------------------------
-- Donantes
-- ---------------------------------------------------------------------------
CREATE TABLE donante (
    id                  bigint        GENERATED ALWAYS AS IDENTITY,
    cedula              varchar(16)   NOT NULL,
    nombres             varchar(80)   NOT NULL,
    apellidos           varchar(80)   NOT NULL,
    fecha_nacimiento    date          NOT NULL,
    sexo                varchar(1)    NOT NULL,
    grupo_abo           varchar(2)    NOT NULL,
    factor_rh           varchar(8)    NOT NULL,
    telefono            varchar(20),
    correo              varchar(120),
    departamento_id     integer       NOT NULL,
    impedimento_hasta   date,
    impedimento_motivo  varchar(200),
    activo              boolean       NOT NULL DEFAULT true,
    fecha_baja          date,
    motivo_baja         varchar(200),
    creado_en           timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT pk_donante PRIMARY KEY (id),
    CONSTRAINT uq_donante_cedula UNIQUE (cedula),
    -- Formato de cédula nicaragüense (###-######-####L); los valores de semilla son ficticios.
    CONSTRAINT ck_donante_cedula CHECK (cedula ~ '^[0-9]{3}-[0-9]{6}-[0-9]{4}[A-Z]$'),
    CONSTRAINT ck_donante_nombres CHECK (btrim(nombres) <> '' AND btrim(apellidos) <> ''),
    CONSTRAINT ck_donante_sexo CHECK (sexo IN ('F', 'M')),
    CONSTRAINT ck_donante_grupo_abo CHECK (grupo_abo IN ('O', 'A', 'B', 'AB')),
    CONSTRAINT ck_donante_factor_rh CHECK (factor_rh IN ('POSITIVO', 'NEGATIVO')),
    -- SUPUESTO: edad 18–65 (propuesta de reglas sin validar); se aplica al donar, en el servicio. Aquí solo se impide una fecha absurda.
    CONSTRAINT ck_donante_fecha_nacimiento CHECK (fecha_nacimiento > DATE '1900-01-01'),
    CONSTRAINT ck_donante_correo CHECK (correo IS NULL OR correo ~ '^[^@\s]+@[^@\s]+\.[^@\s]+$'),
    CONSTRAINT ck_donante_impedimento CHECK (impedimento_motivo IS NULL OR impedimento_hasta IS NOT NULL),
    -- Baja lógica: un donante inactivo conserva su historial y tiene fecha y motivo de baja.
    CONSTRAINT ck_donante_baja CHECK (
        (activo AND fecha_baja IS NULL AND motivo_baja IS NULL)
        OR (NOT activo AND fecha_baja IS NOT NULL AND btrim(coalesce(motivo_baja, '')) <> '')
    ),
    CONSTRAINT fk_donante_departamento FOREIGN KEY (departamento_id)
        REFERENCES departamento (id) ON UPDATE RESTRICT ON DELETE RESTRICT
);
CREATE INDEX ix_donante_departamento ON donante (departamento_id);
CREATE INDEX ix_donante_grupo ON donante (grupo_abo, factor_rh);
CREATE INDEX ix_donante_apellidos ON donante (lower(apellidos), lower(nombres));

COMMENT ON TABLE donante IS 'Registro académico de personas donantes. La baja es lógica y conserva el historial.';
COMMENT ON COLUMN donante.id IS 'Identificador estable del donante; se imprime en el carnet.';
COMMENT ON COLUMN donante.cedula IS 'Identificador de demostración del donante, único, con formato de cédula nicaragüense.';
COMMENT ON COLUMN donante.nombres IS 'Nombres ficticios del donante.';
COMMENT ON COLUMN donante.apellidos IS 'Apellidos ficticios del donante.';
COMMENT ON COLUMN donante.fecha_nacimiento IS 'Fecha de nacimiento, usada para la regla simulada de edad.';
COMMENT ON COLUMN donante.sexo IS 'F o M; determina el intervalo mínimo simulado entre donaciones (4 o 3 meses).';
COMMENT ON COLUMN donante.grupo_abo IS 'Grupo ABO del donante: O, A, B o AB.';
COMMENT ON COLUMN donante.factor_rh IS 'Factor Rh del donante: POSITIVO o NEGATIVO.';
COMMENT ON COLUMN donante.telefono IS 'Teléfono de contacto ficticio, opcional.';
COMMENT ON COLUMN donante.correo IS 'Correo de contacto ficticio, opcional.';
COMMENT ON COLUMN donante.departamento_id IS 'Departamento de residencia; ordena la lista de candidatos.';
COMMENT ON COLUMN donante.impedimento_hasta IS 'Fecha hasta la que rige un impedimento temporal; vacía si no hay impedimento.';
COMMENT ON COLUMN donante.impedimento_motivo IS 'Motivo breve del impedimento temporal, sin datos clínicos reales.';
COMMENT ON COLUMN donante.activo IS 'Falso tras la baja lógica; el donante deja de aparecer como candidato.';
COMMENT ON COLUMN donante.fecha_baja IS 'Fecha de la baja lógica; obligatoria si el donante está inactivo.';
COMMENT ON COLUMN donante.motivo_baja IS 'Motivo de la baja lógica; obligatorio si el donante está inactivo.';
COMMENT ON COLUMN donante.creado_en IS 'Momento del alta en la base.';

-- ---------------------------------------------------------------------------
-- Campañas y hospitales
-- ---------------------------------------------------------------------------
CREATE TABLE campania (
    id               bigint        GENERATED ALWAYS AS IDENTITY,
    nombre           varchar(120)  NOT NULL,
    lugar            varchar(160)  NOT NULL,
    departamento_id  integer       NOT NULL,
    fecha_inicio     date          NOT NULL,
    fecha_fin        date          NOT NULL,
    meta_unidades    integer       NOT NULL,
    estado           varchar(12)   NOT NULL DEFAULT 'PLANIFICADA',
    latitud          numeric(9,6),
    longitud         numeric(9,6),
    creado_en        timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT pk_campania PRIMARY KEY (id),
    CONSTRAINT ck_campania_textos CHECK (btrim(nombre) <> '' AND btrim(lugar) <> ''),
    CONSTRAINT ck_campania_fechas CHECK (fecha_fin >= fecha_inicio),
    CONSTRAINT ck_campania_meta CHECK (meta_unidades > 0),
    -- SUPUESTO: estados de campaña.
    CONSTRAINT ck_campania_estado CHECK (estado IN ('PLANIFICADA', 'EN_CURSO', 'FINALIZADA', 'CANCELADA')),
    CONSTRAINT ck_campania_coordenadas CHECK (
        (latitud IS NULL AND longitud IS NULL)
        OR (latitud BETWEEN -90 AND 90 AND longitud BETWEEN -180 AND 180)
    ),
    CONSTRAINT fk_campania_departamento FOREIGN KEY (departamento_id)
        REFERENCES departamento (id) ON UPDATE RESTRICT ON DELETE RESTRICT
);
CREATE INDEX ix_campania_departamento ON campania (departamento_id);
CREATE INDEX ix_campania_fechas ON campania (fecha_inicio, fecha_fin);

COMMENT ON TABLE campania IS 'Campañas de donación con lugar, fechas, meta y estado.';
COMMENT ON COLUMN campania.id IS 'Identificador estable de la campaña.';
COMMENT ON COLUMN campania.nombre IS 'Nombre visible de la campaña.';
COMMENT ON COLUMN campania.lugar IS 'Localidad o sitio; puede venir de Open-Meteo Geocoding o escribirse a mano.';
COMMENT ON COLUMN campania.departamento_id IS 'Departamento donde se realiza la campaña.';
COMMENT ON COLUMN campania.fecha_inicio IS 'Primer día de la campaña.';
COMMENT ON COLUMN campania.fecha_fin IS 'Último día de la campaña; no puede ser anterior al inicio.';
COMMENT ON COLUMN campania.meta_unidades IS 'Meta de unidades a recolectar; entero positivo.';
COMMENT ON COLUMN campania.estado IS 'PLANIFICADA, EN_CURSO, FINALIZADA o CANCELADA.';
COMMENT ON COLUMN campania.latitud IS 'Latitud del resultado de geocodificación elegido; vacía si se editó a mano.';
COMMENT ON COLUMN campania.longitud IS 'Longitud del resultado de geocodificación elegido; vacía si se editó a mano.';
COMMENT ON COLUMN campania.creado_en IS 'Momento del alta en la base.';

CREATE TABLE hospital (
    id               bigint        GENERATED ALWAYS AS IDENTITY,
    nombre           varchar(120)  NOT NULL,
    departamento_id  integer       NOT NULL,
    telefono         varchar(20),
    activo           boolean       NOT NULL DEFAULT true,
    CONSTRAINT pk_hospital PRIMARY KEY (id),
    CONSTRAINT uq_hospital_nombre UNIQUE (nombre),
    CONSTRAINT ck_hospital_nombre CHECK (btrim(nombre) <> ''),
    CONSTRAINT fk_hospital_departamento FOREIGN KEY (departamento_id)
        REFERENCES departamento (id) ON UPDATE RESTRICT ON DELETE RESTRICT
);
CREATE INDEX ix_hospital_departamento ON hospital (departamento_id);

COMMENT ON TABLE hospital IS 'Catálogo de hospitales de demostración que emiten solicitudes.';
COMMENT ON COLUMN hospital.id IS 'Identificador estable del hospital.';
COMMENT ON COLUMN hospital.nombre IS 'Nombre ficticio del hospital, único.';
COMMENT ON COLUMN hospital.departamento_id IS 'Departamento del hospital; referencia para ordenar candidatos.';
COMMENT ON COLUMN hospital.telefono IS 'Teléfono ficticio, opcional.';
COMMENT ON COLUMN hospital.activo IS 'Falso si el hospital ya no recibe solicitudes nuevas; conserva su historial.';

-- ---------------------------------------------------------------------------
-- Donaciones
-- ---------------------------------------------------------------------------
CREATE TABLE donacion (
    id              bigint        GENERATED ALWAYS AS IDENTITY,
    donante_id      bigint        NOT NULL,
    campania_id     bigint,
    fecha_donacion  date          NOT NULL,
    observaciones   varchar(300),
    registrado_en   timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT pk_donacion PRIMARY KEY (id),
    CONSTRAINT fk_donacion_donante FOREIGN KEY (donante_id)
        REFERENCES donante (id) ON UPDATE RESTRICT ON DELETE RESTRICT,
    CONSTRAINT fk_donacion_campania FOREIGN KEY (campania_id)
        REFERENCES campania (id) ON UPDATE RESTRICT ON DELETE RESTRICT
);
CREATE INDEX ix_donacion_donante_fecha ON donacion (donante_id, fecha_donacion DESC);
CREATE INDEX ix_donacion_campania ON donacion (campania_id);

COMMENT ON TABLE donacion IS 'Donación de un donante en una fecha, con campaña opcional. Produce al menos una unidad.';
COMMENT ON COLUMN donacion.id IS 'Identificador estable de la donación; se imprime en la constancia.';
COMMENT ON COLUMN donacion.donante_id IS 'Donante que realizó la donación; obligatorio.';
COMMENT ON COLUMN donacion.campania_id IS 'Campaña en la que se registró la donación; vacía si fue fuera de campaña.';
COMMENT ON COLUMN donacion.fecha_donacion IS 'Fecha efectiva de la donación; base de la aptitud y del vencimiento.';
COMMENT ON COLUMN donacion.observaciones IS 'Nota breve del operador, sin datos clínicos reales.';
COMMENT ON COLUMN donacion.registrado_en IS 'Momento en que se guardó la donación.';

-- ---------------------------------------------------------------------------
-- Solicitudes hospitalarias
-- ---------------------------------------------------------------------------
CREATE TABLE solicitud (
    id                bigint        GENERATED ALWAYS AS IDENTITY,
    hospital_id       bigint        NOT NULL,
    componente        varchar(16)   NOT NULL,
    grupo_abo         varchar(2)    NOT NULL,
    factor_rh         varchar(8)    NOT NULL,
    prioridad         varchar(8)    NOT NULL DEFAULT 'NORMAL',
    fecha_solicitud   date          NOT NULL,
    cantidad          integer       NOT NULL,
    observaciones     varchar(300),
    registrado_en     timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT pk_solicitud PRIMARY KEY (id),
    -- Permite que la unidad asignada referencie (id, componente) y herede el mismo componente.
    CONSTRAINT uq_solicitud_id_componente UNIQUE (id, componente),
    CONSTRAINT ck_solicitud_componente CHECK (componente IN ('GLOBULOS_ROJOS', 'PLASMA', 'PLAQUETAS')),
    CONSTRAINT ck_solicitud_grupo_abo CHECK (grupo_abo IN ('O', 'A', 'B', 'AB')),
    CONSTRAINT ck_solicitud_factor_rh CHECK (factor_rh IN ('POSITIVO', 'NEGATIVO')),
    -- SUPUESTO: dos niveles de prioridad, como en la maqueta.
    CONSTRAINT ck_solicitud_prioridad CHECK (prioridad IN ('NORMAL', 'URGENTE')),
    CONSTRAINT ck_solicitud_cantidad CHECK (cantidad > 0),
    CONSTRAINT fk_solicitud_hospital FOREIGN KEY (hospital_id)
        REFERENCES hospital (id) ON UPDATE RESTRICT ON DELETE RESTRICT
);
CREATE INDEX ix_solicitud_hospital ON solicitud (hospital_id);
CREATE INDEX ix_solicitud_fecha ON solicitud (fecha_solicitud);

COMMENT ON TABLE solicitud IS
    'Solicitud de un hospital por componente y grupo receptor. Saldo y estado se derivan de las unidades asignadas (vista v_solicitud_saldo).';
COMMENT ON COLUMN solicitud.id IS 'Identificador estable de la solicitud.';
COMMENT ON COLUMN solicitud.hospital_id IS 'Hospital que emite la solicitud.';
COMMENT ON COLUMN solicitud.componente IS 'Componente pedido: GLOBULOS_ROJOS, PLASMA o PLAQUETAS.';
COMMENT ON COLUMN solicitud.grupo_abo IS 'Grupo ABO del receptor.';
COMMENT ON COLUMN solicitud.factor_rh IS 'Factor Rh del receptor: POSITIVO o NEGATIVO.';
COMMENT ON COLUMN solicitud.prioridad IS 'NORMAL o URGENTE; las urgentes habilitan la consulta de candidatos.';
COMMENT ON COLUMN solicitud.fecha_solicitud IS 'Fecha en que el hospital emitió la solicitud.';
COMMENT ON COLUMN solicitud.cantidad IS 'Unidades pedidas; entero positivo. Saldo = cantidad − unidades asignadas.';
COMMENT ON COLUMN solicitud.observaciones IS 'Nota breve del operador.';
COMMENT ON COLUMN solicitud.registrado_en IS 'Momento en que se guardó la solicitud.';

-- ---------------------------------------------------------------------------
-- Unidades sanguíneas y su destino
-- ---------------------------------------------------------------------------
CREATE TABLE unidad_sanguinea (
    id                 bigint        GENERATED ALWAYS AS IDENTITY,
    donacion_id        bigint        NOT NULL,
    componente         varchar(16)   NOT NULL,
    grupo_abo          varchar(2)    NOT NULL,
    factor_rh          varchar(8)    NOT NULL,
    fecha_vencimiento  date          NOT NULL,
    destino            varchar(10)   NOT NULL DEFAULT 'DISPONIBLE',
    solicitud_id       bigint,
    fecha_asignacion   timestamptz,
    fecha_descarte     timestamptz,
    motivo_descarte    varchar(200),
    CONSTRAINT pk_unidad_sanguinea PRIMARY KEY (id),
    -- Decisión aprobada: una donación produce como máximo una unidad de cada componente.
    CONSTRAINT uq_unidad_donacion_componente UNIQUE (donacion_id, componente),
    CONSTRAINT ck_unidad_componente CHECK (componente IN ('GLOBULOS_ROJOS', 'PLASMA', 'PLAQUETAS')),
    CONSTRAINT ck_unidad_grupo_abo CHECK (grupo_abo IN ('O', 'A', 'B', 'AB')),
    CONSTRAINT ck_unidad_factor_rh CHECK (factor_rh IN ('POSITIVO', 'NEGATIVO')),
    CONSTRAINT ck_unidad_destino CHECK (destino IN ('DISPONIBLE', 'ASIGNADA', 'DESCARTADA')),
    -- Un solo destino a la vez: asignación con solicitud y fecha juntas; descarte con fecha y motivo.
    CONSTRAINT ck_unidad_destino_coherente CHECK (
        (destino = 'DISPONIBLE'
            AND solicitud_id IS NULL AND fecha_asignacion IS NULL
            AND fecha_descarte IS NULL AND motivo_descarte IS NULL)
        OR (destino = 'ASIGNADA'
            AND solicitud_id IS NOT NULL AND fecha_asignacion IS NOT NULL
            AND fecha_descarte IS NULL AND motivo_descarte IS NULL)
        OR (destino = 'DESCARTADA'
            AND solicitud_id IS NULL AND fecha_asignacion IS NULL
            AND fecha_descarte IS NOT NULL AND btrim(coalesce(motivo_descarte, '')) <> '')
    ),
    CONSTRAINT fk_unidad_donacion FOREIGN KEY (donacion_id)
        REFERENCES donacion (id) ON UPDATE RESTRICT ON DELETE RESTRICT,
    -- La unidad solo puede asignarse a una solicitud del mismo componente.
    CONSTRAINT fk_unidad_solicitud FOREIGN KEY (solicitud_id, componente)
        REFERENCES solicitud (id, componente) ON UPDATE RESTRICT ON DELETE RESTRICT
);
CREATE INDEX ix_unidad_stock ON unidad_sanguinea (componente, grupo_abo, factor_rh, fecha_vencimiento, id)
    WHERE destino = 'DISPONIBLE';
CREATE INDEX ix_unidad_vencimiento ON unidad_sanguinea (fecha_vencimiento, id);
CREATE INDEX ix_unidad_solicitud ON unidad_sanguinea (solicitud_id) WHERE solicitud_id IS NOT NULL;

COMMENT ON TABLE unidad_sanguinea IS
    'Unidad producida por una donación. Su destino es DISPONIBLE, ASIGNADA o DESCARTADA; los dos últimos son terminales.';
COMMENT ON COLUMN unidad_sanguinea.id IS 'Identificador único de la unidad; desempata el orden por vencimiento.';
COMMENT ON COLUMN unidad_sanguinea.donacion_id IS 'Donación de origen; obligatoria.';
COMMENT ON COLUMN unidad_sanguinea.componente IS 'GLOBULOS_ROJOS, PLASMA o PLAQUETAS.';
COMMENT ON COLUMN unidad_sanguinea.grupo_abo IS 'Grupo ABO copiado del donante al registrar la unidad.';
COMMENT ON COLUMN unidad_sanguinea.factor_rh IS 'Factor Rh copiado del donante al registrar la unidad.';
COMMENT ON COLUMN unidad_sanguinea.fecha_vencimiento IS
    'Fecha límite de la unidad según la regla de simulación del componente, guardada al registrar.';
COMMENT ON COLUMN unidad_sanguinea.destino IS
    'DISPONIBLE, ASIGNADA o DESCARTADA. Una unidad vencida sigue DISPONIBLE en la tabla pero sale del stock elegible.';
COMMENT ON COLUMN unidad_sanguinea.solicitud_id IS 'Solicitud que recibió la unidad; presente solo si está ASIGNADA.';
COMMENT ON COLUMN unidad_sanguinea.fecha_asignacion IS 'Momento de la asignación confirmada; presente solo si está ASIGNADA.';
COMMENT ON COLUMN unidad_sanguinea.fecha_descarte IS 'Momento del descarte; presente solo si está DESCARTADA.';
COMMENT ON COLUMN unidad_sanguinea.motivo_descarte IS 'Motivo obligatorio del descarte.';

-- ---------------------------------------------------------------------------
-- Reglas que una CHECK no puede expresar (última barrera; la aplicación valida antes)
-- ---------------------------------------------------------------------------

-- Destinos terminales: una unidad ASIGNADA o DESCARTADA ya no cambia de destino ni de datos.
-- Los datos de origen (donación, componente, grupo, vencimiento) tampoco cambian tras el registro.
CREATE FUNCTION fn_unidad_proteger_destino() RETURNS trigger
LANGUAGE plpgsql
SET search_path = banco_sangre, pg_catalog
AS $$
BEGIN
    IF NEW.donacion_id <> OLD.donacion_id
       OR NEW.componente <> OLD.componente
       OR NEW.grupo_abo <> OLD.grupo_abo
       OR NEW.factor_rh <> OLD.factor_rh
       OR NEW.fecha_vencimiento <> OLD.fecha_vencimiento THEN
        RAISE EXCEPTION 'La unidad % no admite cambios en su origen, componente, grupo ni vencimiento.', OLD.id
            USING ERRCODE = 'check_violation';
    END IF;
    IF OLD.destino <> 'DISPONIBLE' AND ROW(NEW.*) IS DISTINCT FROM ROW(OLD.*) THEN
        RAISE EXCEPTION 'La unidad % ya tiene destino terminal %.', OLD.id, OLD.destino
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;
COMMENT ON FUNCTION fn_unidad_proteger_destino() IS
    'Impide cambiar el destino o los datos de una unidad ya asignada o descartada, y los datos de origen de cualquier unidad.';

CREATE TRIGGER tg_unidad_proteger_destino
    BEFORE UPDATE ON unidad_sanguinea
    FOR EACH ROW EXECUTE FUNCTION fn_unidad_proteger_destino();

-- Sin sobreasignación: bloquea la solicitud y comprueba que las asignadas no superan la cantidad.
-- Bloquear la fila de la solicitud serializa dos asignaciones simultáneas al último cupo (S4).
CREATE FUNCTION fn_unidad_controlar_saldo() RETURNS trigger
LANGUAGE plpgsql
SET search_path = banco_sangre, pg_catalog
AS $$
DECLARE
    v_cantidad  integer;
    v_asignadas integer;
BEGIN
    IF NEW.destino = 'ASIGNADA' AND OLD.destino = 'DISPONIBLE' THEN
        SELECT s.cantidad INTO v_cantidad
        FROM solicitud AS s
        WHERE s.id = NEW.solicitud_id
        FOR UPDATE;

        SELECT count(*) INTO v_asignadas
        FROM unidad_sanguinea AS u
        WHERE u.solicitud_id = NEW.solicitud_id AND u.destino = 'ASIGNADA';

        IF v_asignadas > v_cantidad THEN
            RAISE EXCEPTION 'La solicitud % recibiría % unidades y solo pidió %.',
                NEW.solicitud_id, v_asignadas, v_cantidad
                USING ERRCODE = 'check_violation';
        END IF;
    END IF;
    RETURN NULL;
END;
$$;
COMMENT ON FUNCTION fn_unidad_controlar_saldo() IS
    'Rechaza una asignación que dejaría la solicitud con más unidades de las pedidas.';

CREATE TRIGGER tg_unidad_controlar_saldo
    AFTER UPDATE OF destino ON unidad_sanguinea
    FOR EACH ROW EXECUTE FUNCTION fn_unidad_controlar_saldo();

-- Una donación debe tener al menos una unidad al confirmar la transacción.
-- Se comprueba al COMMIT (diferida), porque la donación se inserta antes que sus unidades.
CREATE FUNCTION fn_donacion_exigir_unidades() RETURNS trigger
LANGUAGE plpgsql
SET search_path = banco_sangre, pg_catalog
AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM donacion AS d WHERE d.id = NEW.id)
       AND NOT EXISTS (SELECT 1 FROM unidad_sanguinea AS u WHERE u.donacion_id = NEW.id) THEN
        RAISE EXCEPTION 'La donación % no tiene unidades.', NEW.id
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END;
$$;
COMMENT ON FUNCTION fn_donacion_exigir_unidades() IS
    'Al confirmar, rechaza una donación guardada sin ninguna unidad sanguínea.';

CREATE CONSTRAINT TRIGGER tg_donacion_exigir_unidades
    AFTER INSERT ON donacion
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION fn_donacion_exigir_unidades();

-- ---------------------------------------------------------------------------
-- Vistas de consulta
-- ---------------------------------------------------------------------------
CREATE VIEW v_solicitud_saldo
WITH (security_invoker = true) AS
SELECT s.id AS solicitud_id,
       s.hospital_id,
       s.componente,
       s.grupo_abo,
       s.factor_rh,
       s.prioridad,
       s.fecha_solicitud,
       s.cantidad,
       count(u.id)::integer AS asignadas,
       (s.cantidad - count(u.id))::integer AS saldo,
       CASE
           WHEN count(u.id) = 0 THEN 'PENDIENTE'
           WHEN count(u.id) < s.cantidad THEN 'PARCIAL'
           ELSE 'COMPLETA'
       END AS estado
FROM solicitud AS s
LEFT JOIN unidad_sanguinea AS u
       ON u.solicitud_id = s.id AND u.destino = 'ASIGNADA'
GROUP BY s.id;
COMMENT ON VIEW v_solicitud_saldo IS 'Saldo y estado derivados de cada solicitud a partir de sus unidades asignadas.';
COMMENT ON COLUMN v_solicitud_saldo.solicitud_id IS 'Identificador de la solicitud.';
COMMENT ON COLUMN v_solicitud_saldo.hospital_id IS 'Hospital que emitió la solicitud.';
COMMENT ON COLUMN v_solicitud_saldo.componente IS 'Componente pedido.';
COMMENT ON COLUMN v_solicitud_saldo.grupo_abo IS 'Grupo ABO del receptor.';
COMMENT ON COLUMN v_solicitud_saldo.factor_rh IS 'Factor Rh del receptor.';
COMMENT ON COLUMN v_solicitud_saldo.prioridad IS 'NORMAL o URGENTE.';
COMMENT ON COLUMN v_solicitud_saldo.fecha_solicitud IS 'Fecha de emisión de la solicitud.';
COMMENT ON COLUMN v_solicitud_saldo.cantidad IS 'Unidades pedidas.';
COMMENT ON COLUMN v_solicitud_saldo.asignadas IS 'Unidades confirmadas para la solicitud.';
COMMENT ON COLUMN v_solicitud_saldo.saldo IS 'Cantidad pedida menos unidades confirmadas.';
COMMENT ON COLUMN v_solicitud_saldo.estado IS 'PENDIENTE, PARCIAL o COMPLETA según el saldo.';

CREATE VIEW v_donante_ultima_donacion
WITH (security_invoker = true) AS
SELECT d.id AS donante_id,
       max(n.fecha_donacion) AS ultima_donacion,
       count(n.id)::integer AS total_donaciones
FROM donante AS d
LEFT JOIN donacion AS n ON n.donante_id = d.id
GROUP BY d.id;
COMMENT ON VIEW v_donante_ultima_donacion IS 'Última donación y total de donaciones de cada donante, derivados del historial.';
COMMENT ON COLUMN v_donante_ultima_donacion.donante_id IS 'Identificador del donante.';
COMMENT ON COLUMN v_donante_ultima_donacion.ultima_donacion IS 'Fecha de la donación más reciente; vacía si nunca donó.';
COMMENT ON COLUMN v_donante_ultima_donacion.total_donaciones IS 'Número de donaciones registradas.';

COMMIT;
