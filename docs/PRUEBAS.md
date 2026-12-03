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

## B-COMPILACIÓN · Compilación y carga de las vistas

| Campo | Valor |
|---|---|
| Objetivo | Comprobar que el proyecto compila y que cada FXML carga con su controlador, con todos sus `onAction`. |
| Datos | Ninguno: las vistas usan las muestras de `cargarMuestras()`. |
| Pasos | `.\mvnw.cmd clean verify`. Después, un programa de prueba carga `main-view.fxml` desde el módulo compilado y abre las 7 vistas desde la barra lateral, sin mostrar la ventana. |
| Esperado | BUILD SUCCESS. Las 7 vistas cargan sin excepciones ni advertencias de CSS. |
| Obtenido | BUILD SUCCESS. 7/7 vistas cargan; 0 advertencias de CSS. |
| Resultado | Pasa |
| Fecha | 2026-11-29 (UTC−6) |
| Entorno | Windows 11, Java 21.0.13 (Microsoft), JavaFX 21.0.6, Maven Wrapper. |
| Autor | André Guido |
| Evidencia | [`evidencias/B-inicio-1200.png`](evidencias/B-inicio-1200.png) y las demás `B-*-1200.png` |
| Observaciones | El programa de prueba es temporal y no está en el repositorio. Si faltara un `onAction` en un controlador, su FXML no cargaría. |

## B-NAVEGACIÓN · Ventana principal y navegación

| Campo | Valor |
|---|---|
| Objetivo | Comprobar el título de cada módulo, que el módulo activo no se recarga y que una vista con error se puede reintentar. |
| Datos | Un `hospitales-view.fxml` roto a propósito (con un `onAction` inexistente), escrito solo en `target/classes` y borrado al terminar. |
| Pasos | Pulsar cada módulo; pulsar de nuevo el activo; pulsar Hospitales con la vista rota, corregirla y volver a pulsar. |
| Esperado | Título «RedDonantes · ‹módulo›». El módulo activo conserva la misma vista. La vista rota muestra el aviso rojo sin cerrar la ventana y, una vez corregida, carga al pulsarla. |
| Obtenido | Lo esperado. El `LoadException` queda registrado con `System.Logger`; una vista que carga bien no se recarga al pulsarla otra vez. |
| Resultado | Pasa |
| Fecha | 2026-11-29 (UTC−6) |
| Entorno | Windows 11, Java 21.0.13 (Microsoft), JavaFX 21.0.6. |
| Autor | André Guido |
| Evidencia | [`evidencias/B-inicio-1200.png`](evidencias/B-inicio-1200.png) |
| Observaciones | Vista inexistente, corregida tras la revisión del PR: con `mostrarHospitales` apuntando a `hospitales-viewX.fxml`, Hospitales muestra el aviso amarillo «Este módulo todavía no está disponible.» con su título; con el nombre original, la vista carga. Comprobado a mano con `Launcher`. |

## B-TAMAÑOS · Ventana a 1200 × 700 y 1024 × 640

| Campo | Valor |
|---|---|
| Objetivo | Comprobar que las 7 vistas caben en el tamaño habitual y en el mínimo. |
| Datos | Muestras de cada vista. |
| Pasos | Instantánea de la ventana a 1200 × 700 y a 1008 × 601 (área útil de una ventana de 1024 × 640), y con todos los mensajes de error visibles. |
| Esperado | Sin textos cortados ni desplazamiento horizontal. |
| Obtenido | Todo cabe en las 7 vistas. Con todos los errores visibles, la tabla de Donantes se reduce a unas 4 filas con barra vertical y la ficha de Campañas se desplaza. |
| Resultado | Pasa |
| Fecha | 2026-11-29 17:11 (UTC−6) |
| Entorno | Windows 11, Java 21.0.13 (Microsoft), JavaFX 21.0.6, fuente Segoe UI. |
| Autor | André Guido |
| Evidencia | `evidencias/B-*-1200.png`, `evidencias/B-*-1024.png`, [`evidencias/B-donantes-errores.png`](evidencias/B-donantes-errores.png), [`evidencias/B-campanias-errores.png`](evidencias/B-campanias-errores.png) |
| Observaciones | El tamaño mínimo de la ventana lo fija `start()`; se comprueba a mano en B-VENTANA. |

## B-ESTADOS · Carga, desconexión, error y vacío

| Campo | Valor |
|---|---|
| Objetivo | Comprobar los cuatro estados de cada vista y los de la búsqueda de localidad y el aviso de feriado. |
| Datos | Mensajes de ejemplo; para el vacío, `mostrarVacio()` deja las tablas sin filas. |
| Pasos | En cada vista se llama a `mostrarCarga(true)`, `mostrarDesconexion(…)`, `mostrarError(…)` y `mostrarVacio()`, y después a `reintentar()`. En Campañas, además, `mostrarCargaLocalidad(true)`, `mostrarErrorLocalidad(…)` y `mostrarErrorFeriado(…)`. |
| Esperado | Indicador de carga, aviso amarillo con «Reintentar», aviso rojo y el texto de la tabla vacía. «Reintentar» oculta los avisos. |
| Obtenido | 7/7 vistas como se esperaba. En Solicitudes, sin solicitudes se oculta el detalle. En Campañas, «Buscar» se deshabilita mientras carga y los errores de los dos servicios se muestran junto a su campo. |
| Resultado | Pasa |
| Fecha | 2026-11-29 17:11 (UTC−6) |
| Entorno | Windows 11, Java 21.0.13 (Microsoft), JavaFX 21.0.6. |
| Autor | André Guido |
| Evidencia | `evidencias/B-*-estados.png`, [`evidencias/B-campanias-servicios-error.png`](evidencias/B-campanias-servicios-error.png) |
| Observaciones | Los métodos de estado son privados y todavía nadie los llama; los usará el servicio de cada módulo. |

## B-FORMULARIOS · Filtros, validaciones y flujos con las muestras

| Campo | Valor |
|---|---|
| Objetivo | Comprobar que los filtros, los mensajes junto a cada campo y los flujos de cada vista se comportan como dice el contrato, sin calcular reglas. |
| Datos | Muestras de cada controlador (donantes Ana … Félix, unidades U-018 … U-035, SOL-012 … SOL-015, campañas A … F, hospitales A … D). |
| Pasos | Los casos de la tabla, con el programa de prueba. |
| Esperado | Ver tabla. |
| Obtenido | 21/21 casos como se esperaba. |
| Resultado | Pasa |
| Fecha | 2026-11-29 (UTC−6) |
| Entorno | Windows 11, Java 21.0.13 (Microsoft), JavaFX 21.0.6. |
| Autor | André Guido |
| Evidencia | `evidencias/B-donantes-*.png`, `B-donaciones-*.png`, `B-inventario-*.png`, `B-solicitudes-*.png`, `B-campanias-*.png`, `B-hospitales-*.png` |

| Caso | Vista | Acción | Esperado | Obtenido |
|---|---|---|---|---|
| F1 | Donantes | Filtro «bruno»; después Managua + O− | 1 fila; tabla vacía con su mensaje | Igual |
| F2 | Donantes | Guardar con la ficha vacía | 7 mensajes y el foco en la cédula | Igual |
| F3 | Donantes | Cédula «123», correo sin «@», nacimiento futuro y motivo de impedimento sin fecha | Un mensaje en cada campo | Igual |
| F4 | Donantes | «Dar de baja» y confirmar sin motivo; después con motivo (Enter) | Mensaje; desaparece | Igual |
| F5 | Donantes | Seleccionar a Diego | «Dar de baja» deshabilitado e «Inactivo desde el 30/10/2026: …» | Igual |
| F6 | Donaciones | Buscar con la cédula vacía y con una inexistente | Mensaje junto al campo | Igual |
| F7 | Donaciones | Buscar a Bruno | Motivo visible y «Registrar» deshabilitado | Igual |
| F8 | Donaciones | Buscar a Ana y registrar con fecha futura y sin unidades | Historial de 2 donaciones; dos mensajes | Igual |
| F9 | Donaciones | Escribir «2/12/2026» y «31/02/2026» en la fecha | Queda 02/12/2026; la segunda se rechaza | Igual |
| F10 | Inventario | Caducidad «Por vencer»; después Disponible + Vencida | U-024, U-030 y U-031; U-018 | Igual |
| F11 | Inventario | Descartar U-031 sin motivo | Mensaje y foco en el motivo | Igual |
| F12 | Inventario | Seleccionar U-022 (asignada) y U-026 (descartada) | Descarte deshabilitado con su explicación | Igual |
| F13 | Solicitudes | Abrir la vista | SOL-014: «Faltan 2», U-029 asignada, U-031 propuesta y «Confirmar 1 unidad» | Igual |
| F14 | Solicitudes | Desmarcar U-031; pulsar «Ver candidatos» | «Confirmar» deshabilitado; aparece Carla | Igual |
| F15 | Solicitudes | Seleccionar SOL-015 y SOL-012 | Sin propuestas ni candidatos; «Completa» | Igual |
| F16 | Solicitudes | «+ Nueva solicitud» y guardar con cantidad «abc» | 4 mensajes; fecha de hoy por defecto | Igual |
| F17 | Campañas | Seleccionar la campaña E (Granada) | Aviso de feriado del 08/12/2026 | Igual |
| F18 | Campañas | Buscar vacío, «masaya» (Enter) y «xyz» | Mensaje; 2 resultados que llenan lugar y departamento; mensaje de vacío | Igual |
| F19 | Campañas | Fechas 24–26/12; después fin anterior al inicio y guardar | Aviso de Navidad; mensajes de nombre, lugar, fin, meta y estado | Igual |
| F20 | Campañas | Filtro «gra», estado Planificada y estado Cancelada | 1, 2 y 1 filas | Igual |
| F21 | Hospitales | Seleccionar B; «+ Nuevo hospital» y guardar vacío | Teléfono y «Activo» cargados; 2 mensajes | Igual |

**F10 con la regla por componente (3 de diciembre de 2026).** Las muestras de B ya no existen: Inventario lee la base. En la ventana de `Launcher`, con S001 recién aplicada en PostgreSQL 18 local, «Por vencer» muestra U-001, U-003 y U-005 (glóbulos rojos, 2 a 4 días) y U-012 y U-015 (plaquetas, 1 y 2 días); Disponible + Vencida muestra U-017. Con la regla anterior de 7 días el resultado sería el mismo, porque S001 no tiene plaquetas a 3–7 días ni plasma a menos de 31. Las muestras de B (U-024, plaquetas a 1 día; U-030 y U-031, glóbulos rojos a 2 días) también quedan «Por vencer» con la regla nueva, así que el esperado de F10 no cambia.

## B-TECLADO · Orden del foco con Tab

| Campo | Valor |
|---|---|
| Objetivo | Comprobar que Tab y Mayús+Tab recorren cada formulario en orden visual. |
| Datos | Muestras de cada vista. |
| Pasos | Se envían eventos de Tab desde el primer control de cada vista con formulario y se anota el control con foco; Mayús+Tab desde el botón principal en Donantes e Inventario. |
| Esperado | Encabezado → filtros → tabla → campos de la ficha en orden de lectura → acciones. |
| Obtenido | Orden correcto en Donantes, Donaciones, Inventario, Solicitudes, Campañas y Hospitales. Los controles ocultos o deshabilitados se saltan. |
| Resultado | Pasa |
| Fecha | 2026-11-29 (UTC−6) |
| Entorno | Windows 11, Java 21.0.13 (Microsoft), JavaFX 21.0.6, sin ventana visible. |
| Autor | André Guido |
| Evidencia | — (salida del programa de prueba) |
| Observaciones | Sin ventana visible no hay foco real: el anillo de foco y Enter se comprueban en B-VENTANA. |

## B-VENTANA · Comprobación con la ventana real

| Campo | Valor |
|---|---|
| Objetivo | Comprobar con la aplicación abierta lo que no se puede probar sin ventana. |
| Datos | Muestras de cada vista. |
| Pasos | Ejecutar `Launcher` en IntelliJ. Abrir las 7 vistas y achicar la ventana al mínimo. Recorrer cada vista con Tab y Mayús+Tab mirando el foco. Pulsar Enter en un filtro, en una tabla y dentro de cada formulario. |
| Esperado | Sin excepciones en la consola. La ventana no baja de 1024 × 640. Anillo de foco visible en el menú, los botones, los campos, los combos, las casillas y las tablas. Enter ejecuta la acción principal solo con el foco dentro de su formulario; en la cédula de Donaciones y en la localidad de Campañas, Enter busca. |
| Obtenido | Abre sin excepciones en la consola y las 7 vistas cargan desde la barra lateral. La ventana no baja de 1024 × 640. El foco avanza con Tab y se ve en el control activo. Enter en el filtro de nombre de Donantes y con una fila de la tabla seleccionada no guarda ni muestra mensajes. Enter dentro de la ficha vacía de Donantes muestra los 7 mensajes y lleva el foco a la cédula; con datos válidos, los mensajes desaparecen. En Donaciones, la búsqueda por cédula devuelve el donante de muestra. |
| Resultado | Pasa |
| Fecha | 2026-11-29 (UTC−6) |
| Entorno | Windows 11, IntelliJ IDEA 2026.3.0.1, Java 21.0.13, JavaFX 21.0.6. |
| Autor | André Guido |
| Evidencia | — (comprobación manual) |

## B-SCENEBUILDER · Abrir, guardar y recargar cada FXML

| Campo | Valor |
|---|---|
| Objetivo | Comprobar que los FXML siguen siendo editables en Scene Builder sin perder su contrato. |
| Datos | Los 8 FXML: `main`, `inicio`, `donantes`, `donaciones`, `inventario`, `solicitudes`, `campanias` y `hospitales`. |
| Pasos | Abrir cada FXML en la pestaña Scene Builder de IntelliJ, cambiar el texto del título y deshacerlo con Ctrl+Z, revisar en el panel Commit si el archivo cambió y abrir la vista desde `Launcher`. |
| Esperado | Cada vista abre en el Scene Builder integrado de IntelliJ y se ve con sus estilos. El diff no quita `stylesheets`, y la vista sigue cargando. |
| Obtenido | Los FXML abren en el Scene Builder integrado y se ven con sus estilos. Al cambiar el texto del título y deshacerlo, ningún archivo quedó modificado (no aparecen en el panel Commit), así que `stylesheets` y el contrato se conservan. Las 7 vistas cargan desde `Launcher`. |
| Resultado | Pasa |
| Fecha | 2026-11-29 (UTC−6) |
| Entorno | Windows 11, IntelliJ IDEA 2026.3.0.1 con su Scene Builder integrado, Java 21.0.13, JavaFX 21.0.6. |
| Autor | André Guido |
| Evidencia | — (comprobación manual) |
| Observaciones | Antes de mover la política de columnas a los controladores, el Scene Builder integrado no abría las vistas con tabla, porque no reconoce las constantes de JavaFX 20 en el FXML. |

