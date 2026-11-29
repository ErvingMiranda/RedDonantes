# Registro de pruebas

Comprobaciones manuales y ejecuciones contra la base real. Cada caso enlaza su evidencia en `docs/evidencias/`. Las evidencias no contienen contraseñas, host, IP ni referencia del proyecto.

## A-P001 · Restricciones y permisos de `banco_sangre`

| Campo | Valor |
|---|---|
| Objetivo | Comprobar que la base rechaza datos inválidos y que la cuenta de aplicación solo tiene los permisos mínimos. |
| Script | `sql/pruebas/P001__restricciones_y_permisos.sql` (commit `607e387`) |
| Datos | Esquema V001–V004 y semilla S001 cargados en Supabase (13 donantes). Todo corre en una transacción que se revierte al final. |
| Pasos | `psql -X -q -v ON_ERROR_STOP=1 -f sql/pruebas/P001__restricciones_y_permisos.sql` con la cuenta `rd_victor`, conectando con variables `PG*` y `sslmode=verify-full`. |
| Esperado | Los 23 casos fallan con su SQLSTATE (1 × `23505`, 13 × `23514`, 2 × `23503`, 7 × `42501`), el caso válido se acepta y psql termina con código 0 tras «Todas las pruebas pasaron». |
| Obtenido | 23/23 `OK` con el SQLSTATE esperado (1 × `23505`, 13 × `23514`, 2 × `23503`, 7 × `42501`), caso válido aceptado, código de salida 0 y transacción revertida. |
| Resultado | Pasa |
| Fecha | 2026-11-29 16:31 (UTC−6), repetida tras aplicar V004; la primera ejecución, a las 13:29 con V001–V003, también pasó. |
| Entorno | Supabase, PostgreSQL 17.12, Session pooler (puerto 5432), TLS 1.3 con `verify-full`; cliente psql 18.4 en Windows 11. |
| Autor | Víctor Alcocer |
| Evidencia | [`evidencias/A-P001.txt`](evidencias/A-P001.txt) |
| Observaciones | Las secuencias identity avanzan aunque la transacción se revierta: cada ejecución consume ids de `donacion` (por eso aparece «La donación 20»). No altera los datos. |

## A-TLS · Conexión con `sslmode=verify-full`

| Campo | Valor |
|---|---|
| Objetivo | Comprobar que la conexión valida el certificado de Supabase (cadena y nombre) y que se rechaza si el host no coincide o la CA no es la esperada. |
| Datos | Ninguno: solo se abre la conexión (`\conninfo` en psql y las 2 pruebas de `ConexionSupabaseIT` en JDBC). CA raíz `prod-ca-2021.crt` y una CA ficticia generada para el ensayo. |
| Pasos | psql con variables `PG*` en cada configuración de la tabla; JDBC con `.\mvnw.cmd test -Dtest=ConexionSupabaseIT` cambiando solo `BD_URL`. El host falso usa el dominio reservado `.invalid` y `hostaddr` apunta al servidor real, para que solo cambie el nombre verificado. |
| Esperado | Con `verify-full`, conecta solo con el host correcto y la CA de Supabase. Los controles con `require` conectan, lo que demuestra que los rechazos vienen de la verificación y no de la red. |
| Obtenido | Los 10 casos dan el resultado esperado (ver tabla). El servidor presenta `CN=*.pooler.supabase.com`, emitido por *Supabase Intermediate 2021 CA*, y la cadena verifica con la CA raíz (`Verify return code: 0`). |
| Resultado | Pasa |
| Fecha | 2026-11-29 13:40 (UTC−6), con el chequeo de `BD_URL` de `JPAUtil` que lee los parámetros y exige `sslrootcert` |
| Entorno | Supabase, PostgreSQL 17.12, Session pooler (puerto 5432), TLS 1.3 `TLS_AES_256_GCM_SHA384`; psql 18.4, pgjdbc 42.7.15 con Hibernate 6.6.59 y Java 21.0.10, OpenSSL 3.2.4, en Windows 11. |
| Autor | Víctor Alcocer |
| Evidencia | [`evidencias/A-TLS.txt`](evidencias/A-TLS.txt) |

