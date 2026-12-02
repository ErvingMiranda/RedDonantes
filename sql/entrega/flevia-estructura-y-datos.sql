-- Flevia (RedDonantes) · Estructura de la base de datos y datos de demostración
-- Archivo de entrega: reúne, en el orden de aplicación, las migraciones V001–V005 y la semilla S001.
-- Las fuentes versionadas siguen en sql/migraciones y sql/semillas; este archivo se regenera a partir de ellas.
-- Ejecutar con un rol con permisos de creación (en Supabase, postgres) sobre una base sin el esquema banco_sangre:
--   psql "$BD_URL_MIGRACION" -v ON_ERROR_STOP=1 -f sql/entrega/flevia-estructura-y-datos.sql
-- No crea cuentas con contraseña: para eso existe sql/admin/crear_cuenta_app.sql.
-- TODOS LOS DATOS SON FICTICIOS. Las reglas de aptitud, compatibilidad y caducidad son simuladas.


-- ==========================================================================
-- sql/migraciones/V001__esquema_inicial.sql
-- ==========================================================================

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


-- ==========================================================================
-- sql/migraciones/V002__roles_y_permisos.sql
-- ==========================================================================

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


-- ==========================================================================
-- sql/migraciones/V003__catalogo_departamentos.sql
-- ==========================================================================

-- RedDonantes · Entrega A · V003 · Catálogo de departamentos de Nicaragua
-- Datos de referencia necesarios en cualquier entorno (no son datos de demostración).

BEGIN;

INSERT INTO banco_sangre.departamento (nombre) VALUES
    ('Boaco'),
    ('Carazo'),
    ('Chinandega'),
    ('Chontales'),
    ('Estelí'),
    ('Granada'),
    ('Jinotega'),
    ('León'),
    ('Madriz'),
    ('Managua'),
    ('Masaya'),
    ('Matagalpa'),
    ('Nueva Segovia'),
    ('Río San Juan'),
    ('Rivas'),
    ('Costa Caribe Norte'),
    ('Costa Caribe Sur');

COMMIT;


-- ==========================================================================
-- sql/migraciones/V004__saldo_y_coordenadas.sql
-- ==========================================================================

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


-- ==========================================================================
-- sql/migraciones/V005__ediciones_y_nombre_hospital.sql
-- ==========================================================================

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


-- ==========================================================================
-- sql/semillas/S001__datos_demostracion.sql
-- ==========================================================================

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