## T01 · Gestión de donantes (R1)

| Campo | Valor |
|---|---|
| Objetivo | Comprobar contra la base real el alta, la edición, los filtros, el rechazo de la cédula duplicada y la baja lógica que conserva el historial, pasando por `DonanteService`. |
| Prueba | `src/test/java/ni/edu/uam/reddonantes/service/DonantesT01IT.java` (commit `8f2dda1`) |
| Datos | Semilla S001 en Supabase. Donante nuevo ficticio `999-150300-0001Z` («Prueba T01», B−, Rivas). Para la baja y el duplicado, Ana Lucía Prueba Uno (`001-150390-0001A`, O−, Managua, activa, 1 donación). Todos los pasos comparten una transacción que termina en `rollback()`, porque la cuenta de aplicación no puede borrar. |
| Pasos | `.\mvnw.cmd test "-Dtest=DonantesT01IT"` con `BD_URL`, `BD_USER` y `BD_PASSWORD` de la run configuration `Launcher` (cuenta `rd_victor`). 1 alta · 2 edición · 3 filtros · 4 baja lógica · 5 cédula duplicada. La duplicada va al final: tras un error, PostgreSQL ya no acepta más sentencias en la transacción. |
| Esperado | 1: la cédula escrita en minúscula se guarda en mayúscula, con los nombres sin espacios sobrantes. 2: apellidos, teléfono y correo cambian en la tabla. 3: el filtro por nombre (sin distinguir mayúsculas) devuelve solo al nuevo; B− + Rivas lo incluye y todos cumplen el filtro; B+ + Rivas no lo incluye. 4: Ana queda inactiva con fecha y motivo, con el mismo número de donaciones y la misma fila en `v_donante_ultima_donacion`, y una segunda baja se rechaza con la fila bloqueada. 5: el UNIQUE rechaza la cédula (`23505`) y el servicio devuelve «Ya existe un donante con esta cédula.» para el campo Cédula. Tras el rollback, el alta no existe y Ana sigue activa. |
| Obtenido | 5/5 pasos `OK` en 7,4 s y la comprobación posterior al rollback pasa. Salida sin la contraseña y 0 archivos de `target/` con ella. |
| Resultado | Pasa |
| Fecha | 2026-11-30 00:01 (UTC−6). La primera ejecución, a las 23:59 del 29 nov junto con `DonanteDAOIT` y `ConexionSupabaseIT`, también pasó (14/14). |
| Entorno | Supabase, PostgreSQL 17.12, Session pooler (puerto 5432), TLS con `verify-full`; Java 21.0.10 (Temurin), Hibernate 6.6.59, pgjdbc 42.7.15, JUnit 5.12.1, en Windows 11. |
| Autor | Víctor Alcocer |
| Evidencia | [`evidencias/C1-T01.txt`](evidencias/C1-T01.txt) |
| Observaciones | Como las demás `*IT`, no corre en `clean verify`. La secuencia identity de `donante` avanza aunque la transacción se revierta. Hibernate escribe en la consola un aviso con la fila rechazada en el paso 5; es esperado. La aptitud no se prueba aquí: queda pendiente hasta integrar Donaciones (E). |

## C1-UNITARIAS · Reglas del servicio de donantes

| Campo | Valor |
|---|---|
| Objetivo | Comprobar sin base de datos las validaciones de la ficha y de la baja, y la traducción de los errores de la base a mensajes para el operador. |
| Prueba | `src/test/java/ni/edu/uam/reddonantes/service/DonanteServiceTest.java` (commit `5128694`) |
| Datos | Datos ficticios en memoria y excepciones simuladas con el mismo anidamiento que produce Hibernate (`PersistenceException` → `ConstraintViolationException` → `SQLException`). |
| Pasos | `.\mvnw.cmd clean verify` sin variables de conexión. |
| Esperado | BUILD SUCCESS. Ficha (11 casos): obligatorios en el orden del formulario, formatos de cédula y correo iguales a sus CHECK, normalización de espacios y mayúsculas, largos máximos, nacimiento y teléfono. Baja (4). Traducción (9): `23505`, `23514`, `23503`, `55P03`, conexión (`08*`, `53*`, `57P*`, red), `28P01`, falta de `BD_URL`, rechazos propios y errores desconocidos. |
| Obtenido | BUILD SUCCESS con 31 pruebas: 24 de `DonanteServiceTest` y 7 de `JPAUtilTest`. |
| Resultado | Pasa |
| Fecha | 2026-11-30 (UTC−6) |
| Entorno | Windows 11, Java 21.0.10 (Temurin), Maven Wrapper, JUnit 5.12.1. |
| Autor | Víctor Alcocer |
| Evidencia | — (salida de Maven) |
| Observaciones | Las líneas «ADVERTENCIA: Error de base de datos en Donantes» de la salida son esperadas: el servicio registra cada error que traduce. |

## C1-VISTA · Vista de Donantes con datos reales

| Campo | Valor |
|---|---|
| Objetivo | Comprobar que `donantes-view.fxml` carga con su controlador y que los flujos funcionan contra Supabase, fuera del hilo de JavaFX. |
| Datos | Semilla S001. Las ediciones, la baja y la reactivación se hicieron sobre Ana y se revirtieron al terminar; se comprobó con el DAO que sus datos quedaron iguales que al empezar. No se dio de alta ningún donante, porque la cuenta no puede borrar. |
| Pasos | Un programa de prueba temporal, fuera del repositorio, carga la vista en una ventana real de 1200 × 700 y `main-view.fxml` a 1008 × 601, pulsa los controles y guarda las capturas. |
| Esperado | Ver tabla. |
| Obtenido | 9/9 casos como se esperaba. |
| Resultado | Pasa, con lo pendiente que se indica abajo |
| Fecha | 2026-11-29 23:53 (UTC−6) |
| Entorno | Windows 11, Java 21.0.10 (Temurin), JavaFX 21.0.6; Supabase, PostgreSQL 17.12. |
| Autor | Víctor Alcocer |
| Evidencia | `evidencias/C1-donantes-*.png` |
| Observaciones | Al filtrar, la ficha conserva al donante abierto aunque el filtro lo saque de la lista. A 1008 × 601, con la baja abierta, la tabla baja a unas 2 filas con barra de desplazamiento. El Scene Builder y el recorrido a mano desde `Launcher` están en C1-MANUAL. **No verificado todavía:** la reconexión tras una caída real de la red (el servicio cierra la fábrica ante un error de conexión para que «Reintentar» abra conexiones nuevas, pero no se provocó una caída). |

| Caso | Acción | Esperado | Obtenido |
|---|---|---|---|
| V1 | Abrir la vista | 13 donantes de la semilla; 17 departamentos en la ficha y 18 opciones en el filtro, con «Todos» | Igual |
| V2 | Seleccionar a Ana | Última donación, total y «Aptitud: se calcula al integrar Donaciones (E)»; «Dar de baja» visible y «Reactivar» oculto | 20/10/2026, 1 donación; igual |
| V3 | Filtro «prueba uno»; O− + Managua; más «Inactivos»; solo «Inactivos» | Ana; Ana, Valeria y Ricardo; tabla vacía con su mensaje; Manuel | Igual |
| V4 | «+ Nuevo donante» y Guardar vacío | 7 mensajes junto a sus campos y el foco en la cédula | Igual |
| V5 | Alta con la cédula de Ana en minúscula | «Ya existe un donante con esta cédula.» junto a la cédula y lo escrito se conserva | Igual |
| V6 | Cambiar el teléfono de Ana, guardar y deshacerlo | «Cambios guardados.» y el teléfono cambia en la base; después vuelve al original | Igual |
| V7 | «Dar de baja»: confirmar sin motivo, con motivo y luego «Reactivar» | Fecha de hoy por defecto; mensaje en el motivo; «Inactivo desde el…» y «Reactivar» en lugar de «Dar de baja»; «Donante reactivado.» | Igual |
| V8 | Tab desde el filtro de nombre | Filtros → tabla → campos de la ficha en orden de lectura → acciones | Igual |
| V9 | Abrir Donantes desde la ventana principal a 1008 × 601 | Carga desde la barra lateral; con todos los errores visibles, «Guardar» queda dentro de la ventana | Igual |

## C1-CONFLICTO · Dos operadores editan el mismo donante

| Campo | Valor |
|---|---|
| Objetivo | Comprobar que, si dos operadores abren la ficha del mismo donante y uno guarda primero, el otro recibe `ConflictoException` y su guardado no pisa el primer cambio. También, que guardar desde una ficha recargada, o dos veces seguidas, no da un conflicto falso. Cada operación usa su propio `EntityManager` y su transacción, como en la aplicación. |
| Prueba | `src/test/java/ni/edu/uam/reddonantes/service/DonantesConflictoIT.java` (commit `a14b9c8`) |
| Datos | Clúster PostgreSQL desechable creado con `initdb` y arrancado con `pg_ctl` (solo `localhost`, puerto 55432), con V001–V004 aplicadas con `postgres` y la cuenta `rd_prueba` de `crear_cuenta_app.sql`; sin semilla. Donante ficticio `999-010101-0002Z` («Prueba Conflicto C1», A+), que la prueba crea si no existe y devuelve a sus datos base antes de cada caso, porque la cuenta no puede borrar. |
| Pasos | `.\mvnw.cmd test "-Dtest=DonantesConflictoIT"` con `BD_PRUEBA_URL=jdbc:postgresql://localhost:55432/reddonantes_prueba`, `BD_PRUEBA_USER=rd_prueba` y `BD_PRUEBA_PASSWORD`. 1: A y B abren la ficha; B guarda un teléfono nuevo; A guarda otros apellidos desde su ficha antigua. 2: se recarga la ficha y se guarda dos veces seguidas, la segunda desde lo que devolvió la primera, cada vez en otra sesión. |
| Esperado | 1: A recibe «Otro operador modificó este donante…»; en una sesión nueva quedan el teléfono de B y los apellidos originales. 2: los dos guardados se aceptan y la base tiene ambos cambios. La prueba se niega a correr si `BD_PRUEBA_URL` no apunta a `localhost` o `127.0.0.1`. |
| Obtenido | 2/2 casos `OK` en 2,0 s. El guardado desde la ficha antigua recibe el conflicto y la base conserva el cambio de B; los guardados desde la ficha recargada y seguidos se aceptan. |
| Resultado | Pasa |
| Fecha | 2026-11-30 11:04 (UTC−6) |
| Entorno | PostgreSQL 18.7 local en Windows 11; Java 21.0.13.1 (Microsoft), Maven Wrapper (Maven 3.8.5), Hibernate 6.6.59, pgjdbc 42.7.15, JUnit 5.12.1. |
| Autor | André Guido |
| Evidencia | [`evidencias/C1-CONFLICTO.txt`](evidencias/C1-CONFLICTO.txt) |
| Observaciones | No toca Supabase. Como las demás `*IT`, no corre en `clean verify`. T01 no cubre este caso porque usa un solo `EntityManager`: allí la ficha abierta y la fila bloqueada son el mismo objeto y la comparación siempre coincide. |

## C1-MANUAL · Scene Builder y recorrido desde `Launcher`

| Campo | Valor |
|---|---|
| Objetivo | Completar lo que C1-VISTA dejó sin verificar: que `donantes-view.fxml` sigue siendo editable en Scene Builder y que la vista funciona a mano, con ratón y con teclado, abierta desde `Launcher`. |
| Datos | Semilla S001 en Supabase, con la cuenta `rd_andre`. Las ediciones, la baja y la reactivación se hicieron sobre Ana (`001-150390-0001A`) y se revirtieron: al terminar sigue activa, con el teléfono 8800-0001 y sin correo. No se dio de alta un donante real, porque la cuenta no puede borrar; el alta completa está cubierta por T01. |
| Pasos | Ver tabla. |
| Esperado | Ver tabla. |
| Obtenido | 9/9 casos como se esperaba. M6 falló antes de la corrección `e4ee236` y pasa con ella. |
| Resultado | Pasa, con la corrección `e4ee236` y lo pendiente que se indica abajo |
| Fecha | 2026-11-30 11:16–12:45 (UTC−6) |
| Entorno | Windows 11, IntelliJ IDEA 2026.3.0.1 con su Scene Builder integrado, Java 21.0.13.1 (Microsoft), JavaFX 21.0.6; Supabase, PostgreSQL 17.12, Session pooler con `verify-full`. |
| Autor | André Guido |
| Evidencia | — (comprobación manual) |
| Observaciones | En M6 se encontró que, después de escribir en un campo de fecha, Enter en el filtro de nombre guardaba la ficha: `focusWithin` de la ficha se quedaba en verdadero aunque el foco saliera de ella. Con la ficha vacía se reprodujo (6 mensajes tras escribir la fecha, ninguno sin tocarla) y se corrigió en `e4ee236` con `ui/BotonPredeterminado`, que mira el nodo que tiene el foco en la escena. El borde de foco de los botones solo se dibuja cuando el foco llega con el teclado (`:focus-visible`): tras «Cancelar» con el ratón, el foco queda en «Dar de baja» sin borde y Espacio lo activa. Campañas, Hospitales y Donaciones enlazan su botón con `focusWithin` del mismo modo y tienen campos de fecha; se revisan en otra PR. La reconexión tras una caída real de la red sigue pendiente. |

