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
