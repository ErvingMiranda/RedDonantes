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
| Objetivo | Comprobar las reglas de T02 que no necesitan base: fechas invertidas, metas inválidas, textos, coordenadas, teléfono y reconocimiento del nombre duplicado. |
| Datos | Objetos en memoria; ninguna conexión. |
| Pasos | `.\mvnw.cmd clean verify` sin `BD_URL`. |
| Esperado | BUILD SUCCESS; `CampaniaServiceTest` (13) y `HospitalServiceTest` (8) en verde, junto con las 7 de `JPAUtilTest`. |
| Obtenido | BUILD SUCCESS. 28 pruebas, 0 fallos, 0 errores, 0 omitidas. |
| Resultado | Pasa |
| Fecha | 2026-11-29 (UTC−6) |
| Entorno | Windows 11, Java 21.0.13.1 (Microsoft), Maven Wrapper. |
| Autor | Erving Miranda |
| Evidencia | Salida de Maven (no se guardó archivo). |
| Observaciones | Las dos pruebas `guardarValidaAntesDeTocarLaBase` demuestran que una campaña u hospital inválido se rechaza antes de abrir la conexión. |

## C2-VISTAS · Carga, desconexión y validación de Campañas y Hospitales

| Campo | Valor |
|---|---|
| Objetivo | Comprobar que las vistas cargan con los controladores conectados, que la base no bloquea el hilo de JavaFX y que la falta de conexión se avisa sin cerrar la aplicación. |
| Datos | Sin base: `BD_URL` apunta a un host privado que no responde (`connectTimeout=4`), con `sslmode=verify-full` y un certificado ficticio para pasar el chequeo de `JPAUtil`. |
| Pasos | Programa temporal fuera del repositorio, en el módulo compilado con la misma división de *module path* y *classpath* que IntelliJ. Carga cada vista en una ventana de 1008 × 601 y acciona sus controles. |
| Esperado | Ver tabla. |
| Obtenido | 24/24 comprobaciones como se esperaba. |
| Resultado | Pasa |
| Fecha | 2026-11-29 23:30 (UTC−6) |
| Entorno | Windows 11, Java 21.0.13.1 (Microsoft), JavaFX 21.0.6, Hibernate 6.6.59. |
| Autor | Erving Miranda |
| Evidencia | `evidencias/C2-campanias-desconexion.png`, `C2-campanias-errores.png`, `C2-hospitales-desconexion.png` |

| Caso | Vista | Acción | Esperado | Obtenido |
|---|---|---|---|---|
| V1 | Ambas | Abrir la vista | `pgrCarga` visible; el hilo de JavaFX responde en menos de 500 ms | Igual (0–7 ms) |
| V2 | Ambas | Esperar el fallo de conexión | `pgrCarga` oculto y aviso «No se pudieron cargar…» con «Reintentar» | Igual |
| V3 | Ambas | Guardar con la ficha vacía | Mensajes de nombre y departamento | Igual |
| V4 | Campañas | Pulsar «Buscar» localidad | Aviso de servicio no disponible, edición manual activada y ninguna localidad simulada | Igual |
| V5 | Campañas | Fin anterior al inicio y meta 0 | «El fin no puede ser anterior al inicio.» y mensaje de meta | Igual |
| V6 | Campañas | Revisar combos y feriados | Los cuatro estados del esquema; «Todos» + estados en el filtro; sin aviso de feriado simulado | Igual |
| V7 | Ambas | «Reintentar» sin conexión | Oculta el aviso, muestra la carga y vuelve a avisar | Igual |

## C2-BD · Persistencia de campañas y hospitales en PostgreSQL desechable

| Campo | Valor |
|---|---|
| Objetivo | T02 con PostgreSQL real: validación de las entidades contra el esquema, alta, edición con el mismo id, filtros, duplicados, desactivación que conserva las solicitudes, restricciones referenciales y persistencia al volver a abrir las vistas. |
| Datos | Contenedor Docker `postgres:17` (PostgreSQL 17.12, la versión de Supabase) solo en `127.0.0.1:55433`, con V001–V004, `crear_cuenta_app.sql` (cuenta `rd_prueba`) y S001 aplicados en ese orden. Nunca se escribió en Supabase. |
| Conexión | TLS con una CA local de pruebas y certificado `CN=localhost`: `BD_URL` con `sslmode=verify-full` y `sslrootcert` apuntando a esa CA. `JPAUtil` no se modificó. CA, claves y contraseñas quedaron fuera del repositorio. |
| Pasos | 1) `.\mvnw.cmd test -Dtest=CampaniasHospitalesIT,ConexionSupabaseIT` con `BD_DESECHABLE=si`. 2) Contraprueba de `validate`, renombrando un momento `campania.meta_unidades`. 3) Script psql de restricciones en una transacción revertida, con `SET ROLE rd_prueba` para los permisos. 4) Programa temporal que llama a `Launcher.main()` y recorre Campañas y Hospitales desde la barra lateral. |
| Esperado | Ver tabla. |
| Obtenido | Integración 9/9; `validate` rechaza el esquema alterado; restricciones 14/14; aplicación desde `Launcher` 21/21 tras corregir un error encontrado en este paso (ver observaciones). |
| Resultado | Pasa |
| Fecha | 2026-11-29 (UTC−6) |
| Entorno | Windows 11, Docker 29.9.3, Java 21.0.13.1 (Microsoft), Hibernate 6.6.59, pgjdbc 42.7.15, JavaFX 21.0.6. |
| Autor | Erving Miranda |
| Evidencia | [`evidencias/C2-BD.txt`](evidencias/C2-BD.txt), `C2-campanias-datos.png`, `C2-campanias-guardada.png`, `C2-hospitales-duplicado.png`, `C2-hospitales-datos.png` |