| Caso | Acción | Esperado | Obtenido |
|---|---|---|---|
| M1 | Abrir `donantes-view.fxml` en la pestaña Scene Builder de IntelliJ, cambiar un texto y deshacerlo con Ctrl+Z | Se ve con sus estilos; en la jerarquía están `boxResumen`, `boxBaja` (GridPane), `dpFechaBaja`, `lblErrorFechaBaja`, `btnReactivar` y `lblResultado`; el archivo no aparece modificado en el panel Commit | Abre con sus estilos y los nodos de C1 en la jerarquía. Al cambiar el `fx:id` de `btnNuevo` y deshacerlo, el archivo no aparece en el panel Commit |
| M2 | `Launcher` → Donantes desde la barra lateral | Carga la lista de la semilla sin errores | Carga con la conexión de `rd_andre`; donantes de la semilla, filtros en «Todos» y aptitud «Pendiente» |
| M3 | Ratón: «+ Nuevo donante» y Guardar vacío | Mensajes junto a cada campo obligatorio y el foco en la cédula | Igual |
| M4 | Teclado: en la ficha nueva, recorrer los campos con Tab, escribir la cédula de Ana en minúscula con el resto de datos válidos y pulsar Enter | El orden del foco sigue la ficha; Enter guarda; «Ya existe un donante con esta cédula.» y lo escrito se conserva | Igual; la cédula se conserva como se escribió («…0001a») y la lista no cambia |
| M5 | Ratón: seleccionar a Ana, cambiar el teléfono y Guardar; sin recargar, cambiar otro dato y Guardar otra vez; restaurar los originales | «Cambios guardados.» las dos veces, sin aviso de conflicto; al final Ana queda como al empezar | Igual (8888-0101 y después m5@example.org); se restauraron 8800-0001 y el correo vacío |
| M6 | Teclado, después de pasar por la fecha de nacimiento: Enter en el filtro de nombre y en la tabla; Enter en un campo de la ficha de Ana | Desde filtros y tabla no se guarda nada; desde la ficha, «Cambios guardados.» | Antes de `e4ee236`, tras escribir en un campo de fecha, Enter en el filtro guardaba la ficha. Con `e4ee236`: igual que lo esperado |
| M7 | Ratón: «Dar de baja», «Confirmar baja» sin motivo, «Cancelar», y otra vez «Dar de baja» con motivo | Fecha de hoy por defecto; mensaje en el motivo; Cancelar oculta el panel y devuelve el foco a «Dar de baja»; con motivo, «Inactivo desde el…» y «Reactivar» en lugar de «Dar de baja» | Igual; tras «Cancelar» con el ratón el foco queda en «Dar de baja» sin borde visible, y Espacio lo activa |
| M8 | Ratón: «Reactivar» | «Donante reactivado.», Ana vuelve a activa y reaparece «Dar de baja» | Igual |
| M9 | Teclado: Tab hasta «Dar de baja» y Espacio; Enter con el motivo vacío; escribir el motivo y Enter; Tab hasta «Reactivar» y Espacio | El foco pasa al motivo; Enter sin motivo muestra el mensaje; con motivo da de baja; Espacio en «Reactivar» lo reactiva | Igual; Enter con el motivo vacío no guarda la ficha |

## C2-UNITARIAS · Reglas de campañas y hospitales

| Campo | Valor |
|---|---|
| Objetivo | Comprobar sin base de datos las reglas de T02 y la traducción de errores: fechas invertidas, metas inválidas, textos, coordenadas (V004), teléfono, nombre duplicado, departamento inexistente, caída de la conexión y falta de configuración. |
| Datos | Objetos en memoria y excepciones simuladas con su SQLSTATE; ninguna conexión. |
| Pasos | `.\mvnw.cmd clean verify` sin variables de conexión. |
| Esperado | BUILD SUCCESS con `CampaniaServiceTest` (16) y `HospitalServiceTest` (9), y sin cambios en las 31 de C1 y A (`DonanteServiceTest` 24, `JPAUtilTest` 7). |
| Obtenido | BUILD SUCCESS: 56 pruebas, 0 fallos, 0 errores, 0 omitidas. |
| Resultado | Pasa |
| Fecha | 2026-11-30 (UTC−6) |
| Entorno | Windows 11, Java 21.0.13.1 (Microsoft), Maven Wrapper. |
| Autor | Erving Miranda |
| Evidencia | Salida de Maven; la misma ejecución con base está en [`evidencias/C2-BD.txt`](evidencias/C2-BD.txt). |
| Observaciones | `DonanteServiceTest` cubre la traducción de errores de Donantes, que ahora delega en `ErrorBaseDatos.traducir`. Sus 24 casos pasan sin cambios. |

## C2-BD · Persistencia, restricciones y regresión de C1 en PostgreSQL desechable

| Campo | Valor |
|---|---|
| Objetivo | T02 contra PostgreSQL real después de integrar C1: validación de las entidades, alta, edición con el mismo id, duplicados, desactivación, restricciones referenciales y que Donantes siga funcionando. |
| Datos | Contenedor Docker `postgres:17` (PostgreSQL 17.12, la versión de Supabase) solo en `127.0.0.1:55433`, recreado desde cero con V001–V004, `crear_cuenta_app.sql` (cuenta `rd_prueba`) y S001, en ese orden. Nunca se escribió en Supabase. |
| Conexión | TLS con una CA local de pruebas y certificado `CN=localhost`: `BD_URL` con `sslmode=verify-full`, sin tocar `JPAUtil`. `BD_PRUEBA_URL` apunta a la misma base para `DonantesConflictoIT`. CA, claves y contraseñas quedaron fuera del repositorio. |
| Pasos | 1) `.\mvnw.cmd clean verify -Dtest=*IT,*Test` con esas variables. 2) Contraprueba de `validate`: renombrar un momento `hospital.telefono`. 3) Script psql de restricciones en una transacción revertida, con `SET ROLE rd_prueba` para los permisos. |
| Esperado | Todas las pruebas en verde y ninguna omitida; la fábrica rechaza el esquema alterado; cada restricción con su SQLSTATE. |
| Obtenido | 79/79 pruebas (C2: 7 de integración y 25 unitarias; C1: `DonanteDAOIT` 6, `DonantesT01IT` 5, `DonantesConflictoIT` 2, `DonanteServiceTest` 24; A: `ConexionSupabaseIT` 3 y `JPAUtilTest` 7). `validate`: `missing column [telefono] in table [hospital]`. Restricciones: 14/14. |
| Resultado | Pasa |
| Fecha | 2026-11-30 (UTC−6) |
| Entorno | Windows 11, Docker 29.9.3, Java 21.0.13.1 (Microsoft), Hibernate 6.6.59, pgjdbc 42.7.15. |
| Autor | Erving Miranda |
| Evidencia | [`evidencias/C2-BD.txt`](evidencias/C2-BD.txt) |

| Caso | Cómo | Esperado | Obtenido |
|---|---|---|---|
| D1 | IT · `listaCampaniasYHospitalesConSuDepartamento` | Se crea la fábrica (validación de `Campania` y `Hospital`) y se leen las campañas y hospitales de S001 con su departamento | Igual |
| D2 | IT · `creaYEditaUnaCampaniaConservandoSuId` | Alta, edición con el mismo id y valores nuevos al releer | Igual |
| D3 | IT · `rechazaUnaCampaniaConFechasInvertidasSinGuardarla` | `ValidacionException` y el mismo número de campañas | Igual |
| D4 | IT · `guardaLasCoordenadasDeUnaLocalidadElegida` | Latitud y longitud guardadas y releídas | Igual |
| D5 | IT · `rechazaUnDepartamentoQueNoExiste` | «El departamento elegido no existe en el catálogo.» para campaña y hospital (traducción de `fk_*_departamento`), sin guardar | Igual |
| D6 | IT · `rechazaNombresDeHospitalDuplicados` | `NombreDuplicadoException` con el nombre exacto y en mayúsculas | Igual |
| D7 | IT · `desactivarUnHospitalConservaSuIdYSusSolicitudes` | Hospital A inactivo con el mismo id y sus solicitudes; se reactiva al final | Igual |
| D8 | `hospital.telefono` renombrada | La fábrica no se crea | `Schema-validation: missing column [telefono] in table [hospital]` |
| D9 | psql R1–R3 como `rd_prueba` | Borrar hospital o campaña y modificar departamentos: `42501` | 3/3 |
| D10 | psql R4–R5 como `rd_prueba` | Departamento inexistente: `23503` | 2/2 |
| D11 | psql R6–R10 como `rd_prueba` | Nombre repetido `23505`; fechas invertidas, meta 0, estado desconocido y una sola coordenada `23514` | 5/5 |
| D12 | psql R11 como `rd_prueba` | Desactivar un hospital con solicitudes se acepta | Aceptado |
| D13 | psql R12–R14 como dueño | Borrar hospital con solicitudes, campaña con donaciones o departamento en uso: `23503` | 3/3 |

Las pruebas de escritura de `CampaniasHospitalesIT` solo corren si `BD_URL` apunta a `localhost` o `127.0.0.1` (la misma guarda que `DonantesConflictoIT`): con Supabase se ejecuta solo D1.

## C2-MANUAL · Campañas y Hospitales desde `Launcher`, con ratón y teclado

| Campo | Valor |
|---|---|
| Objetivo | Usar las vistas como un operador, con la aplicación arrancada desde `Launcher` y conectada a la base: altas y ediciones válidas e inválidas, filtros, selección, duplicados, desactivación, persistencia al volver a abrir, Enter, Tab y Mayús+Tab, estados de vacío y error, y los tamaños 1200 × 700 y 1024 × 640. |
| Datos | La base desechable de C2-BD, recién creada con S001. |
| Pasos | Programa temporal fuera del repositorio que llama a `Launcher.main()` y maneja la ventana con `javafx.scene.robot.Robot`, es decir, con el ratón y el teclado del sistema: clics, texto, Tab, Mayús+Tab y Enter. Los signos que dependen de la distribución del teclado (tildes, «/», «,», «-») se pegan con Ctrl+V. Ver tabla. |
| Esperado | Ver tabla. |
| Obtenido | 24/24 (M01–M17 y H01–H07). El mismo recorrido incluye R1–R5 y R2b de C2-RECONEXIÓN, también en verde. |
| Resultado | Pasa, con lo pendiente que se indica abajo |
| Fecha | 2026-11-30 (UTC−6) |
| Entorno | Windows 11 con escalado de pantalla fraccionario, Java 21.0.13.1 (Microsoft), JavaFX 21.0.6. |
| Autor | Erving Miranda |
| Evidencia | [`evidencias/C2-MANUAL.txt`](evidencias/C2-MANUAL.txt) y las capturas `C2-campanias-*.png` y `C2-hospitales-*.png` |
| Observaciones | El control del escritorio del asistente no pudo registrar la ventana de Java (no figura en el menú Inicio), así que la entrada la generó el `Robot` de JavaFX en lugar de una persona. A 1024 × 640, el mínimo de la ventana, la escena mide 1009,3 × 602,7 en este equipo por el escalado; las capturas `-1024` tienen ese tamaño redondeado. Una primera ejecución detectó que «Reintentar» se recortaba a «Rei…» junto al aviso largo de desconexión; se corrigió con `minWidth="-Infinity"`, como André hizo con «Buscar» en `604ab5c`, y R2b lo comprueba. **Pendiente:** abrir en el Scene Builder de IntelliJ los dos FXML con ese atributo nuevo, y un recorrido hecho por una persona. |

| Caso | Acción | Esperado | Obtenido |
|---|---|---|---|
| M01 | Donantes desde la barra lateral | Carga sus filas sin avisos (regresión de C1) | Igual |
| M02 | Campañas | Las 3 campañas de S001, 17 departamentos en el combo, sin muestras de B | Igual ([lista](evidencias/C2-campanias-lista.png)) |
| M03–M06 | Escribir «matagalpa»; estado Planificada; añadir «zzz»; «Limpiar» | 1 fila; 1 fila; estado vacío; todas | Igual ([filtro](evidencias/C2-campanias-filtro.png), [vacío](evidencias/C2-campanias-vacio.png)) |
| M07 | Clic en una fila | «Editar campaña» con sus datos | Igual ([ficha](evidencias/C2-campanias-ficha.png)) |
| M08 | «+ Nueva campaña» y Guardar vacío | 7 mensajes y el foco en el nombre | Igual |
| M09 | «Buscar» localidad | Aviso de servicio no disponible, edición manual activada, ninguna localidad simulada | Igual ([aviso](evidencias/C2-campanias-localidad-manual.png)) |
| M10 | Lugar a mano, Estelí, inicio 20/12/2026, fin 18/12/2026, meta 0 y Guardar | Mensaje de fin anterior al inicio y de meta, sin guardar | Igual ([errores](evidencias/C2-campanias-errores.png)) |
| M11 | Ficha válida; clic en un DatePicker, clic en el filtro y Enter | No guarda | Igual |
| M12 | Enter en «Buscar localidad» | Busca y no guarda | Igual |
| M13 | Tab desde el nombre hasta Guardar y Mayús+Tab de vuelta | Nombre → Buscar localidad → Buscar → casilla manual → Lugar → Departamento → Inicio → Fin → Meta → Estado → Guardar, y el mismo camino al revés, sin guardar | Igual |
| M14 | Enter en el nombre | Guarda la campaña escrita a mano | Igual |
| M15–M16 | Meta 55 y «En curso», Guardar; ir a Hospitales y volver | Sin filas nuevas; al reabrir, mismo id, meta 55, En curso, Estelí | Igual ([guardada](evidencias/C2-campanias-guardada.png)) |
| M17 | Ventana a 1024 × 640 y Guardar vacío | Todo cabe; la ficha se desplaza con los 7 errores | Igual ([1024](evidencias/C2-campanias-1024.png)) |
| H01–H02 | Hospitales; «+ Nuevo hospital» y Guardar vacío | 4 hospitales de S001; mensajes de nombre y departamento | Igual ([lista](evidencias/C2-hospitales-lista.png), [errores](evidencias/C2-hospitales-errores.png)) |
| H03 | Nombre, León, teléfono y Enter en el teléfono | Guarda | Igual |
| H04 | El mismo nombre en mayúsculas y Guardar | «Ya existe un hospital con ese nombre.» junto al nombre, la ficha intacta y sin fila nueva | Igual ([duplicado](evidencias/C2-hospitales-duplicado.png)) |
| H05 | Cambiar el teléfono sin guardar, clic en la fila seleccionada y Enter | No guarda desde la tabla | Igual |
| H06 | Desmarcar «Activo», Guardar; ir a Campañas y volver | Mismo id, inactivo, León, teléfono 2200-0177 | Igual ([inactivo](evidencias/C2-hospitales-inactivo.png)) |
| H07 | Ventana a 1024 × 640 | Tabla y ficha caben | Igual ([1024](evidencias/C2-hospitales-1024.png)) |

## C2-RECONEXIÓN · Caída real de la base y «Reintentar»

