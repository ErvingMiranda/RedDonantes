# Entrega A · Base de datos y persistencia (primera versión)

Entrega A en `feature/base-datos`, con PR hacia `develop`. Los archivos siguen la estructura del repositorio (`sql/`, `src/main/...`, `src/test/...`).

Todos los datos son ficticios y las reglas son simulaciones académicas.

## Archivos

| Archivo | Qué hace |
|---|---|
| `sql/migraciones/V001__esquema_inicial.sql` | Esquema `banco_sangre`: 7 tablas, UNIQUE, CHECK, FK, destinos terminales, triggers de última barrera, 2 vistas y `COMMENT ON` en todo. |
| `sql/migraciones/V002__roles_y_permisos.sql` | Rol de grupo `reddonantes_app` (sin DDL, sin DELETE, UPDATE por columnas) y revocación a `PUBLIC`, `anon`, `authenticated` y `service_role`. |
| `sql/migraciones/V003__catalogo_departamentos.sql` | Los 15 departamentos y 2 regiones autónomas. |
| `sql/migraciones/V004__saldo_y_coordenadas.sql` | Corrección pedida en la revisión del PR #1: el saldo se controla también en INSERT y al bajar `solicitud.cantidad`, y una campaña lleva ambas coordenadas o ninguna. El control de saldo pasa a BEFORE para bloquear la solicitud antes que la FK y evitar interbloqueos. |
| `sql/semillas/S001__datos_demostracion.sql` | 13 donantes, 4 hospitales, 3 campañas, 12 donaciones, 22 unidades y 4 solicitudes, con fechas relativas al día de carga. |
| `sql/admin/crear_cuenta_app.sql` | Crea una cuenta LOGIN por integrante (`rd_victor`, …) dentro de `reddonantes_app`, con `search_path` y tiempos de espera. La contraseña se pasa por variable y no se guarda. |
| `sql/pruebas/P001__restricciones_y_permisos.sql` | 23 casos que deben fallar con un código concreto, más un caso válido. Se ejecuta con la cuenta de aplicación y todo se revierte. |
| `sql/pruebas/P002__saldo_y_coordenadas.sql` | Pruebas de V004: rechazos (por SQLSTATE y fragmento del mensaje) y también los casos válidos de asignación, cantidad y coordenadas. Todo se revierte. |
| `sql/diccionario/diccionario_datos.sql` | Versión completa de la consulta del diccionario: tablas, vistas, columnas, tipo, nulos, predeterminado, identidad, restricciones, índices y descripción faltante. |
| `docs/datos/diccionario.csv` | El diccionario generado en la prueba local (86 filas, 0 descripciones faltantes). |
| `pom.xml` y `src/main/java/module-info.java` | Hibernate 6.6.59 (Jakarta Persistence 3.1), driver PostgreSQL 42.7.15 y surefire 3.6.1; `requires` de JPA y Hibernate y `opens` del paquete `model`. |
| `src/main/resources/META-INF/persistence.xml` | Unidad `RedDonantesPU`, `hbm2ddl.auto=validate` (sin `schema-generation.database.action`, que la anularía), esquema por defecto, sin credenciales. |
| `src/main/java/ni/edu/uam/reddonantes/dao/JPAUtil.java` | Lee `BD_URL`, `BD_USER` y `BD_PASSWORD` del entorno y exige `sslmode=verify-full` y un `sslrootcert` que exista. |
| `src/main/java/ni/edu/uam/reddonantes/model/Departamento.java` | Entidad de solo lectura del catálogo (`@Immutable`, sin setters). |
| `src/test/java/ni/edu/uam/reddonantes/dao/ConexionSupabaseIT.java` | Prueba de integración: conecta con `JPAUtil`, exige una cuenta `rd_*` y lee los 17 departamentos. Se omite sin `BD_URL` y no corre en `clean verify`; se lanza con `-Dtest=ConexionSupabaseIT`. |
| `src/test/java/ni/edu/uam/reddonantes/dao/JPAUtilTest.java` | Pruebas unitarias de las reglas de `BD_URL`. |
| `docs/PRUEBAS.md` y `docs/evidencias/` | Registro de las pruebas (A-P001, A-TLS, A-P002, A-V004-local, A-S4 y A-PERMISOS) y sus salidas, sin secretos. |

## Orden de ejecución en Supabase

