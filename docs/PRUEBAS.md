# Registro de pruebas

Comprobaciones manuales y ejecuciones contra la base real. Cada caso enlaza su evidencia en `docs/evidencias/`. Las evidencias no contienen contraseñas, host, IP ni referencia del proyecto.

## A-P001 · Restricciones y permisos de `banco_sangre`

| Campo | Valor |
|---|---|
| Objetivo | Comprobar que la base rechaza datos inválidos y que la cuenta de aplicación solo tiene los permisos mínimos. |
| Script | `sql/pruebas/P001__restricciones_y_permisos.sql` (commit `607e387`) |
| Datos | Esquema V001–V003 y semilla S001 cargados en Supabase (13 donantes). Todo corre en una transacción que se revierte al final. |
| Pasos | `psql -X -q -v ON_ERROR_STOP=1 -f sql/pruebas/P001__restricciones_y_permisos.sql` con la cuenta `rd_victor`, conectando con variables `PG*` y `sslmode=verify-full`. |
| Esperado | Los 23 casos fallan con su SQLSTATE (1 × `23505`, 13 × `23514`, 2 × `23503`, 7 × `42501`), el caso válido se acepta y psql termina con código 0 tras «Todas las pruebas pasaron». |
| Obtenido | 23/23 `OK` con el SQLSTATE esperado (1 × `23505`, 13 × `23514`, 2 × `23503`, 7 × `42501`), caso válido aceptado, código de salida 0 y transacción revertida. |
| Resultado | Pasa |
| Fecha | 2026-11-29 13:29 (UTC−6) |
| Entorno | Supabase, PostgreSQL 17.12, Session pooler (puerto 5432), TLS 1.3 con `verify-full`; cliente psql 18.4 en Windows 11. |
| Autor | Víctor Alcocer |
| Evidencia | [`evidencias/A-P001.txt`](evidencias/A-P001.txt) |
| Observaciones | Las secuencias identity avanzan aunque la transacción se revierta: cada ejecución consume tres ids de `donacion` (por eso aparece «La donación 17»). No altera los datos. |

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