| Campo | Valor |
|---|---|
| Objetivo | Cerrar el pendiente de C1: comprobar con una caída real que la vista avisa sin bloquearse, conserva lo escrito y se recupera con «Reintentar». |
| Datos | La base desechable de C2-BD. La caída se provoca con `docker stop` del contenedor y se restablece con `docker start`; Supabase no se tocó. |
| Pasos | Dentro del recorrido de C2-MANUAL (R1–R5 y R2b); aparte, en Donantes (D1–D3) y abriendo Campañas y Hospitales con la base detenida desde el inicio (S1–S4), con el mismo método. |
| Esperado | Ver tabla. |
| Obtenido | 13/13 como se esperaba. |
| Resultado | Pasa |
| Fecha | 2026-11-30 (UTC−6) |
| Entorno | El de C2-MANUAL. |
| Autor | Erving Miranda |
| Evidencia | [`evidencias/C2-MANUAL.txt`](evidencias/C2-MANUAL.txt), [desconexión](evidencias/C2-campanias-desconexion.png) y [reconexión](evidencias/C2-campanias-reconexion.png) |
| Observaciones | El pool interno de Hibernate no detecta conexiones muertas. Tras la caída, el primer uso falla con SQLSTATE `08006` y `ErrorBaseDatos.traducir` cierra la fábrica (`JPAUtil.cerrar()`); así «Reintentar» abre conexiones nuevas. Antes de integrar C1, Campañas y Hospitales no cerraban la fábrica. S1–S4 cubren un segundo defecto, deducido del código al revisarlo y no observado en ejecución: el catálogo de departamentos se leía del DAO sin traducir, así que una caída al abrir la vista habría mostrado «error inesperado» en lugar del aviso con «Reintentar». Ahora se lee con `listarDepartamentos()` del servicio, como en Donantes. |

| Caso | Acción | Esperado | Obtenido |
|---|---|---|---|
| R1 | Campaña nueva escrita en la ficha; detener la base; Guardar | Aviso «No hay conexión con la base de datos…» con «Reintentar» | Igual |
| R2 | Medir la respuesta de la ventana y revisar la ficha | La ventana responde y la ficha conserva lo escrito | Responde en 0 ms; la ficha intacta |
| R2b | Ver el aviso largo | «Reintentar» completo | Igual, tras la corrección del ancho mínimo |
| R3 | «Reintentar» con la base aún detenida | Vuelve a avisar | Igual |
| R4 | Arrancar la base y «Reintentar» | Se oculta el aviso, se recarga la lista y la ficha sigue igual | Igual |
| R5 | Guardar | La campaña pendiente se guarda | Igual |
| D1 | Donantes con la base arriba | Carga la lista | 13 donantes |
| D2 | Detener la base; ir a Inicio y volver a Donantes | «No hay conexión con la base de datos. Revise la red e intente de nuevo.» | Igual |
| D3 | Arrancar la base y «Reintentar» | Recupera la lista | Igual |
| S1–S2 | Detener la base, abrir la aplicación y entrar en Campañas y en Hospitales | Aviso «No hay conexión con la base de datos…» con «Reintentar», sin error genérico | Igual en las dos |
| S3–S4 | Arrancar la base, «Reintentar» en Hospitales y volver a Campañas | Cargan sus listas y los 17 departamentos | Igual |

## C2-SUPABASE · Lectura contra Supabase desde `Launcher` (reportada por el responsable)

| Campo | Valor |
|---|---|
| Objetivo | Confirmar que, con C1 y C2 integrados, la aplicación lee los datos de demostración de la base compartida. |
| Datos | Semilla S001 en Supabase. Solo lectura: no se creó, editó, desactivó ni eliminó ningún registro. |
| Pasos | Erving abrió `Launcher` desde IntelliJ con su propia configuración de conexión (variables documentadas en `docs/datos/entrega-A.md`) y entró en Donantes, Campañas y Hospitales. |
| Esperado | Las tres vistas cargan sus datos sin avisos; la conexión usa `sslmode=verify-full`. |
| Obtenido (reportado por Erving) | Donantes, Campañas y Hospitales cargaron correctamente. Hibernate conectó con PostgreSQL 17.12 mediante `sslmode=verify-full` y el proceso terminó con código 0. |
| Resultado | Pasa, según la comprobación manual del responsable |
| Fecha | 2026-11-30 (UTC−6) |
| Entorno | Windows 11, IntelliJ IDEA, Supabase (PostgreSQL 17.12) con `verify-full`. |
| Autor | Erving Miranda (comprobación manual) |
| Evidencia | — (sin capturas) |
| Observaciones | El asistente no comprobó este caso ni tomó capturas: no se leyó la configuración de IntelliJ para no exponer las credenciales, y la ventana de Java no se pudo registrar en su control del escritorio. Las capturas `C2-*.png` de este registro son de la base desechable (C2-MANUAL), no de Supabase. Sigue pendiente ejecutar `CampaniasHospitalesIT` con la conexión de Supabase (solo hace la prueba de lectura). |

## C2-ESTABILIZACIÓN · Borrador al filtrar, consultas concurrentes y teléfono (observaciones de André)

| Campo | Valor |
|---|---|
| Objetivo | Corregir y fijar con pruebas tres defectos señalados en la revisión del PR #5: el filtro de Campañas descartaba el borrador de la ficha; en Campañas y Hospitales una consulta antigua podía reemplazar a una reciente y el indicador de carga se apagaba con tareas pendientes; el teléfono de un hospital aceptaba letras. |
| Datos | Pruebas de vista: un servicio falso, sin base, cuyas consultas responde cada prueba en el orden que elige. Integración y recorrido: la base desechable de C2-BD (`reddonantes-c2-prueba`), sin escribir en Supabase. |
| Pasos | 1) Escribir las regresiones y ejecutarlas sobre el código sin corregir. 2) Corregir. 3) `.\mvnw.cmd clean verify` sin conexión. 4) `clean verify -Dtest=*IT,*Test` contra la base desechable. 5) Recorrido con `Launcher` y entrada nativa (`javafx.scene.robot.Robot`). |
| Esperado | Antes de corregir, las regresiones fallan por los defectos; después, todo en verde y sin errores en segundo plano. |
| Obtenido | Antes: 71 pruebas, 9 fallos, cada uno en el defecto que cubre. Después: 71/71 sin conexión; 94/94 contra la base desechable (C2, C1 y A); recorrido 7/7. Ningún «Error inesperado» ni excepción de hilo en la salida. |
| Resultado | Pasa |
| Fecha | 2026-11-30 (UTC−6) |
| Entorno | Windows 11, Java 21.0.13.1 (Microsoft), JavaFX 21.0.6, Docker con PostgreSQL 17.12. |
| Autor | Erving Miranda |
| Evidencia | [`evidencias/C2-ESTABILIZACION.txt`](evidencias/C2-ESTABILIZACION.txt), [borrador](evidencias/C2-campanias-borrador-filtro.png), [teléfono](evidencias/C2-hospitales-telefono-invalido.png) |

Regresiones nuevas (las que dicen «fallaba» fallaron sobre el código anterior; las demás ya pasaban y quedan como protección):

| Prueba | Qué detecta | Antes de corregir |
|---|---|---|
| `CampaniasControllerTest.filtrarConservaElBorradorDeUnaCampaniaQueSigueVisible` | Filtrar con la campaña aún visible recargaba sus valores sobre el borrador | Fallaba |
| `…unaCampaniaOcultaPorElFiltroConservaSuBorradorYVuelveASeleccionarse` | Ocultarla por el filtro vaciaba la ficha; al volver debe seleccionarse sin recargar | Fallaba |
| `…limpiarLosFiltrosNoConvierteLaFichaEnUnaCampaniaNueva` | «Limpiar» dejaba la ficha como «Nueva campaña» | Fallaba |
| `…guardarDespuesDeFiltrarActualizaLaMismaCampania` | Guardar tras filtrar debe enviar el mismo id (1), no insertar otra | Fallaba (la ficha se había vaciado) |
| `…unaCampaniaNuevaSigueSiendoNuevaAlFiltrar` | Una ficha nueva no debe tomar una selección al filtrar | Pasaba |
| `…seleccionarOtraCampaniaMuestraSusDatos` | La selección explícita sigue cargando la otra campaña | Pasaba |
| `CampaniasControllerTest` y `HospitalesControllerTest` `.unaConsultaAntiguaNoReemplazaLaMasRecienteYElIndicadorEsperaATodas` | Dos consultas terminan al revés: el indicador debe seguir con una pendiente y la antigua no debe reemplazar a la reciente | Fallaba en las dos vistas |
| `….elErrorDeUnaConsultaAntiguaNoContradiceLaActual` | El error de una consulta antigua no debe avisar de desconexión sobre datos ya actualizados | Fallaba en las dos vistas |
| `….seRecuperaDespuesDeUnFallo` | Tras un fallo, «Reintentar» recarga y apaga el indicador | Pasaba en las dos vistas |
| `HospitalServiceTest.rechazaTelefonosConCaracteresNoAdmitidos` | `abc`, `ext.`, `_` y `/` se rechazan | Fallaba |
| `HospitalServiceTest.aceptaTelefonosConLosSeparadoresAdmitidos` y `unTelefonoLargoConCaracteresValidosSigueRechazandosePorSuLargo` | Separadores admitidos y el límite de 20 caracteres | Pasaban |

Recorrido con `Launcher` (aplicación real, entrada nativa, base desechable):

| Caso | Acción | Esperado | Obtenido |
|---|---|---|---|
| B1 | Seleccionar la primera campaña, cambiar el nombre y escribir «zzz» en el filtro | La campaña queda oculta y la ficha conserva el borrador como «Editar campaña» | Igual |
| B2 | Borrar el filtro | Vuelve a verse seleccionada, con el borrador intacto | Igual |
| B3 | Estado «Cancelada» y «Limpiar» | La ficha sigue siendo «Editar campaña» con el borrador | Igual ([captura](evidencias/C2-campanias-borrador-filtro.png)) |
| B4 | Filtrar hasta ocultarla y Guardar | Se actualiza la misma campaña (id 5), sin filas nuevas | Igual; en PostgreSQL, la campaña 5 tiene el nombre del borrador y es la única fila con ese nombre |
| B5 | «+ Nueva campaña», escribir el nombre, filtrar y «Limpiar» | Sigue «Nueva campaña», sin selección | Igual |
| T1 | Hospital nuevo con teléfono «abc» y Guardar | «El teléfono solo admite números, espacios, guiones, + o paréntesis.», sin fila nueva | Igual ([captura](evidencias/C2-hospitales-telefono-invalido.png)) |
| T2 | Teléfono «2200-0188» y Guardar | Se guarda | Igual |

Observaciones:

- Las pruebas de vista ponen el FXML en una escena con su CSS: sin escena, el `ComboBox` no tiene skin y no dispara `onAction` (lo hace `ComboBoxListViewSkin` en JavaFX 21). Si no hay entorno gráfico, se omiten en lugar de fallar; en este equipo se ejecutaron todas.
- La regla del teléfono es la de Donantes, ahora en `Textos.esTelefonoValido`. `DonanteServiceTest` (24) pasa sin cambios.
- No se aplicó la observación de limitar el largo mientras se escribe (`limitarLargo`): queda pospuesta. Los servicios siguen rechazando los textos más largos que su columna.
- **Pendiente:** Scene Builder de `campanias-view.fxml` y `hospitales-view.fxml`, y la revisión visual de André con ratón y teclado. Este recorrido lo hizo el `Robot` de JavaFX, no una persona.

## D-CLIENTES · Clientes de Open-Meteo y Nager.Date sin Internet

| Campo | Valor |
|---|---|
| Objetivo | Comprobar los dos clientes REST sin depender de los servicios públicos. Para Open-Meteo: la petición y su codificación, la lectura de resultados, la correspondencia con el catálogo y las coordenadas. Para Nager.Date: el intervalo con sus extremos, los años, la caché, el alcance y los tipos. En los dos: cada clase de falla. |
| Datos | `ServidorHttpFalso`, un servidor HTTP mínimo sobre `ServerSocket` en `127.0.0.1`, con respuestas que copian la forma de las reales: anota cada petición y responde lo que indica cada prueba, incluso cortar la respuesta o no contestar. Un puerto cerrado simula la falta de conexión. |
| Pasos | `.\mvnw.cmd clean verify` sin variables de conexión. |
| Esperado | `ClienteLocalidadesTest` y `ClienteFeriadosTest` en verde, sin consultas a Internet. |
| Obtenido | `ClienteLocalidadesTest` 17/17 y `ClienteFeriadosTest` 18/18, dentro de la suite completa: 132 pruebas, 0 fallos, 0 errores, 0 omitidas. |
| Resultado | Pasa |
| Fecha | 2026-11-30 (UTC−6) |
| Entorno | Windows 11, Java 21.0.13.1 (Microsoft), Maven Wrapper. |
| Autor | Erving Miranda |
| Evidencia | [`evidencias/D-PRUEBAS.txt`](evidencias/D-PRUEBAS.txt) |