1. Con el rol de migración (`postgres`), en el SQL Editor o con psql: V001 a V005 en orden. V005 añade las versiones de edición de campañas y hospitales y protege la unicidad del nombre de hospital sin distinguir mayúsculas. Si ya existen nombres equivalentes, la migración se revierte sin modificar las filas.
2. Solo en la base de demostración: `S001__datos_demostracion.sql`.
3. Una cuenta por integrante con `crear_cuenta_app.sql`. Con el Session pooler el usuario queda como `rd_victor.<referencia_del_proyecto>`.
4. Ejecutar `P001` y `P002` con una cuenta `rd_*` y guardar la salida en `docs/evidencias/`.
5. Comprobar en *Integrations → Data API* que la Data API está desactivada o que `banco_sangre` **no** aparece en *Exposed schemas*.

Si el panel de Supabase se cae con un error de `removeChild`, es el traductor de Chrome: hay que desactivarlo en `supabase.com` antes de ejecutar migraciones desde el SQL Editor.

Ejemplo de variables (valores ficticios):

```
BD_URL=jdbc:postgresql://aws-0-<region>.pooler.supabase.com:5432/postgres?sslmode=verify-full&sslrootcert=C:/Users/<usuario>/.reddonantes/prod-ca-2021.crt
BD_USER=rd_victor.<referencia_del_proyecto>
BD_PASSWORD=<se escribe en IntelliJ, nunca en el repositorio>
```

El certificado raíz se descarga del panel de Supabase (*Database → SSL Configuration*). En la run configuration de IntelliJ, `sslrootcert` se escribe con `=` y sin barra invertida (`sslrootcert=C:/...`). `JPAUtil` rechaza la URL si falta `sslrootcert` o si el archivo no existe.

## Qué se verificó y qué no

Probado en PostgreSQL 16 local, con roles `anon`, `authenticated` y `service_role` simulados:

- V001 a V003 y la semilla se aplican sin errores sobre una base limpia, y V002 se puede repetir.
- Las 23 pruebas de `P001` pasan con una cuenta de aplicación.
- S4 con dos sesiones reales (diseño de V001): la segunda asignación al último cupo esperó unos 2 segundos el bloqueo de la solicitud y fue rechazada. La solicitud quedó con saldo 0.
- `anon` recibe *permission denied* sobre el esquema.
- El diccionario no marca descripciones faltantes.

Probado en un PostgreSQL 18.4 local desechable (A-V004-local): sin V004 se reproducen los tres huecos (INSERT directo como ASIGNADA, saldo −1 al bajar la cantidad, una sola coordenada) y un interbloqueo entre dos asignaciones a la misma solicitud. Con V004, P001 y P002 pasan, no hay interbloqueo y tres carreras con COMMIT real entre dos sesiones terminan rechazadas sin saldos negativos.

Probado en Supabase (PostgreSQL 17.12, Session pooler) el 29 nov 2026 con la cuenta `rd_victor`; el detalle está en `docs/PRUEBAS.md`:

- `P001`: los 23 casos fallan con su SQLSTATE y el caso válido se acepta, antes y después de V004 (A-P001).
- TLS con `verify-full`: conecta con el host correcto y la CA de Supabase, y rechaza la IP, un host falso y una CA ajena, con psql y con JDBC (A-TLS).
- Hibernate valida `departamento` y lee los 17 departamentos (`ConexionSupabaseIT`). La validación solo funciona desde que se quitó `schema-generation.database.action=none` de `persistence.xml`: con una columna inexistente, la fábrica ahora falla al arrancar.
- V004 aplicada desde el SQL Editor con `postgres`; los cuerpos de las funciones en el servidor coinciden por MD5 con el archivo. `P002` pasa 22/22 (A-P002).
- S4: dos asignaciones a la misma solicitud esperan en fila y no hay interbloqueo; todas las sesiones terminan con ROLLBACK (A-S4).
- `anon`, `authenticated`, `service_role` y `public` no tienen ningún privilegio en el esquema, sus tablas, vistas o secuencias, y la Data API del proyecto está desactivada (A-PERMISOS).

**No verificado todavía:** el ensayo TLS desde un segundo equipo. En Supabase, el rechazo de S4 tras un COMMIT real no se prueba para no dejar asignaciones permanentes; está probado en local. La validación de Hibernate del resto de tablas llega con las entidades de C1, C2, E y F2.

## Avisos para quien escriba las entidades