| Caso | Cómo | Esperado | Obtenido |
|---|---|---|---|
| D1 | `ConexionSupabaseIT` | Conecta como `rd_*` y lee los 17 departamentos | 2/2; «Conectado como rd_prueba a PostgreSQL 17.12» |
| D2 | IT · `listaCampaniasYHospitalesConSuDepartamento` | Se crea la fábrica (validación de `Campania` y `Hospital`) y se leen las campañas y hospitales de S001 con su departamento | Igual |
| D3 | IT · `creaYEditaUnaCampaniaConservandoSuId` | Alta, edición con el mismo id y valores nuevos al releer | Igual |
| D4 | IT · `rechazaUnaCampaniaConFechasInvertidasSinGuardarla` | `ValidacionException` y el mismo número de campañas | Igual |
| D5 | IT · `guardaLasCoordenadasDeUnaLocalidadElegida` | Latitud y longitud guardadas y releídas | Igual |
| D6 | IT · `rechazaUnDepartamentoQueNoExiste` | «El departamento elegido no existe en el catálogo.» para campaña y hospital, sin guardar | Igual |
| D7 | IT · `rechazaNombresDeHospitalDuplicados` | `NombreDuplicadoException` con el nombre exacto y en mayúsculas | Igual |
| D8 | IT · `desactivarUnHospitalConservaSuIdYSusSolicitudes` | Hospital A inactivo con el mismo id y las mismas solicitudes; se reactiva al final | Igual |
| D9 | Columna `meta_unidades` renombrada | La fábrica no se crea | `Schema-validation: missing column [meta_unidades] in table [campania]` |
| D10 | psql R1–R3 como `rd_prueba` | Borrar hospital o campaña y modificar departamentos: `42501` | 3/3 |
| D11 | psql R4–R5 como `rd_prueba` | Departamento inexistente en campaña u hospital: `23503` | 2/2 |
| D12 | psql R6–R10 como `rd_prueba` | Nombre repetido `23505`; fechas invertidas, meta 0, estado desconocido y una sola coordenada `23514` | 5/5 |
| D13 | psql R11 como `rd_prueba` | Desactivar un hospital con solicitudes se acepta | Aceptado |
| D14 | psql R12–R14 como dueño | Borrar hospital con solicitudes, campaña con donaciones o departamento en uso: `23503` | 3/3 |
| D15 | `Launcher` · Campañas | Carga de la base, 17 departamentos, filtro «matagalpa» (1 fila) y estado Finalizada (2), alta escrita a mano, «Reintentar» sin perder la ficha, edición y, al reabrir, meta 50, En curso, Estelí y sin coordenadas | 14/14 |
| D16 | `Launcher` · Hospitales | Alta, edición inmediata, duplicado en mayúsculas con mensaje junto al nombre y la ficha intacta, desactivación y, al reabrir, mismo id, inactivo, teléfono editado y León | 7/7 |

Observaciones:

- **Error encontrado y corregido.** En las dos primeras ejecuciones de D15 la edición no se guardaba. Tras guardar, la recarga volvía a llenar `cmbDepartamento` y JavaFX borraba el departamento elegido, así que el siguiente «Guardar» decía «Elija el departamento.». Por la misma causa podía pasar al pulsar «Reintentar» y en Hospitales; ambos casos se añadieron a D15 y D16. Ahora el catálogo se carga una sola vez por vista, porque es de solo lectura. Las campañas 16–17 y los hospitales 10–11 de la base desechable son de esas ejecuciones.
- D15 y D16 accionan los controles desde código, no con ratón y teclado. Tab, foco y Scene Builder ya se comprobaron en B y no cambiaron.