| Prueba | Qué comprueba |
|---|---|
| `construyeLaPeticionConLosParametrosDocumentados` | `/v1/search?name=Le%C3%B3n&count=10&language=es&format=json&countryCode=NI`, sin los espacios sobrantes |
| `codificaEspaciosTildesYCaracteresEspeciales` | Espacios como `%20`; `&`, `=`, `#`, `?`, `+` y `/` no alteran los demás parámetros |
| `unTextoVacioOMuyLargoNoConsulta` | Vacío, `null` o más de 100 caracteres: no hay petición |
| `leeLosResultadosEnElOrdenDelServicio`, `elTextoDeLaListaDistingueLocalidadesHomonimas` | Nombre, municipio, departamento y coordenadas; texto de la lista sin prefijos y detalle con coordenadas |
| `sinCoincidenciasDevuelveUnaListaVacia` | Respuesta sin `results` |
| `descartaResultadosConCoordenadasInvalidasOIncompletas`, `redondeaLasCoordenadasALaEscalaDeLaBase` | Sin longitud, fuera de rango, como texto, de otro país o sin nombre se descartan; los límites ±90/±180 se aceptan; 6 decimales |
| `reconoceElDepartamentoConPrefijoAdministrativo`, `reconoceLasRegionesAutonomasPorSusNombresConocidos`, `unDepartamentoDesconocidoNoCorrespondeANinguno`, `cadaNombreDelCatalogoCorrespondeSoloASiMismo` | «Departamento de León» → León; 6 formas de cada región autónoma; «Guanacaste», «Zelaya», «Costa Caribe», «León Viejo», vacío y `null` → ninguno; cada nombre de V003 coincide solo consigo |
| `unaRespuestaHttp400429O500EsUnErrorConMensaje`, `unaRespuestaQueNoLlegaATiempoEsUnError`, `unaRespuestaCortadaEsUnError`, `unJsonInvalidoEsUnErrorYNoUnaListaVacia`, `sinConexionEsUnError` (localidades) | Cada falla sale como `ServicioExternoException` con su mensaje, nunca como lista vacía |
| `consultaElAnioDeNicaraguaEnLaVersion3` | `GET /api/v3/PublicHolidays/2026/NI` |
| `unFeriadoDentroDelIntervalo`, `losExtremosDelIntervaloCuentan`, `sinCoincidenciasDevuelveUnaListaVacia`, `variosFeriadosEnOrdenDeFecha` | Inicio y fin incluidos, campaña de un día, ninguno y varios en orden |
| `unIntervaloQueAtraviesaDosAniosConsultaAmbos`, `cadaAnioSeConsultaUnaSolaVez`, `unAnioQueFalloNoQuedaEnLaCacheYSeReintenta` | 2026 y 2027 consultados una vez cada uno en cuatro búsquedas; un 503 no se guarda en la caché |
| `lasFechasIncompletasOInvertidasNoConsultan`, `unIntervaloDeMasAniosQueElLimiteNoConsulta` | Sin petición con fechas nulas o invertidas, ni con más de 3 años naturales |
| `soloAvisaDeLosDiasDeDescanso`, `unFeriadoRegionalConservaSusRegiones`, `sinLocalNameUsaElNombreDelServicioSinTraducirlo` | `Observance` y `Authorities` fuera; `global: false` con sus `counties`; sin `global` se decide por `counties` |
| `unErrorHttpEsUnErrorConMensaje`, `unaFallaEnUnoDeLosAniosNoDaUnaRespuestaParcial`, `sinConexionEsUnErrorYNoUnaListaVacia`, `unaRespuestaQueNoLlegaATiempoEsUnError`, `unaRespuestaIlegibleEsUnError` (feriados) | 404, 429, un año que falla de dos, conexión rechazada, tiempo agotado, objeto en lugar de lista, fecha ilegible o ausente y JSON cortado |

## D-VISTA · Búsqueda y feriados en la vista de Campañas, sin Internet

| Campo | Valor |
|---|---|
| Objetivo | Comprobar en la vista real (FXML con su CSS) que las consultas no bloquean la ventana, que una respuesta tardía no altera una ficha que ya cambió y que las coordenadas y los avisos siguen las reglas de D; además, que las 9 regresiones de C2 sigan en verde. |
| Datos | `CampaniasRestControllerTest`: un servicio de campañas y dos clientes REST falsos cuyas respuestas da cada prueba, en el orden que elige. Mientras una consulta espera, la prueba sigue usando la vista en el hilo de JavaFX. |
| Pasos | 1) `.\mvnw.cmd clean verify`. 2) Introducir a propósito cinco defectos en `CampaniasController`, ejecutar las pruebas y restaurar el archivo. |
| Esperado | Todo en verde con el código final; cada defecto introducido hace fallar al menos una prueba. |
| Obtenido | `CampaniasRestControllerTest` 26/26 y `CampaniasControllerTest` 9/9 (C2). Con los cinco defectos juntos: 11 fallos. Solo sin `llenandoFicha`, cuyo fallo quedaba tapado por los otros: 1 fallo (7 revisiones de feriados en lugar de 3). |
| Resultado | Pasa |
| Fecha | 2026-11-30 (UTC−6) |
| Entorno | El de D-CLIENTES, con JavaFX 21.0.6. |
| Autor | Erving Miranda |
| Evidencia | [`evidencias/D-PRUEBAS.txt`](evidencias/D-PRUEBAS.txt) |
| Observaciones | `CampaniasControllerTest` (C2) solo cambió su constructor: pasa clientes falsos que responden vacío al momento, para que la suite no salga a Internet. Sus aserciones no cambiaron. |

| Caso | Qué comprueba |
|---|---|
| Búsqueda | Vacía no consulta; indicador y «Buscar» deshabilitado mientras espera, con la ficha editable; resultados sin selección automática; sin resultados |
| Elección | Lugar, departamento (también la región «Costa Caribe Sur») y coordenadas; otra localidad las sustituye; sin correspondencia, el departamento queda vacío y habilitado |
| Coordenadas | La edición manual las borra; una búsqueda fallida pasa a manual si no había localidad y la conserva si la había; una campaña guardada con o sin coordenadas las mantiene al guardar |
| Concurrencia de localidades | Una búsqueda antigua no reemplaza a la posterior (en los dos órdenes, también si falla); otra campaña, una ficha nueva o cambiar el texto descartan la pendiente |
| Feriados | Aviso con fecha y nombre local; se retira sin coincidencias; error «No fue posible verificar…»; sin consulta con fechas incompletas, invertidas o más de 3 años; un feriado no impide guardar; texto de varios y de regionales |
| Concurrencia de feriados | Una revisión antigua no reemplaza a la actual (también si falla); otra campaña o una ficha nueva la descartan; llenar la ficha revisa una sola vez |

## D-BD · Suite completa contra PostgreSQL desechable

| Campo | Valor |
|---|---|
| Objetivo | Confirmar que D no altera la persistencia de C2 ni la regresión de C1 y A, con las IT activas. |
| Datos | Contenedor Docker `reddonantes-d-prueba` (PostgreSQL 17.12), solo en `127.0.0.1:55434`, creado desde cero con V001–V004, `crear_cuenta_app.sql` (cuenta `rd_prueba`) y S001. TLS con una CA local y `sslmode=verify-full`, sin tocar `JPAUtil`. CA, claves y contraseñas quedaron fuera del repositorio. Nunca se escribió en Supabase. |
| Pasos | `.\mvnw.cmd clean verify -Dtest=*IT,*Test` con `BD_*` y `BD_PRUEBA_*` apuntando a esa base. |
| Esperado | Todas en verde y ninguna omitida. |
| Obtenido | 155/155: las 94 de C2-ESTABILIZACIÓN y las 61 de D. Entre ellas, `CampaniasHospitalesIT` 7/7, que incluye guardar las coordenadas de una localidad (D4). |
| Resultado | Pasa |
| Fecha | 2026-11-30 (UTC−6) |
| Entorno | Windows 11, Docker 29.9.3, Java 21.0.13.1 (Microsoft), Hibernate 6.6.59, pgjdbc 42.7.15. |
| Autor | Erving Miranda |
| Evidencia | [`evidencias/D-PRUEBAS.txt`](evidencias/D-PRUEBAS.txt) |

## D-APIS · Comprobación puntual de los servicios públicos

| Campo | Valor |
|---|---|
| Objetivo | Confirmar antes de implementar que los dos endpoints responden y la forma real de sus respuestas. |
| Datos | Consultas de solo lectura sin datos del proyecto: localidades «León», «Bluefields», «San José de los Remates» y «zzzqqq»; feriados de 2026 y 2027. |
| Pasos | `curl` a los endpoints de [entrega-D.md](arquitectura/entrega-D.md), y a la documentación Swagger de Nager.Date. |
| Esperado | HTTP 200 con los campos que usa la aplicación. |
| Obtenido | Open-Meteo: `admin1` llega como «Departamento de León», «Departamento de Boaco» o «Costa Caribe Sur». Sin coincidencias responde 200 sin `results`. `count=999` responde 400 «Parameter count must be between 1 and 100.». Nager.Date v3: 200 con `api-supported-versions: 3.0`; todos los feriados de NI con `global: true` y `counties: null`; tipos `Public`, `Authorities` y `Observance`; el año 1900 responde 400. El Swagger lista «Community - API V3 (deprecated)» y una V4. |
| Resultado | Pasa |
| Fecha | 2026-11-30 (UTC−6) |
| Entorno | Windows 11, `curl` de Git for Windows. |
| Autor | Erving Miranda |
| Evidencia | — (salidas resumidas aquí; las formas copiadas a las pruebas de D-CLIENTES) |
| Observaciones | Depende de Internet y del estado de los servicios ese día. La fecha de fin de soporte de v3 (31/01/2027) y la falta de `localName` en v4 vienen del encargo de la entrega: no se encontraron en la documentación pública consultada. |

## D-MANUAL · Campañas desde `Launcher` con las APIs reales y sin ellas

| Campo | Valor |
|---|---|
| Objetivo | Usar la búsqueda de localidades y el aviso de feriados como un operador, con la aplicación arrancada desde `Launcher` y conectada a la base: resultados reales, correspondencia de departamentos, feriados reales, guardado, reapertura, tamaños y trabajo sin Internet. |
| Datos | La base de D-BD, recreada con S001 justo antes. Ejecución 1: Open-Meteo y Nager.Date reales. Ejecución 2: la JVM con `-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=9`, un proxy cerrado, para que fallen solo las APIs. |
| Pasos | Programa temporal fuera del repositorio que llama a `Launcher.main()` y maneja la ventana con `javafx.scene.robot.Robot`, es decir, con el ratón y el teclado del sistema. El texto se escribe con Ctrl+A y Ctrl+V, y Tab confirma las fechas. Ver tabla. |
| Esperado | Ver tabla. |
| Obtenido | Ejecución 1: 17/17. Ejecución 2: 3/3. En PostgreSQL, la campaña de la ejecución 1 quedó con `12.435270, -86.878620` y la de la 2 sin coordenadas. |
| Resultado | Pasa, con lo pendiente que se indica abajo |
| Fecha | 2026-11-30 (UTC−6) |
| Entorno | Windows 11 con escalado de pantalla fraccionario, Java 21.0.13.1 (Microsoft), JavaFX 21.0.6. |
| Autor | Erving Miranda |
| Evidencia | [`evidencias/D-MANUAL.txt`](evidencias/D-MANUAL.txt) y las capturas `D-campanias-*.png` |
| Observaciones | Las ejecuciones anteriores se detuvieron por fallos del propio programa de recorrido, no de la aplicación: esperaba en el hilo de JavaFX desde ese mismo hilo, y buscó un desplegable antes de que se abriera. Además, una expectativa estaba mal planteada: N0 contaba también las campañas que habían creado las IT. Se corrigió el programa y se recreó la base antes de las ejecuciones registradas. A 1024 × 640 la escena mide 1009,3 × 602,7 por el escalado, como en C2. **Pendiente:** el mismo recorrido hecho por una persona, y la ayuda emergente con las coordenadas, que no aparece en las capturas de escena. |

| Caso | Acción | Esperado | Obtenido |
|---|---|---|---|
| N0 | Campañas | Las 3 campañas de S001 y 17 departamentos | Igual |
| E1–E2 | Abrir «Campaña de fin de año de demostración» (06–13/12/2026, sin coordenadas) | Lugar y departamento bloqueados, casilla manual desmarcada y «⚠ El 08/12/2026 es feriado: Día de la Purísima Concepción.» | Igual |
| L1 | «+ Nueva campaña» y «Buscar» sin texto | «Escriba un municipio o un departamento para buscar.», sin indicador | Igual |
| L2 | Buscar «León» | Indicador y «Buscar» deshabilitado; resultados sin ninguno elegido | 3 resultados; el hilo de JavaFX respondió en 0 ms durante la consulta |
| L3 | Clic en «León · León» | Lugar León, departamento León (desde «Departamento de León»), bloqueados | Igual ([captura](evidencias/D-campanias-1200.png)) |
| L4 | Buscar y elegir «Bluefields» | Departamento Costa Caribe Sur | Igual |
| L5 | Buscar «zzzqqq» | «No se encontraron localidades con ese nombre.» y la localidad elegida se conserva | Igual ([captura](evidencias/D-campanias-sin-resultados.png)) |
| L6 | Buscar y elegir «San José de los Remates» | Departamento Boaco | Igual |
| F1 | Elegir «León», inicio 07/12/2026 y fin 09/12/2026 | «⚠ El 08/12/2026 es feriado: Día de la Purísima Concepción.» | Igual |
| F2 | 10/12/2026–11/12/2026 | Se retira el aviso | Igual |
| F3 | 20/12/2026–05/01/2027 | Navidad y Año Nuevo, sin «Fin de Año» (`Observance`) | Igual ([captura](evidencias/D-campanias-feriados-dos-anios.png)) |
| F4 | 25/12/2026–25/12/2026 | «⚠ El 25/12/2026 es feriado: Navidad.» | Igual |
| F5 | 01/01/2026–01/01/2030 | «No se revisaron los feriados: el intervalo abarca más de 3 años…» | Igual |
| G1 | 08/12/2026, nombre, meta 30, Planificada y Guardar | Se guarda pese al aviso | Igual ([captura](evidencias/D-campanias-guardada.png)); en PostgreSQL, `12.435270, -86.878620` |
| G2 | Otra fila y volver a la guardada | León, León, casilla manual desmarcada | Igual |
| T1 | Buscar «León» y ventana a 1024 × 640 | Búsqueda, resultados y aviso caben; la ficha se desplaza | Igual ([captura](evidencias/D-campanias-1024.png)) |
| O1 | Sin las APIs: buscar «León» | «No se pudo completar la consulta al servicio de localidades. Revise la conexión a Internet. Escriba el lugar y el departamento a mano.», con la edición manual activada | Igual |
| O2 | Lugar y Masaya a mano; 07/12/2026–09/12/2026 | «No fue posible verificar los feriados. …», no un aviso vacío | Igual ([captura](evidencias/D-campanias-sin-internet.png)) |
| O3 | Nombre, meta, estado y Guardar | Se guarda sin coordenadas | Igual; en PostgreSQL, latitud y longitud NULL |

## Entrega E · Donaciones y generación de unidades (`feature/donaciones`)

- **Autor:** Moisés Valle
- **Entorno:** Fedora Kinoite, Java 21.0.13.1, PostgreSQL 19.0 local desechable (`TLS verify-full`) y verificación visual de lectura contra Supabase.
- **Evidencia:** `docs/evidencias/E-T03.txt`