| Caso | Cliente | Configuración | Esperado | Obtenido |
|---|---|---|---|---|
| T1 | psql | Host correcto, `verify-full`, CA de Supabase | Conecta | Conecta con TLS 1.3 |
| T2 | psql | IP del pooler en lugar del nombre, `verify-full` | Rechaza | `server certificate for "*.pooler.supabase.com" … does not match host name` |
| T3 | psql | `servidor-falso.invalid` con `hostaddr` real, `verify-full` | Rechaza | `… does not match host name "servidor-falso.invalid"` |
| T4 | psql | Host correcto, `verify-full`, CA ficticia | Rechaza | `SSL error: certificate verify failed` |
| T5 | psql | IP del pooler, `require` (control) | Conecta | Conecta con TLS 1.3 |
| T6 | psql | `servidor-falso.invalid` con `hostaddr` real, `require` (control) | Conecta | Conecta: sin `verify-full` la suplantación no se detecta |
| J1 | JDBC | `BD_URL` correcta | Conecta, 2 pruebas en verde | `Conectado como rd_victor`, 2/2 |
| J2 | JDBC | IP del pooler en `BD_URL`, `verify-full` | Rechaza | `The hostname … could not be verified by hostnameverifier PgjdbcHostnameVerifier` |
| J3 | JDBC | Host correcto, `verify-full`, CA ficticia | Rechaza | `PKIX path building failed` |
| J4 | JDBC | `BD_URL` con `sslmode=require` | Rechaza antes de conectar | `JPAUtil`: `BD_URL debe usar sslmode=verify-full…` |

Observaciones:

- El certificado es comodín (`*.pooler.supabase.com`): `verify-full` garantiza que el servidor es de Supabase, pero no distingue entre proyectos. Eso lo hacen el usuario `rd_victor.<referencia>` y la contraseña.
- T6 muestra por qué `JPAUtil` no acepta `require`: cifra, pero conectaría igual con un servidor suplantado.
- Las reglas de `BD_URL` (`sslmode` exacto, `sslrootcert` presente y existente, parámetros mal escritos como `sslrootcert\=`) tienen además pruebas unitarias en `JPAUtilTest`, que corren en `.\mvnw.cmd clean verify`.

## A-P002 · Saldo de solicitudes y coordenadas de campaña (V004)

| Campo | Valor |
|---|---|
| Objetivo | Comprobar las correcciones de V004 pedidas en la revisión del PR #1: el saldo de una solicitud no puede quedar negativo ni por INSERT ni por bajar la cantidad, y una campaña lleva ambas coordenadas dentro de rango o ninguna. |
| Script | `sql/pruebas/P002__saldo_y_coordenadas.sql` (commit `e63d4e8`) |
| Datos | Esquema V001–V004 y semilla S001 en Supabase: solicitud A (3 glóbulos rojos, 1 asignada), B (1 glóbulo rojo) y C (2 plasma). Una donación de prueba recibe las unidades insertadas. Todo se revierte al final. |
| Pasos | `psql -X -q -v ON_ERROR_STOP=1 -f sql/pruebas/P002__saldo_y_coordenadas.sql` con la cuenta `rd_victor`. Cada caso de error se comprueba por SQLSTATE y por un fragmento del mensaje, para distinguir la regla que lo produce. |
| Esperado | 2 precondiciones y 20 casos `OK`: 9 rechazos (8 × `23514` por saldo, cantidad o coordenadas y 1 × `23503` por componente distinto) y 11 aceptaciones o comprobaciones de saldo (asignar hasta completar, INSERT con saldo, bajar la cantidad hasta las asignadas, subirla, campañas con ambas coordenadas o ninguna). |
| Obtenido | 22/22 `OK`, código de salida 0 y transacción revertida. |
| Resultado | Pasa |
| Fecha | 2026-11-29 16:31 (UTC−6) |
| Entorno | Supabase, PostgreSQL 17.12, Session pooler (puerto 5432), TLS 1.3 con `verify-full`; cliente psql 18.4 en Windows 11. |
| Autor | Víctor Alcocer |
| Evidencia | [`evidencias/A-P002.txt`](evidencias/A-P002.txt) |
| Observaciones | Sin V004, P002 falla en «INSERT de una unidad ya ASIGNADA en B completa» (ver A-V004-local). V004 se aplicó en Supabase con el rol `postgres` desde el SQL Editor; los cuerpos de las dos funciones en el servidor coinciden por MD5 con los del archivo. |

## A-V004-local · Ensayo de V004 en un PostgreSQL desechable