- **UPDATE por columnas.** La cuenta de aplicación no puede modificar `donacion.donante_id`, `donacion.fecha_donacion` ni los datos de origen de la unidad (donación, componente, grupo y vencimiento). Por defecto Hibernate actualiza todas las columnas, así que hay que marcar esas columnas con `@Column(updatable = false)` o usar `@DynamicUpdate`. Si no, la actualización falla con *permission denied*.
- **Identificadores.** Los IDs son `GENERATED ALWAYS AS IDENTITY`, así que se mapean con `@GeneratedValue(strategy = GenerationType.IDENTITY)`. `departamento.id` es `integer` (`Integer` en Java) y el resto de IDs son `bigint` (`Long`); con el tipo cambiado, la validación de Hibernate falla.
- **Departamento.** Ya existe como entidad de solo lectura; las demás entidades la referencian con `@ManyToOne` sobre `departamento_id`.
- **Registro.** `persistence.xml` usa `exclude-unlisted-classes`: cada entidad nueva se añade con su `<class>`, o Hibernate no la ve.
- **Tipos.** Los valores de dominio son texto (`'GLOBULOS_ROJOS'`, `'POSITIVO'`, `'URGENTE'`…) y se mapean a enums de Java con `@Enumerated(EnumType.STRING)`. Los textos con tildes se ponen en la UI. `latitud` y `longitud` se mapean a `BigDecimal(9,6)`.
- **Saldo de la solicitud.** No se guarda. Se lee de `v_solicitud_saldo` o se calcula con `@Formula`. Desde V004 la BD rechaza con `23514` cualquier asignación, por INSERT o UPDATE, que supere la cantidad, y bajar `cantidad` por debajo de las unidades ya asignadas.
- **Coordenadas de campaña.** Ambas o ninguna (`ck_campania_coordenadas`); la UI no debe guardar solo una.
- **Validación del esquema.** No añadir `jakarta.persistence.schema-generation.database.action` a `persistence.xml`: tiene prioridad sobre `hbm2ddl.auto` y con `none` la validación deja de ejecutarse sin avisar.
- **Módulos.** `module-info.java` ya tiene `requires jakarta.persistence`, `org.hibernate.orm.core` y `java.sql`, y `opens ni.edu.uam.reddonantes.model to org.hibernate.orm.core`. Un `opens` de un paquete sin clases compila, pero la JVM no arranca, así que no se abren paquetes vacíos.
- **Errores esperables.** Un rechazo por regla llega como SQLSTATE `23514`, duplicado `23505`, FK `23503`, permiso `42501` y bloqueo agotado `55P03`. El servicio puede traducirlos a mensajes para el operador.

## Supuestos (marcados `SUPUESTO` en el SQL)

1. **Reglas de la propuesta sin validar:** 3 meses para hombres y 4 para mujeres, edad 18–65, glóbulos rojos 42 días, plasma 365 y plaquetas 5. Por eso el donante tiene `sexo` y `fecha_nacimiento`. La BD **no** aplica la aptitud ni la caducidad: las calcula el servicio y la BD guarda `fecha_vencimiento`. Así, cambiar una regla no exige migración.
2. **Una unidad por componente en cada donación** (`UNIQUE (donacion_id, componente)`).
3. **Destinos terminales estrictos:** una unidad asignada o descartada no puede volver a disponible, ni siquiera para corregir un error.
4. **Prioridad** de solicitud: solo `NORMAL` y `URGENTE`, como en la maqueta.
5. **Estados de campaña:** `PLANIFICADA`, `EN_CURSO`, `FINALIZADA` y `CANCELADA`.
6. **Departamento como catálogo** (FK), no texto libre. El nombre que devuelva Open-Meteo se empareja con el catálogo en D.
7. **Compatibilidad ABO/Rh** sin restricción en la BD (falta la matriz). La BD solo exige que el componente coincida con el de la solicitud.
8. **Tiempos de espera** de las cuentas: `lock_timeout` 5 s, `statement_timeout` 30 s y 5 conexiones por cuenta.
9. **Pool HikariCP** con 3 conexiones por aplicación abierta; si las 3 están ocupadas, la siguiente operación espera hasta 10 s. Sustituyó al pool interno de Hibernate, que fallaba en el acto con la cuarta operación simultánea.
10. **Sin RLS** en `banco_sangre`, porque no se expone por la Data API y solo entran las cuentas `rd_*`.
11. **Nivel de aislamiento READ COMMITTED** (el predeterminado). Los bloqueos de V004 que serializan las asignaciones dependen de él; con REPEATABLE READ habría que revisarlos.

## Decisiones cerradas (Víctor aprobó, 29 nov 2026)

1. Una unidad asignada o descartada **no** se corrige: el destino es terminal. Si en el futuro se necesita, se añade un estado `ANULADA` con historial.
2. Una donación da como máximo una unidad de cada componente.
3. La fecha de la donación **no** se obliga a caer dentro de las fechas de la campaña. Si se quiere, el servicio de E puede avisar.
4. Las solicitudes **no** se cancelan: solo pueden estar pendientes, parciales o completas.
5. Hay una cuenta LOGIN por integrante (`rd_victor`, `rd_erving`, `rd_andre`, `rd_moises`), todas dentro de `reddonantes_app`.

Las reglas de aptitud y caducidad siguen pendientes de validar con el docente, pero no afectan al esquema.