| ID | Caso | Datos de entrada | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|---|
| E-UNITARIAS | Reglas simuladas de aptitud y caducidad (`DonacionServiceTest`) | Donante activo/inactivo, impedimento vigente, edades límite (17, 18, 65, 66), intervalos 3m (M) / 4m (F), vencimientos (+42d, +365d, +5d) | 7 pruebas unitarias en verde | 7/7 pruebas ejecutadas sin fallos (`103/103` en suite completa) | Pasa |
| E-T03 | Registro atómico de donación y unidades (`DonacionesT03IT`) | Donante apto generado dinámicamente, componentes `GLOBULOS_ROJOS` y `PLAQUETAS` | Guarda donación y 2 unidades con vencimientos calculados en la misma transacción | Donación y 2 unidades persistidas con fechas exactas | Pasa |
| E-S1 | Concurrencia: dos registros simultáneos del mismo donante (`DonacionesT03IT`) | Dos hilos ejecutando `DonacionService.registrar` simultáneamente para el mismo donante | Solo una transacción confirma; la segunda espera el bloqueo `FOR UPDATE`, falla aptitud y revierte | 1 confirmación y 1 `ConflictoException`; 1 donación y 1 unidad en BD | Pasa |
| E-UI | Verificación visual de aptitud e historial en `Donaciones` y `Donantes` | Cédulas `001-150390-0001A` (última donación `20/10/2026`) y `401-140301-0009J` (impedimento hasta `19/12/2026`) | Muestra historial real, motivos exactos de no aptitud y bloquea registro | Historial cargado y ambos casos marcados `No apto` con detalle exacto | Pasa |

## Entrega E · Correcciones del PR #7

- **Autor:** Erving Miranda, sobre el trabajo de Moisés Valle (`85aea39`).
- **Entorno:** Windows 11, Java 21.0.13.1 (Microsoft), Hibernate 6.6.59, pgjdbc 42.7.15, JavaFX 21.0.6. PostgreSQL 18.3 local desechable (`initdb`, solo `localhost:55432`, `lc_messages = 'C'`), TLS `verify-full` con una CA local de prueba, con V001–V004, `crear_cuenta_app.sql` (`rd_prueba`) y S001. Nunca se escribió en Supabase.
- **Fecha:** 2026-12-01 (UTC−6).
- **Evidencia:** [`evidencias/E-CORRECCIONES.txt`](evidencias/E-CORRECCIONES.txt)

| ID | Caso | Cómo | Esperado | Obtenido | Estado |
|---|---|---|---|---|---|
| E-C1 | Respuestas antiguas en Donaciones | `DonacionesControllerTest` (6): cédula cambiada durante la consulta, dos consultas que terminan en orden inverso, fecha cambiada durante la consulta, fechas futura/vacía/incompleta, errores obsoletos y fallo al guardar. Las respuestas las controla la prueba con `CompletableFuture`. | Solo la consulta vigente actualiza ficha, avisos y botón; Registrar usa el id del donante vigente; el indicador sigue visible mientras quede una tarea; el formulario conserva lo escrito | 6/6. Contra el controlador de `85aea39` fallan 5 (la sexta es guarda de regresión) | Pasa |
| E-C2 | Aptitud de la tabla de Donantes | `DonanteServiceAptitudTest` (4): sin historial, donación reciente, intervalo cumplido, 3 meses hombre/mujer, tabla = ficha y una sola consulta por lote. `DonanteDAOIT.leeLasUltimasDonacionesDeVariosDonantesEnUnaConsulta` contra la base. | Misma aptitud en tabla y ficha, con la última donación de `v_donante_ultima_donacion` | 4/4 y 1/1. Con la última donación forzada a `null` (lo de antes) fallan 3 de 4 | Pasa |
| E-C3 | Guarda de las pruebas que escriben | `BaseDesechableTest` (3) y `DonacionesT03IT` con entornos dudosos | Solo `localhost`/`127.0.0.1` exactos, sin parámetros que cambien el host, y `BD_PRUEBA_URL` declarando la misma base; si no, T03/S1 se omiten | 3/3. Sin `BD_PRUEBA_URL`, con host remoto y `ApplicationName=localhost`, y con `?host=` remoto: 3/3 omitidas | Pasa |
| E-C4 | Reversión completa de T03 | `DonacionesT03IT.t03SiLaBaseRechazaUnaUnidadNoQuedaNiLaDonacionNiSusUnidades` | La segunda unidad de plasma viola `uq_unidad_donacion_componente` (`23505`) con la donación y otra unidad ya insertadas; después no existen ni la donación ni ninguna unidad | La donación tuvo id dentro de la transacción y no existe al releer; mismos totales de donaciones y unidades | Pasa |
| E-SUITE | Suite completa | `.\mvnw.cmd clean verify "-Dtest=*IT,*Test"` contra la base local | Todo en verde | 118 pruebas, 0 fallos, 0 omitidas (103 de Moisés + 15 nuevas) | Pasa |
| E-RECORRIDO | Búsqueda, cambio de fecha, registro e historial | Programa de prueba temporal con las vistas y servicios reales contra la base local | Tabla y ficha coinciden; la fecha cambiada en vuelo no deja una aptitud de otra fecha; tras registrar, historial y aptitud actualizados | 20/20 filas coinciden antes y después de registrar; ver evidencia | Pasa |

Observaciones:

- T03 y S1 ahora exigen `BD_PRUEBA_URL` además de `BD_URL`, las dos hacia la misma base local (convención de `DonantesConflictoIT`). pgjdbc acepta `?host=` y `?PGHOST=` como host real; `DonantesConflictoIT` y `CampaniasHospitalesIT` todavía usan una expresión que los deja pasar y conviene llevarlas a `BaseDesechable`.
- Las pruebas que leen el nombre de una restricción necesitan el servidor en inglés (`lc_messages = 'C'`): Hibernate lo extrae del texto del mensaje. Con un clúster en español fallaron 3.
- **Pendiente:** el recorrido con ratón y teclado desde la ventana de `Launcher`. La aplicación arrancó contra la base local, pero la herramienta de escritorio no pudo darle el foco.

## D+E · Integración de la entrega E en la rama de D (PR #6)

- **Autor:** André Guido.
- **Fecha:** 2026-12-01 (UTC−6).
- **Qué cambió:** merge normal de `develop` (`1083889`, con E) en `feature/integraciones-rest-campanias`. Conflictos en `DonantesController` (se conservan la tarea con indicador y la ficha en conflicto de D, y la aptitud por lote de E) y en este archivo. `DonantesControllerTest` sobrescribe `evaluarAptitudes` en su servicio falso. `DonantesConflictoIT` y `CampaniasHospitalesIT` pasan a `BaseDesechable` (nuevo `esLocal` para una sola URL).
- **Entornos:**
  - Windows 11 (equipo de André), Java 21.0.13.1 (Microsoft), JavaFX 21.0.6, Maven desde IntelliJ.
  - Ubuntu 24.04, OpenJDK 21.0.13.1, Maven 3.9.11 sin conexión. PostgreSQL 16.15 local desechable (`initdb`, solo `localhost:55432`, `lc_messages = 'C'`), TLS `verify-full` con una CA local, V001–V005, `crear_cuenta_app.sql` (`rd_prueba`) y S001. Nunca se escribió en Supabase.
- **Evidencia:** [`evidencias/DE-INTEGRACION.txt`](evidencias/DE-INTEGRACION.txt)

| ID | Caso | Cómo | Esperado | Obtenido | Estado |
|---|---|---|---|---|---|
| DE-SUITE | Suite sin base, con las vistas JavaFX | `clean` y `verify` desde IntelliJ en Windows | Todo en verde | 156 pruebas, 0 fallos, 0 omitidas | Pasa |
| DE-IT | Integración de A–E contra la base desechable | `test '-Dtest=*IT,*Test,!*ControllerTest'` con `BD_*` y `BD_PRUEBA_*` hacia la misma base local. Las vistas se excluyen porque necesitan Windows (DE-SUITE) | Todo en verde y ninguna omitida | 141/141: `DonanteDAOIT` 7, `ConexionSupabaseIT` 3, `DonantesT01IT` 5, `CampaniasHospitalesIT` 11, `DonantesConflictoIT` 2 y `DonacionesT03IT` 3, más las unitarias, entre ellas las de los dos clientes REST | Pasa |
| DE-GUARDA | Escrituras con una URL que redirige | `BD_PRUEBA_URL` con `?host=db.ejemplo.supabase.co`, y después sin `BD_PRUEBA_URL` | Ninguna prueba escribe | Con `?host=`: `CampaniasHospitalesIT` 10 de 11 omitidas (solo corre la de lectura), T03/S1 3/3 omitidas y `DonantesConflictoIT` se detiene antes de conectar. Sin `BD_PRUEBA_URL`: 15 de 16 omitidas | Pasa |
| DE-V005 | V005 en Supabase | El 30 nov, en el SQL Editor con el rol de migración: comprobación previa, respaldo de `campania` y `hospital` en JSON (fuera del repositorio), V005 y comprobación posterior | Sin nombres equivalentes; columnas, triggers, función e índice; mismas filas | 0 nombres repetidos; 3 campañas y 4 hospitales antes y después, todos con `version` 0; índice único y válido | Pasa |
| DE-LAUNCHER | Arranque contra Supabase, solo lectura | `Launcher` en Windows; Inicio, Donantes, Donaciones, Campañas y Hospitales | Hibernate valida el esquema con `version` y las vistas cargan | Sin errores de esquema. La tabla de Donantes muestra la aptitud de E y coincide con la ficha (441-120688-0005E: «No apto», apto desde el 20/03/2027). No se guardó nada | Pasa |

Observaciones:

- Las 10 pruebas de escritura de `CampaniasHospitalesIT` ahora exigen también `BD_PRUEBA_URL` hacia la misma base, como T03 y S1. Sin ella se omiten.
- Guardar y reabrir una campaña con localidad, y el conflicto entre dos ventanas, quedaron probados en DE-MANUAL.

## DE-MANUAL · Guardar, reabrir y conflicto en Campañas contra una base desechable

- **Autor:** André Guido.
- **Fecha:** 2026-12-01 (UTC−6), sobre `6bada31`.
- **Entorno:** Windows 11 (equipo de André), Java 21.0.13.1 (Microsoft), JavaFX 21.0.6. PostgreSQL 18.7 local desechable, aparte del instalado: solo `localhost:55432`, TLS `verify-full` con una CA de prueba, V001–V005, `crear_cuenta_app.sql` (`rd_operador1` y `rd_operador2`) y S001 desde la rama. Open-Meteo real. Nunca se escribió en Supabase.
- **Aplicación:** dos instancias con `mvnw.cmd javafx:run` (`RedDonantesApplication`, la misma que abre `Launcher`), una por cuenta. Las fechas de las campañas de S001 confirman que las dos leían la base desechable.
- **Evidencia:** [`evidencias/DE-MANUAL.txt`](evidencias/DE-MANUAL.txt) y las capturas `DE-campanias-*.png`

| ID | Caso | Pasos | Esperado | Obtenido | Estado |
|---|---|---|---|---|---|
| M1 | Guardar con localidad | Ventana 2: campaña nueva, «Buscar localidad» = León, elegir «León · León», 15–16/12/2026, meta 30, Planificada, Guardar | Lugar, departamento y coordenadas desde Open-Meteo; la campaña aparece en la tabla | Lugar y departamento León ([localidad](evidencias/DE-campanias-localidad.png)); fila «Prueba D+E con localidad · León · León» y ficha en edición ([guardada](evidencias/DE-campanias-guardada.png)) | Pasa |
| M2 | Reabrir en la misma ventana | Inicio → Campañas → clic en la fila | Ficha con los datos guardados | Igual a lo guardado | Pasa |
| M3 | Reabrir en otra sesión | Ventana 1 (otra cuenta): Campañas → clic en la fila | Mismos datos | Igual ([otra sesión](evidencias/DE-campanias-otra-sesion.png)) | Pasa |
| M4 | Primer guardado | Ventana 1: meta 30 → 45, Guardar y reabrir | Se guarda | Meta 45 al reabrir | Pasa |
| M5 | Conflicto | Ventana 2, con la ficha abierta antes de M4: nombre y meta 50, Guardar | No sobrescribe M4, avisa y conserva el borrador | «Otro operador modificó la campaña después de abrir la ficha. Se conserva el borrador…»; el borrador sigue en la ficha y Guardar queda deshabilitado ([conflicto](evidencias/DE-campanias-conflicto.png)) | Pasa |
| M6 | Ficha actual | Ventana 2: clic en la fila | Abre la versión guardada | Nombre original y meta 45 ([ficha actual](evidencias/DE-campanias-ficha-actual.png)) | Pasa |
| M7 | Base después de M6 | `psql` con el rol `postgres` | Coordenadas guardadas; meta 45; versión 1 | id 4: León/León, 12.435270, −86.878620, 2026-12-15 a 2026-12-16, meta 45, PLANIFICADA, versión 1. Las campañas de S001 siguen en versión 0 | Pasa |

## F1 · T04, T07 y S3 · Inventario y descartes

- **Fecha** 2026-12-01 (UTC−6).
- **Entorno** Windows 11, Microsoft OpenJDK 21.0.13.1, JavaFX 21.0.6, Maven Wrapper 3.8.5 y PostgreSQL 18.3 local desechable. Se aplicaron V001–V005 y S001 al clúster local con TLS `verify-full`. Se usó una cuenta con `reddonantes_app`, `lc_messages = 'C'` y una base con locale `C.UTF-8` para la suite completa.
- **Guardas** Para T04/T07/S3, `BaseDesechable` exige que `BD_URL` y `BD_PRUEBA_URL` identifiquen la misma base local. Las pruebas de integración y las capturas se hicieron en bases separadas. Toda escritura fue local.