| Campo | Valor |
|---|---|
| Objetivo | Demostrar los huecos antes de V004 y su corrección después, incluida la concurrencia con COMMIT real, que en Supabase no se puede hacer sin dejar datos permanentes. |
| Datos | Clúster creado con `initdb` en una carpeta temporal (PostgreSQL 18.4, solo `localhost`), con V001–V003, S001, los roles `anon`, `authenticated` y `service_role` simulados y la cuenta `rd_prueba` de `crear_cuenta_app.sql`. |
| Pasos | Sin V004: P001, P002, sondas de cantidad y coordenadas, y dos sesiones con el orden de bloqueos de la FK. Se aplica V004 y se repite todo, más tres carreras con COMMIT entre dos sesiones. |
| Esperado | Sin V004: P002 falla, una solicitud queda con saldo −1, se acepta una sola coordenada y hay interbloqueo. Con V004: P001 23/23, P002 22/22, sin interbloqueo, y en las carreras la segunda sesión espera y se rechaza. |
| Obtenido | Lo esperado en todos los pasos. Carreras: último cupo de B, bajar la cantidad de C mientras se asigna y asignar a A mientras se baja su cantidad; las tres terminan rechazadas y ninguna solicitud queda con saldo negativo. |
| Resultado | Pasa |
| Fecha | 2026-11-29 16:23 (UTC−6) |
| Entorno | PostgreSQL 18.4 local en Windows 11, clúster desechable en el puerto 55432. |
| Autor | Víctor Alcocer |
| Evidencia | [`evidencias/A-V004-local.txt`](evidencias/A-V004-local.txt) |

## A-S4 · Concurrencia de asignaciones en Supabase

| Campo | Valor |
|---|---|
| Objetivo | Comprobar en Supabase que dos asignaciones a la misma solicitud esperan en fila y que ya no hay interbloqueo. |
| Datos | Semilla S001 en Supabase. Todas las sesiones terminan con ROLLBACK, porque no hay DELETE y una asignación confirmada es terminal. |
| Pasos | Dos sesiones `psql` en paralelo con `rd_victor`: (1) ambas asignan el último cupo de B; (2) la sesión 1 toma `FOR KEY SHARE` sobre A, como la FK, y las dos asignan a A. |
| Esperado | En ambos casos la sesión 2 espera a que la 1 termine, sin interbloqueo, y los saldos quedan como al empezar. |
| Obtenido | La sesión 2 esperó unos 1,5 s en cada caso y continuó tras el ROLLBACK de la 1; sin interbloqueo. Saldos iguales antes y después. Nivel de aislamiento `read committed`. |
| Resultado | Pasa |
| Fecha | 2026-11-29 16:32 (UTC−6) |
| Entorno | Supabase, PostgreSQL 17.12, Session pooler, TLS `verify-full`; psql 18.4 en Windows 11. |
| Autor | Víctor Alcocer |
| Evidencia | [`evidencias/A-S4-supabase.txt`](evidencias/A-S4-supabase.txt) |
| Observaciones | El rechazo de la segunda asignación tras un COMMIT real se comprobó en A-V004-local. |

## A-PERMISOS · Roles de la Data API frente a `banco_sangre`

| Campo | Valor |
|---|---|
| Objetivo | Comprobar que `anon`, `authenticated`, `service_role` y `public` no acceden a `banco_sangre` y que el esquema no está expuesto por la Data API. |
| Datos | Catálogo de Supabase: 9 tablas y vistas y 7 secuencias de `banco_sangre`. |
| Pasos | `has_schema_privilege`, `has_table_privilege` y `has_sequence_privilege` para cada rol, consultados con `rd_victor`; en el panel, *Integrations → Data API → Settings*. |
| Esperado | Ningún privilegio para esos roles y `banco_sangre` fuera de los esquemas expuestos. |
| Obtenido | Los cuatro roles sin `USAGE` ni `CREATE` en el esquema y sin privilegios en tablas, vistas o secuencias. El panel indica «Data API is disabled»: no hay esquemas expuestos. |
| Resultado | Pasa |
| Fecha | 2026-11-29 16:33 (UTC−6) |
| Entorno | Supabase, PostgreSQL 17.12. |
| Autor | Víctor Alcocer |
| Evidencia | [`evidencias/A-PERMISOS-supabase.txt`](evidencias/A-PERMISOS-supabase.txt) |
