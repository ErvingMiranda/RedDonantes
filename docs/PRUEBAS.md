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