| Caso | Cómo | Resultado |
|---|---|---|
| F1-SUITE | `.\mvnw.cmd clean verify` sin variables de BD | 166 pruebas, 0 fallos, 0 errores, 0 omitidas. Incluye 3 de servicio y 7 del controlador de Inventario. |
| F1-LOCAL | `.\mvnw.cmd '-Dtest=*Test,*IT' test` con las dos URL locales | 204 pruebas, 0 fallos, 0 errores, 0 omitidas. Incluye las 7 de PostgreSQL de F1. |
| T04 | Descartar una unidad vigente y otra vencida, rechazar asignada, descartada e ID ausente, y forzar un motivo inválido en el DAO | Fecha y motivo persistidos. Rechazos sin cambios. El rollback conserva el estado anterior. Origen, donaciones y saldos coinciden antes y después de descartar. |
| T07 | Vencimiento de ayer, hoy, +1, +7 y +8. Consulta persistida por componente | Días con signo y frontera inclusiva. Las vencidas disponibles y los destinos terminales salen de las existencias elegibles. Los empates se ordenan por ID. |
| S3 | Dos descartes y dos órdenes de asignación/descarte en PostgreSQL | `pg_blocking_pids` confirmó la espera. Hubo un solo descarte entre dos intentos. Si asignó primero la otra sesión, F1 informó el nuevo destino. Si descartó primero F1, el trigger rechazó la asignación y se conservó el saldo. |
| F1-SQL | P001 y P002, ejecutados con psql y `ON_ERROR_STOP=1` | Los dos scripts devolvieron código 0 y revirtieron su transacción. Se comprobaron coherencia, destinos terminales, permisos y límites de asignación. |
| F1-VISTA | FXML individual y navegación desde `Launcher`, con ratón y teclado (JavaFX Robot) a 1200 × 700 y 1024 × 640 | 23 filas locales antes del descarte. Cuatro filtros combinados, indicador, estado vacío, selección, validación del motivo, Enter acotado, descarte, limpieza y reintento. Apagar y reiniciar PostgreSQL mostró el aviso y permitió recuperar los datos. |

Evidencias en [registro de ejecución](evidencias/F1-T04-T07-S3.txt) y capturas de [vista individual](evidencias/F1-inventario-individual.png), [Launcher a 1200 × 700](evidencias/F1-inventario-1200.png), [filtros y validación a 1024 × 640](evidencias/F1-inventario-1024.png), [descarte confirmado](evidencias/F1-inventario-descarte.png), [desconexión](evidencias/F1-inventario-sin-conexion.png) y [reintento](evidencias/F1-inventario-reintento.png).

La asignación usada en S3 fue SQL desde otra sesión con la cuenta de aplicación. La prueba cruzada con el servicio de solicitudes se hará en F2. Los indicadores de Inicio y los contadores de la navegación quedan para H.

### F1 · Recuperación del borrador de descarte

- **Fecha y entorno** 1 de diciembre de 2026. Windows 11, Microsoft OpenJDK 21.0.13.1, JavaFX 21.0.6 y PostgreSQL 18.3 desechable con V001–V005, S001 y TLS `verify-full` en localhost. La suite y la ventana usaron bases separadas. Todas las escrituras fueron locales.
- **Regresiones JavaFX** `InventarioControllerTest` comprueba que se conserva el motivo durante un corte y hasta recuperar la conexión. Si la lectura devuelve `DESCARTADA`, se muestra el motivo persistido, que puede diferir del borrador. Si devuelve `DISPONIBLE`, se recupera el texto exacto. Una recarga fallida conserva el borrador aunque un filtro oculte la unidad al recuperarse. Cambiar de unidad lo limpia. Con una respuesta pendiente, volver a la vista o pulsar los botones no inicia otra operación. Si el destino leído es `ASIGNADA`, se muestra incluso con la fila filtrada y el descarte sigue bloqueado. Los casos de conexión se controlan con futuros del servicio falso.

| Comprobación | Aprobadas | Fallidas | Errores | Omitidas |
| --- | ---: | ---: | ---: | ---: |
| Controlador y servicio de Inventario antes de corregir | 9 | 4 | 0 | 0 |
| Controlador y servicio después de corregir | 13 | 0 | 0 | 0 |
| `.\mvnw.cmd clean verify` sin variables de BD | 169 | 0 | 0 | 0 |
| `.\mvnw.cmd '-Dtest=*Test,*IT' test` en PostgreSQL local | 207 | 0 | 0 | 0 |
| `InventarioT04T07IT` dentro de la suite local | 7 | 0 | 0 | 0 |

- **T04, T07 y S3** La suite confirmó filtros y conteos, descarte solo de disponibles, fecha y motivo persistidos y rechazo ante un cambio de destino. Confirmó los límites de caducidad (ayer, hoy, +1, +7 y +8), «Vence hoy» y el orden por vencimiento e ID sin cambiar el destino de las unidades vencidas. Las carreras de PostgreSQL confirmaron una sola transición, con conflicto para el descarte que pierde y sin consumo de saldo para la asignación rechazada.
- **Recorrido con `Launcher` y JavaFX Robot** Con un descarte real de U-001 en espera por un bloqueo de fila, se cortó su sesión de PostgreSQL. La tabla quedó vacía, el motivo visible y la acción bloqueada. «Reintentar» leyó U-001 todavía disponible y conservó el motivo. El descarte se aplicó únicamente al pulsar de nuevo el botón. Una conexión independiente confirmó destino, fecha y motivo. En U-002 se apagó PostgreSQL antes de volver a Inventario. La recarga fallida conservó el motivo, el reinicio y reintento lo recuperaron y elegir U-003 limpió el campo. El escenario de confirmación sin respuesta al cliente se verificó con el servicio falso.
- **Capturas del recorrido** [Borrador y acción bloqueada tras el corte](evidencias/F1-borrador-desconexion.png) y [borrador recuperado al confirmar la disponibilidad](evidencias/F1-borrador-recuperado.png).

## F2 · T05, T06, S2, S3 y S4 · Solicitudes hospitalarias

- **Fecha** 2026-12-01 (UTC−6). Autor: Víctor Alcocer. Rama `feature/solicitudes`.
- **Entorno** Windows 11, Eclipse Temurin 21.0.10, JavaFX 21.0.6 y Maven Wrapper, más un clúster PostgreSQL 18.4 creado con initdb solo para F2. El clúster escucha solo en `localhost:55432`, usa TLS `verify-full` con una CA local, mensajes en `C` y bases `C.UTF-8`. Tiene V001–V005 y S001, y la cuenta `rd_prueba` creada con `sql/admin/crear_cuenta_app.sql`: pertenece a `reddonantes_app`, no tiene DELETE y usa `lock_timeout` de 5 s. Las pruebas y el recorrido usaron bases separadas (`reddonantes_prueba` y `reddonantes_vista`). No se escribió en Supabase.
- **Guardas** Las pruebas de PostgreSQL de F2 usan `BaseDesechable`: se omiten si `BD_URL` y `BD_PRUEBA_URL` no apuntan a la misma base local.
- **Reglas usadas** Aptitud de E (`DonacionService.evaluarAptitud`) y existencias de F1 (`InventarioService.listarElegibles`), sin duplicarlas. La matriz ABO/Rh es provisional y está pendiente de validar con el docente (ver más abajo).

| Comprobación | Aprobadas | Fallidas | Errores | Omitidas |
| --- | ---: | ---: | ---: | ---: |
| Línea base antes de F2 (`develop` 2f6b65d) en el mismo clúster | 207 | 0 | 0 | 0 |
| `.\mvnw.cmd clean verify` sin variables de BD | 196 | 0 | 0 | 0 |
| `.\mvnw.cmd '-Dtest=*Test,*IT' test` en PostgreSQL local | 247 | 0 | 0 | 0 |
| `CompatibilidadTest` · `SolicitudServiceTest` · `SolicitudesControllerTest` | 4 · 14 · 9 | 0 | 0 | 0 |
| `SolicitudesT05T06IT` · `SolicitudesConcurrenciaIT` | 7 · 6 | 0 | 0 | 0 |

| Caso | Cómo | Resultado |
|---|---|---|
| T05 | Solicitud O− de 3: asignar 1, pedir 3 con saldo 2 y asignar 2 | PENDIENTE 0/3 → PARCIAL 1/2 → rechazo «solo le faltan 2» sin cambios → COMPLETA 3/0. Cada unidad conserva su fecha de asignación en el historial. |
| T05 | Una unidad válida junto a otra A−, O+, vencida, de plasma, descartada, asignada a otra solicitud o inexistente | Las siete se rechazan con el motivo y «No se asignó ninguna unidad». La válida sigue DISPONIBLE y el saldo no cambia. La que vence hoy sí se asigna. |
| T05 | Registro con datos inválidos y con un hospital inactivo | Mensaje por campo. El hospital inactivo se rechaza y no aparece en la lista. Las observaciones se guardan recortadas o vacías. |
| T06 y T07 | Plaquetas A− con unidades A−, O−, B−, A+, de plasma, vencidas, que vencen hoy y empatadas | Solo A− y O− vigentes, por vencimiento y luego por ID. Se preseleccionan las que cubren el saldo. |
| T06 | Plasma B+ | Propone B− y AB+. Rechaza O+. |
| T06 | Candidatos para B− con 12 donantes ficticios | Aptos del departamento del hospital primero (O−, B− justo a los 3 meses, 18 años) y después los demás (B−, O− con el impedimento vencido ayer). Excluidos: mujer a la que le falta un día para los 4 meses, impedimento hasta hoy, inactivo, 17 y 66 años, A− y B+. |
| T06 | Solicitud normal y solicitud urgente que el inventario cubre | No se consultan candidatos y se explica el motivo. |
| S2 | Dos solicitudes confirman la misma unidad desde dos hilos | Una confirma y la otra recibe «ya fue asignada a otra solicitud» y revierte. La unidad tiene una sola solicitud y una sola fecha. |
| S3 | Asignación y descarte de F1 sobre la misma unidad, en los dos órdenes | Solo una transición. Si gana la asignación, el descarte responde «ya está asignada». Si gana el descarte, la asignación de dos unidades revierte entera y explica «fue descartada». |
| S4 | Solicitud de 3 con 2 asignadas y dos unidades distintas a la vez | Esperan en fila en el bloqueo de la solicitud. Quedan exactamente 3 asignadas y saldo 0. La otra operación responde «ya está completa» y su unidad sigue DISPONIBLE. |
| Barreras | DAO sin la revalidación del servicio | `tg_unidad_proteger_destino`, `fk_unidad_solicitud`, `ck_unidad_destino_coherente` y `tg_unidad_controlar_saldo` se traducen a conflictos comprensibles, sin cambiar el saldo. El `lock_timeout` de 5 s (55P03) se informa como otra operación en curso. |
| F2-VISTA | FXML individual y ventana real de `RedDonantesApplication` a 1200 × 700 y 1024 × 640, con la base `reddonantes_vista` | Lista, detalle, historial, propuesta preseleccionada, candidatos, asignación 1 + 2, validación, conflicto, caída de PostgreSQL y reintento. Un segundo clic en Confirmar y Enter en la tabla de propuestas no asignan nada. Tab recorre la lista, las propuestas, los botones y los candidatos en orden visual. |
| F2-LAUNCHER | `Launcher` con `--module-path`, 20 s | Abre sin excepciones. |

Evidencias en el [registro de ejecución](evidencias/F2-T05-T06-S2-S4.txt) y en las capturas de [vista individual](evidencias/F2-solicitudes-individual.png), [1200 × 700](evidencias/F2-solicitudes-1200.png), [candidatos](evidencias/F2-solicitudes-candidatos.png), [asignación](evidencias/F2-solicitudes-asignacion.png), [validación a 1024 × 640](evidencias/F2-solicitudes-validacion-1024.png), [registro a 1024 × 640](evidencias/F2-solicitudes-1024.png), [atención parcial](evidencias/F2-solicitudes-parcial.png), [solicitud completa](evidencias/F2-solicitudes-completa.png), [conflicto](evidencias/F2-solicitudes-conflicto.png), [sin conexión](evidencias/F2-solicitudes-sin-conexion.png) y [reintento](evidencias/F2-solicitudes-reintento.png).

### F2 · Decisiones provisionales y pendientes

- **Matriz ABO/Rh provisional, pendiente de validar con el docente.** No estaba documentada en el proyecto (entrega A, supuesto 7). Víctor aprobó como provisional esta propuesta el 1 de diciembre de 2026. Está definida solo en `Compatibilidad` y `CompatibilidadTest` comprueba las 192 combinaciones.
  - Glóbulos rojos: O ← O · A ← A, O · B ← B, O · AB ← todos. Un receptor Rh− solo recibe Rh−.
  - Plaquetas: la misma regla que glóbulos rojos (opción a).
  - Plasma: O ← todos · A ← A, AB · B ← B, AB · AB ← AB. Sin Rh.
- **Umbral de «Por vencer» por componente.** Regla aprobada por el docente: 2 días para plaquetas, 7 para glóbulos rojos y 30 para plasma. Desde el PR de avisos por componente la aplican Inventario, Inicio, el contador lateral y el informe PDF (`InventarioService.diasDeAviso`). F2 no usa ese umbral: solo exige que la unidad no esté vencida.
- **Elegibilidad.** La unidad es elegible todo el día de su vencimiento, con la fecha civil de `America/Managua`.
- **Inactividad de candidatos.** Solo se excluye `activo = false`. Falta definir si también cuenta el tiempo sin donar.
- **Proximidad entre departamentos.** No está definida. Solo se separan los del departamento del hospital y los demás.
- **Sin verificar.** Abrir y guardar `solicitudes-view.fxml` en el Scene Builder de IntelliJ y la prueba de nivel 2 con dos `Launcher` a la vez. El conflicto de la vista se provocó con una transacción independiente del mismo proceso.

## Mejoras post-defensa de Flevia

### Búsquedas y recargas

- **Donaciones** consulta PostgreSQL por cédula y fecha. **Donantes** consulta PostgreSQL por filtros y mantiene la espera de 350 ms al escribir el nombre. **Campañas** usa HTTPS con Open-Meteo para buscar localidades. Cambiar el texto de localidad o la cédula descarta el resultado en curso. Enter permite solicitar el nuevo valor mientras el botón «Buscar» está ocupado.
- Las búsquedas conservan una sola operación activa y, si cambian los criterios, una solicitud pendiente con los últimos criterios confirmados. La respuesta anterior se descarta. Un reintento posterior vuelve a leer el origen. El botón y su indicador se recuperan al terminar.
- Los filtros de Campañas, Hospitales, Inventario y Solicitudes trabajan sobre sus listas cargadas. Las verificaciones de feriados de Campañas usan Nager.Date por HTTPS. El detalle de Solicitudes, su consulta de candidatos y los reintentos de conexión hacen lecturas independientes. Se conservan las recargas de los módulos tras escrituras y la protección de Inventario durante el descarte y su recarga.
- `DonacionesControllerTest`, `DonantesControllerTest` y `CampaniasRestControllerTest` usan servicios falsos para medir llamadas y controlar el orden de las respuestas. Cubren 50 repeticiones de clic y Enter, cambios rápidos, un fallo de red, cancelación y recarga del historial tras registrar la donación.

### Vista previa de informes

Los tres informes generan un `InformePreparado` mediante JasperReports. PDFBox 3.0.8 rasteriza una página a la vez a partir de esos mismos bytes. La preparación, el renderizado y la escritura se ejecutan fuera del hilo de JavaFX. El visor permite navegar, ajustar el zoom y cancelar. En Inventario, «Volver a parámetros» conserva los filtros elegidos y una nueva confirmación prepara otro documento. Si cambia el donante o el número de donación durante la preparación, se descarta el resultado previo.

«Guardar PDF» abre el selector de Windows y escribe el informe que se está viendo. Cancelar el selector devuelve al visor. Un error de escritura permite elegir otro destino. El renderizador usa memoria. El guardado usa el temporal atómico de `InformeService.guardar`.

`InformesPdfControllerTest` combina un servicio de informes controlado con el visor real de JavaFX. Verifica navegación de dos páginas, cambio de parámetros, un documento sin unidades, PDF ilegible, cancelación, reintento de escritura y lectura de los mismos bytes guardados. `InformesT08IT` contrasta los tres informes reales y sus registros, parámetros y totales contra PostgreSQL.

### Inicio y navegación lateral

| Indicador | Qué cuenta |
| --- | --- |
| Donantes activos | Registros de donantes con el indicador `activo`. |
| Unidades elegibles | Unidades de cualquier componente con destino `DISPONIBLE` cuya fecha de vencimiento es hoy o posterior. |
| Vencidas sin descartar | Unidades con destino `DISPONIBLE` y vencimiento anterior a hoy: siguen en inventario hasta que se descarten. |
| Glóbulos rojos elegibles por grupo | Solo glóbulos rojos elegibles, por grupo ABO/Rh. Un grupo en 0 se resalta en rojo; no hay umbral de existencia baja aprobado. |
| Por vencer y contador de Inventario | Disponibles con vencimiento desde hoy hasta hoy + 2 (plaquetas), + 7 (glóbulos rojos) o + 30 (plasma), inclusive, con fecha de referencia de Managua. La tabla muestra las primeras 20 por vencimiento e ID. |
| Urgentes con saldo | Solicitudes urgentes con saldo mayor que cero en `v_solicitud_saldo`, incluidas las parciales. La lista muestra hasta 20 por fecha e ID y señala las unidades pendientes de cada solicitud. |
| Contador de Solicitudes | Solicitudes urgentes y normales con saldo mayor que cero en la misma vista. |

Los totales agregados y las listas se leen en segundo plano desde una sola transacción con una instantánea coherente. Se actualizan al iniciar, al pulsar «Actualizar», al volver a Inicio si ha pasado un minuto o cambió la fecha y al confirmar altas, ediciones o bajas de donantes, donaciones, descartes, solicitudes o asignaciones. La navegación rápida reutiliza el resumen. Durante la carga o ante un fallo se muestra «—». Tras una lectura exitosa, una base vacía muestra ceros y listas vacías.

Al cambiar de módulo, la vista entra con un fundido de 180 ms y sube 8 px, y los totales y la cuadrícula de Inicio aparecen con un fundido de 250 ms (`ui/Animaciones`); si se cambia otra vez antes de que termine, la animación se reinicia y la vista queda opaca y en su sitio. Con la ventana ya visible, un hilo de baja prioridad compila las tres plantillas JRXML (`MotorInformes.precompilar()`) en una caché compartida por todos los módulos: en Supabase, el primer PDF de Inventario bajó de unos 4,2 s a 2,2 s, y el segundo tarda 0,4 s.

`InicioControllerTest` controla la respuesta tardía, la desconexión, el reintento y la navegación. `InicioIT` parte de una base vacía, compara el resumen con SQL independiente y con Inventario y Solicitudes, y cubre ayer, hoy, +7 y +8 días, los límites de plaquetas (+2 y +3) y de plasma (+30 y +31), unidades disponibles, asignadas y descartadas, solicitudes normales y urgentes, el paso de pendiente a parcial y completa y la actualización después de una donación.

### Comandos y evidencias

Ejecutar las integraciones sobre PostgreSQL local desechable con V001–V005 y una cuenta de aplicación. Usar una base con S001 y configuración regional `C.UTF-8` para la suite general, y una base independiente sin semilla para `InicioIT`. En ambas, `BD_URL` y `BD_PRUEBA_URL` deben apuntar a la misma base local con TLS y `verify-full`.

```powershell
.\mvnw.cmd clean verify '-Dtest=*Test,*IT,!InicioIT'
$env:BD_INICIO_PRUEBA = '1'
.\mvnw.cmd test '-Dtest=InicioIT'
```

| Comprobación en Windows 11, Java 21.0.13.1, JavaFX 21.0.6 y PostgreSQL 18.3 | Resultado |
| --- | --- |
| `clean verify '-Dtest=*Test,*IT,!InicioIT'` contra la base con S001 | 279 pruebas, 0 fallos, 0 errores y 0 omitidas. |
| `test '-Dtest=InicioIT,InicioControllerTest'` con `BD_INICIO_PRUEBA=1` y base vacía | 2 pruebas, 0 fallos, 0 errores y 0 omitidas. Esta ejecución vuelve a incluir `InicioControllerTest`, que ya pasa en la suite general. |
| Recorrido integrado desde `Launcher` con JavaFX Robot y base local con datos ficticios | Clic en Buscar seguido de 50 eventos de Enter, navegación por los módulos, tres vistas previas, constancias con IDs distintos, cambio de filtro, guardado mediante el selector de Windows, desconexión y reintento. Una donación registrada en la interfaz subió de 5 a 6 el contador de Inventario antes de regresar a Inicio. Totales cotejados con SQL. |
| `jpackage --type app-image` con JAR y dependencias en classpath, runtime de Java 21 incluido y clase principal `Launcher` | `Flevia.exe` cargó Inicio desde PostgreSQL y renderizó la vista previa de Inventario. El instalador MSI y la instalación en un equipo limpio quedan pendientes en T10. |

Capturas de `Launcher` con datos ficticios. [Carnet](evidencias/post-defensa-vista-previa-carnet.png), [constancia](evidencias/post-defensa-vista-previa-constancia.png), [vencimientos](evidencias/post-defensa-vista-previa-vencimientos.png) y [vencimientos después de cambiar el filtro](evidencias/post-defensa-vista-previa-vencimientos-filtrado.png). [Inicio](evidencias/post-defensa-inicio.png), [sin conexión](evidencias/post-defensa-inicio-sin-conexion.png) y [tras registrar una donación](evidencias/post-defensa-inicio-tras-donacion.png).

La primera ejecución de la suite en una base con configuración regional `C` detectó dos fallos de comparación de mayúsculas y acentos. Se repitió en `C.UTF-8`. También se corrigió un caso de `DonacionServiceTest` que usaba una fecha fija como fecha futura. En el cierre mediante `Platform.exit()` del programa que automatizó el recorrido, Prism registró una excepción después de completar todas las comprobaciones. El cierre normal de la ventana de la imagen Windows terminó sin esa excepción.

## Pool de conexiones HikariCP (`feature/pool-conexiones`)

El pool interno de Hibernate tenía 3 conexiones y fallaba en el acto si coincidían 4 operaciones: el módulo mostraba «No se pudo completar la operación», a veces con el guardado ya hecho y solo una recarga fallida. Pasaba al guardar y cambiar enseguida de módulo, y al recorrer la tabla de Donantes con las flechas. Ahora el pool es HikariCP 7.1.0 con las mismas 3 conexiones, por el límite del Session pooler de Supabase: la operación que no encuentra una conexión libre espera hasta 10 s. Si la espera se agota, el módulo muestra «La base de datos está ocupada. Espere unos segundos e intente de nuevo.» y no la trata como una desconexión. En Donantes, el resumen de la ficha usa `ConsultaSecuencial`: solo hay uno en curso y, al recorrer la tabla, se salta a la última fila elegida.

| Comprobación en Windows 11 y Java 21 | Resultado |
| --- | --- |
| `PoolConexionesIT` contra Supabase, solo lecturas con `pg_sleep` | 6 operaciones simultáneas de 1 s con 3 conexiones terminan sin errores en 2,3 s. Con las 3 conexiones ocupadas durante 13 s, la cuarta operación recibe el aviso de base ocupada a los 10 s. |
| Ventana real desde `Launcher` contra Supabase, solo lecturas: flecha abajo cada 40 ms por 50 filas de Donantes y cambio de módulo cada 60 ms durante 6 vueltas | Con `develop`, 46 errores de pool agotado (35 en Donantes). Con esta rama, ninguno. |
| `mvnw javafx:run` contra Supabase | Hibernate usa el pool `RedDonantes` de HikariCP e Inicio carga sin errores. Los avisos de HikariCP salen por `java.util.logging`, como los de Hibernate. |
| `DonantesControllerTest` | Al seleccionar 5 filas seguidas se piden 2 resúmenes, el de la primera y el de la última, y nunca a la vez. Con el código anterior se pedían los 5 a la vez. |
| `DonanteServiceTest` | La espera agotada sin SQLSTATE se traduce como base ocupada. Si trae un SQLSTATE de clase 08, sigue siendo una desconexión. |
| `.\mvnw.cmd clean verify` | 239 pruebas, 0 fallos, 0 errores y 0 omitidas. |

## Regresiones de la auditoría de Flevia

La revisión partió de `fd1b93b` (PR #19). Se usó Windows, Java 21.0.13.1 y PostgreSQL 18.3 local con TLS `verify-full`, V001–V005 y una cuenta `rd_*` con los permisos y parámetros de sesión de la aplicación.

| Comprobación | Resultado |
| --- | --- |
| `SolicitudesConcurrenciaIT` · desconexión aislada | Una sesión bloqueó una solicitud. La asignación esperó el bloqueo mientras otra conexión del mismo pool actualizaba un hospital. PostgreSQL terminó únicamente la sesión de la asignación. En `fd1b93b` falló también el COMMIT del hospital. Con el arreglo se recibió el aviso de desconexión, la escritura del hospital confirmó y la unidad y el saldo quedaron intactos hasta reintentar. Una sesión independiente verificó ambos resultados. |
| `SolicitudesConcurrenciaIT` · medianoche e historial | Se bloqueó una unidad y se avanzó el reloj de Managua a medianoche. El servicio rechazó el lote completo por caducidad y, al asignar solo la unidad vigente, guardó la hora nueva. Las lecturas del detalle antes y después de una confirmación concurrente mantuvieron concordantes el saldo y el historial. Ambos salen de una sola consulta. |
| `InformeServiceTest` y `DonantesConflictoIT` | Con un reloj que entrega las 02:00 UTC, los tres informes usan el día civil de Managua. La unidad que vence ese día figura como «Por vencer». PostgreSQL rechaza una cédula ficticia duplicada y el log de la aplicación conserva `23505` y `uq_donante_cedula` sin imprimir la cédula. |
| `InicioControllerTest`, `PoolConexionesIT` y `SolicitudesControllerTest` | Inicio presenta el aviso específico al agotar las tres conexiones y permite actualizar tras liberar una. Cambiar la selección de unidades o cambiar de solicitud durante una consulta de candidatos mantiene el botón deshabilitado. La respuesta tardía solo se aplica al detalle que la pidió. |

En una comprobación adicional con JavaFX y PostgreSQL, se simuló la pérdida de respuesta hacia la vista después de que la asignación confirmó realmente. Una conexión independiente vio una unidad asignada y saldo cero. «Reintentar» recuperó el historial y el saldo sin reenviar la escritura. La simulación se hizo en la entrega de la respuesta a la vista.

| Ejecución | Aprobadas | Fallos, errores u omisiones |
| --- | ---: | ---: |
| `.\mvnw.cmd clean verify` sin variables de base de datos | 242 | 0 |
| `.\mvnw.cmd clean verify '-Dtest=*Test,*IT,!InicioIT'` con S001 y C.UTF-8 | 303 | 0 |
| `.\mvnw.cmd test '-Dtest=InicioIT'` con `BD_INICIO_PRUEBA=1` en otra base sin semilla | 1 | 0 |

En el README, ambos diagramas conservan Mermaid y usan texto SVG. Se verificaron en GitHub en modo claro y oscuro a 390, 768 y 1440 px, con las 19 etiquetas de los nodos visibles y libres de los controles flotantes. Se probó el zoom de ambos diagramas a 390 px.
| `clean verify '-Dtest=*Test,*IT,!InicioIT'` contra la base local con S001 (PostgreSQL 18.4) | 296 pruebas, 0 fallos, 0 errores y 0 omitidas. En una pasada anterior, `InventarioT04T07IT.s3SiElDescarteEntraPrimeroLaAsignacionSeRevierteYNoConsumeSaldo` no vio a tiempo (4 s) el `UPDATE` de su conexión directa, que no usa el pool, esperando el bloqueo; pasó en 3 repeticiones por separado y en la pasada siguiente. |
| `test '-Dtest=InicioIT'` con `BD_INICIO_PRUEBA=1` y base local vacía | 1 prueba, 0 fallos, 0 errores y 0 omitidas. |

## Teléfono de los candidatos (`feature/telefono-candidatos`)

La tabla de candidatos ante faltantes urgentes de Solicitudes muestra el teléfono de cada donante entre el nombre y el grupo, para llamarlo sin buscarlo en Donantes. El teléfono es opcional en el registro, así que la celda dice «Sin teléfono» cuando falta.

| Comprobación en Windows 11 y Java 21 | Resultado |
| --- | --- |
| `SolicitudServiceTest` | El candidato lleva el teléfono del donante o `null` si no lo tiene. |
| `SolicitudesControllerTest` | La columna Teléfono es la segunda, muestra el número y «Sin teléfono» cuando falta. Departamento pasa a ser la cuarta columna. |
| Ventana real desde `Launcher` contra Supabase, solo lecturas: abrir Solicitudes, elegir la primera urgente con faltante y pulsar «Ver candidatos» | El candidato aparece con su teléfono. A 1200 × 700 y a 1024 × 640 las cinco columnas caben sin recortar el texto (Teléfono mide 153 y 123 px). |
| `.\mvnw.cmd clean verify` | 239 pruebas, 0 fallos, 0 errores y 0 omitidas. |
