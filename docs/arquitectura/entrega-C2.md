# Entrega C2 · Campañas y hospitales

Entrega C2 en `feature/campanias-hospitales`, con PR hacia `develop`. Responsable: Erving Miranda (reasignada; el plan v7 la daba a Moisés). Conecta las vistas de Campañas y Hospitales de la entrega B con PostgreSQL mediante JPA/Hibernate. Cubre R2 y su prueba T02.

Todos los datos son ficticios. La entrega no consulta servicios externos: la búsqueda de localidades y los feriados quedan para la entrega D.

**Estado:** implementada, integrada con C1 (`develop` en `a1b8d41`) y verificada contra PostgreSQL 17.12 en una base desechable. Ver [Qué se verificó y qué no](#qué-se-verificó-y-qué-no).

## Archivos

| Archivo | Qué hace |
|---|---|
| `model/Campania.java` | Entidad de `campania`: nombre, lugar, departamento, fechas, meta, estado y coordenadas opcionales. `creado_en` no se mapea: lo llena la base. |
| `model/EstadoCampania.java` | Los cuatro estados de `ck_campania_estado`, con el texto que ve el operador. |
| `model/Hospital.java` | Entidad de `hospital`: nombre, departamento, teléfono opcional y `activo`. |
| `dao/CampaniaDAO.java`, `dao/HospitalDAO.java` | Extienden `DAOBase` de C1: listan con su departamento, insertan (`persist` + `flush`) y editan con `actualizar(id, cambios)`, que bloquea la fila. `HospitalDAO` también busca nombres repetidos sin distinguir mayúsculas. |
| `service/CampaniaService.java`, `service/HospitalService.java` | Normalizan y validan antes de guardar, entregan el catálogo de departamentos y traducen los errores de la base: los propios de C2 a mensajes del módulo y el resto con `ErrorBaseDatos.traducir`. |
| `service/Textos.java` | Reglas de texto comunes de C2: recortar espacios, obligatorio y largo máximo. |
| `service/ValidacionException.java`, `service/NombreDuplicadoException.java` | Rechazos con un mensaje para el operador; el segundo permite marcar el campo del nombre. |
| `service/ErrorBaseDatos.java` (de C1) | Gana `traducir(error)`: los errores que no dependen del módulo (configuración, conexión, permisos, tiempos). Ver [Reconciliación con C1](#reconciliación-con-c1). |
| `service/DonanteService.java` (de C1) | Su `traducir` conserva los casos de donantes y delega el resto en `ErrorBaseDatos.traducir`. Mismos mensajes y mismo comportamiento. |
| `controller/TareaSegundoPlano.java` | Ejecuta una operación lenta en un `Task` y devuelve el resultado, el error o la cancelación al hilo de JavaFX. |
| `controller/CampaniasController.java`, `controller/HospitalesController.java` | Muestran los datos persistidos en lugar de las muestras de B. Usan `BotonPredeterminado` de C1 para Enter y el mismo criterio de avisos que Donantes. |
| `campanias-view.fxml`, `hospitales-view.fxml` | Solo `minWidth="-Infinity"` en `btnReintentar`, para que no se recorte junto a un aviso largo. Mismos `fx:id`, eventos y estilos. |
| `META-INF/persistence.xml` | Registra `Campania` y `Hospital` junto a las entidades de C1. |
| `test/.../service/CampaniaServiceTest.java`, `HospitalServiceTest.java` | 28 pruebas JUnit de reglas y traducción de errores, sin base de datos. |
| `test/.../controller/CampaniasControllerTest.java`, `HospitalesControllerTest.java`, `PruebasFx.java` | 12 pruebas de las vistas con un servicio falso: borrador al filtrar y consultas que terminan desordenadas. Se omiten si no hay entorno gráfico. |
| `test/.../service/CampaniasHospitalesIT.java` | 7 pruebas de integración: 1 de lectura con `BD_URL`; 6 de escritura que solo corren si `BD_URL` es local. |
| `docs/evidencias/C2-*` | Capturas de la aplicación conectada a la base y salidas exactas de las pruebas (`C2-BD.txt`, `C2-MANUAL.txt`). |

No se modificaron `module-info.java`, `pom.xml`, `JPAUtil`, `DAOBase`, `DepartamentoDAO`, `Departamento`, las clases de Donantes (salvo `DonanteService.traducir`), Donaciones ni las migraciones.

## Cómo funciona

```
Vista (FXML) ─► Controlador ─► TareaSegundoPlano (Task) ─► Servicio ─► DAO (DAOBase) ─► PostgreSQL
                   ▲                                          │
                   └──── resultado o error en el hilo FX ─────┘
```

- **Carga.** Al abrir la vista, un `Task` trae el catálogo de departamentos (solo la primera vez) y la lista.
- **Tareas simultáneas.** Igual que Donantes: `tareasEnCurso` cuenta cargas y guardados pendientes, y `pgrCarga` se ve mientras quede alguno. Cada carga recibe un número (`ultimaConsulta`); solo la más reciente llena la tabla o muestra su error. Una respuesta antigua que llega tarde se descarta.
- **Filtros y ficha.** Recargar o filtrar la tabla pasa por `sinTocarLaFicha` (Campañas) o `mostrarHospitales`, que cambian las filas con `actualizandoTabla` activo y vuelven a marcar el registro de la ficha si está visible. Un borrador se conserva aunque el filtro oculte su campaña, «Limpiar» no lo convierte en una ficha nueva, y guardar actualiza el mismo id. Solo un clic en otra fila carga otro registro.
- **Guardado.** El controlador valida lo que escribió el operador y arma un objeto nuevo con la ficha. El servicio recorta espacios, aplica las reglas y llama al DAO. Al terminar, la ficha muestra lo guardado y la tabla se recarga desde la base.
- **Transacción.** `DAOBase.ejecutar` abre un `EntityManager` y una transacción por operación, hace `rollback()` si algo falla y cierra el `EntityManager` en `finally`. Un alta hace `persist` y `flush`, para que un rechazo de la base salga dentro de la operación. Una edición bloquea la fila con `PESSIMISTIC_WRITE`, aplica los cambios sobre la entidad gestionada (el id no cambia) y lanza `ConflictoException` si el registro ya no existe.
- **Errores.** Igual que en Donantes:

| Error | Qué ve el operador |
|---|---|
| `ValidacionException` | Aviso de error con el mensaje; el duplicado de hospital, junto al nombre. |
| `ServicioException` con `isSinConexion()` | Aviso de desconexión con «Reintentar». Si falló un guardado, la ficha conserva lo escrito. |
| `ConflictoException` | Aviso y se recargan los datos actuales. |
| Otra `ServicioException` | Aviso de error. |
| Cualquier otra excepción | Se registra con `System.Logger` y se muestra un mensaje genérico. |

### Reglas

| Regla | Dónde | Respaldo en el esquema |
|---|---|---|
| Nombre y lugar obligatorios, sin espacios sobrantes, de hasta 120 y 160 caracteres | `CampaniaService` | `ck_campania_textos`, `varchar` |
| Fin igual o posterior al inicio (una campaña de un día es válida) | Controlador y `CampaniaService` | `ck_campania_fechas` |
| Meta entera mayor que cero | Controlador y `CampaniaService` | `ck_campania_meta` |
| Estado entre los cuatro definidos | `EstadoCampania` | `ck_campania_estado` |
| Latitud y longitud juntas y en rango, o ninguna | `CampaniaService` | `ck_campania_coordenadas` (V004) |
| Departamento existente | Traducción de `fk_campania_departamento` y `fk_hospital_departamento` en cada servicio | Las FK |
| Nombre de hospital único, sin distinguir mayúsculas | `HospitalService` + `HospitalDAO.existeNombre` | `uq_hospital_nombre` (distingue mayúsculas) |
| Teléfono opcional de hasta 20 caracteres, solo con cifras, espacios, guiones, + y paréntesis (la regla de Donantes, en `Textos.esTelefonoValido`); vacío se guarda como NULL | `HospitalService` | `varchar(20)` (sin CHECK de formato) |
| Un hospital no se borra: se desactiva | `Hospital.activo` | La cuenta de aplicación no tiene `DELETE` (V002); `fk_solicitud_hospital` es `RESTRICT` |

El controlador repite dos reglas (fechas y meta) para marcar el campo exacto al mismo tiempo que los demás errores. El servicio es la regla que vale para cualquier llamador, y el esquema la última barrera.

## Reconciliación con C1

C1 se integró con un merge commit normal de `origin/develop` (`a1b8d41`) en esta rama. Hubo tres conflictos, resueltos tomando C1 como base:

| Archivo | Conflicto | Decisión |
|---|---|---|
| `META-INF/persistence.xml` | Las dos ramas añadían `<class>` debajo de `Departamento`. | Quedan `Departamento`, `Donante`, `ResumenDonaciones`, `Campania` y `Hospital`. El comentario nombra solo las entidades que faltan (E y F2). |
| `dao/DepartamentoDAO.java` | Las dos ramas lo creaban. | Se conserva el de C1 (`DAOBase`, `EntityManager` externo opcional). Se retira `obtener(em, departamento)` de C2, que hacía que `dao` dependiera de una excepción de `service`. Un departamento inexistente lo rechaza ahora la FK y lo traduce cada servicio, como en Donantes. |
| `docs/PRUEBAS.md` | Las dos ramas añadían secciones al final. | Se conservan todas: primero las de C1 y después las de C2. |

Adaptaciones de C2 a las convenciones de C1, sin duplicar lo que ya existía:

1. **DAO sobre `DAOBase`.** Se quitó la gestión manual de transacciones de C2. La edición pasó de `merge` a `actualizar(id, cambios)` con bloqueo de fila, como `DonanteDAO`.
2. **Traducción de errores compartida.** La parte genérica de `DonanteService.traducir` pasó a `ErrorBaseDatos.traducir` (mismo paquete y mismos mensajes), y los tres servicios delegan en ella. Así C2 hereda el `JPAUtil.cerrar()` tras una caída de red, sin el cual «Reintentar» seguía usando conexiones muertas del pool. Las 24 pruebas de `DonanteServiceTest` pasan sin cambios. El aviso por bloqueo (`55P03`) de Donantes conserva su texto «este donante».
3. **Enter.** Campañas y Hospitales usan `BotonPredeterminado.soloDentroDe` (`e4ee236`) en lugar de `focusWithin`.
4. **Catálogo por el servicio.** Los controladores leen los departamentos con `listarDepartamentos()` del servicio, como `DonanteService`, para que un fallo al abrir la vista también se traduzca.
5. **Pruebas con base desechable.** La guarda de escritura de `CampaniasHospitalesIT` dejó de ser `BD_DESECHABLE=si` y ahora es la de `DonantesConflictoIT`: la URL debe ser `localhost` o `127.0.0.1`. Se descartó usar `BD_PRUEBA_*` con una fábrica propia porque las pruebas de C2 quieren ejercitar el mismo `JPAUtil` con TLS que usa la aplicación.

Se mantiene aparte: `TareaSegundoPlano` (C2) y el método privado `ejecutarEnSegundoPlano` de `DonantesController` hacen lo mismo. No se tocó Donantes para unificarlos; queda como propuesta.

## Decisiones

1. **El filtro de campañas trabaja sobre la lista cargada**, como en B: responde al escribir sin una consulta por tecla. Con pocas campañas basta; si crecieran mucho, se pasaría a una consulta parametrizada al pulsar Enter.
2. **Duplicados en dos pasos.** Una consulta parametrizada avisa antes de guardar, incluso si solo cambian las mayúsculas. Si otro equipo guarda el mismo nombre entre la consulta y el guardado, lo detiene `uq_hospital_nombre` y el servicio da el mismo mensaje.
3. **Edición con el mismo id.** El controlador arma un objeto nuevo con el id de la ficha, así la fila de la tabla no cambia si el guardado falla. El servicio copia sus datos sobre la entidad bloqueada.
4. **Recargar o filtrar sin perder la ficha.** Al recargar o filtrar la tabla, la selección se vuelve a marcar sin tocar la ficha (antes, filtrar descartaba el borrador; observación de André). El catálogo de departamentos se carga una sola vez por vista: volver a llenar el `ComboBox` borraba el departamento elegido y el siguiente guardado fallaba (encontrado en la prueba con base de datos).
5. **Sin datos simulados.** Se quitaron las localidades y los feriados de muestra de B, que podían parecer respuestas reales. «Buscar» avisa que el servicio no está disponible y activa la edición manual.
6. **Ediciones simultáneas.** El bloqueo de fila hace que dos guardados de la misma campaña u hospital se ejecuten uno detrás de otro, y el segundo sobrescribe al primero. El esquema no tiene una columna de versión para detectar el conflicto como en Donantes. Para catálogos de este tamaño se acepta; si hiciera falta, la solución sería una migración nueva con `version` y `@Version`.
7. **Sin reglas entre estados.** Se puede elegir cualquiera de los cuatro estados en cualquier momento, porque el esquema los marca como supuesto y no hay transiciones acordadas.
8. **Concurrencia local a cada vista.** Campañas y Hospitales copian el contador de tareas y el número de consulta de Donantes en lugar de unificar `TareaSegundoPlano` con `DonantesController`. La unificación queda como propuesta para otra ronda.
9. **Largo de los textos al escribir.** La observación de limitar el largo mientras se escribe (`limitarLargo`) queda pospuesta. Los servicios rechazan al guardar los textos más largos que su columna.

## Contrato para la entrega D

> Implementado en la entrega D: ver [entrega-D.md](entrega-D.md). Este contrato se conserva como registro de lo acordado en C2.

C2 ya guarda campañas con o sin coordenadas, y nada en el guardado depende de un servicio externo. D solo añade la consulta y conecta su resultado en dos puntos de `CampaniasController`, marcados con «Punto de conexión de la entrega D».

### Búsqueda de localidades · `buscarLocalidad()`

1. Leer `txtBuscarLocalidad`. Si está vacío, `mostrarErrorLocalidad("Escriba un municipio o un departamento para buscar.")`.
2. `mostrarCargaLocalidad(true)` y consultar Open-Meteo con `TareaSegundoPlano.ejecutar(...)`.
3. Convertir cada resultado al `record Localidad(nombre, departamento, latitud, longitud)` del controlador (o mover ese record a `integration` si el cliente lo necesita).
4. Éxito con resultados: `mostrarLocalidades(lista)`. Sin resultados: `mostrarLocalidadesVacias()`. Error o tiempo agotado: `mostrarErrorLocalidad(...)` y activar la edición manual, como hace hoy.
5. Al elegir una localidad, `elegirLocalidad` ya llena lugar, departamento y coordenadas. El departamento se busca por nombre en el catálogo, sin distinguir mayúsculas. Si Open-Meteo devuelve otro nombre (por ejemplo, para las regiones autónomas), D lo traduce antes o el operador lo elige.

Coordenadas: las de la localidad elegida se guardan con la campaña; marcar «Escribir el lugar y el departamento a mano» las borra, como pide el comentario de `campania.latitud`. Las dos se validan juntas (`ck_campania_coordenadas`).

### Feriados · `revisarFeriados()`

1. Con inicio y fin válidos, `mostrarCargaFeriado(true)` y consultar Nager.Date por cada año del rango en segundo plano, con caché en memoria por año.
2. Con un feriado en el rango: `mostrarAvisoFeriado("⚠ El dd/MM/yyyy es feriado: <localName>.")` usando `FormatoFecha.formatear`. Sin feriados: `ocultarFeriado()`. Error: `mostrarErrorFeriado(...)`.
3. Un feriado solo avisa: `guardarCampania()` no lo consulta y nunca se bloquea por él.

Lo que D no necesita tocar: entidades, DAO, `CampaniaService` ni el FXML.

## Qué se verificó y qué no

Probado el 30 nov 2026 sobre el código de esta rama con C1 integrado, en Windows 11 con Java 21.0.13.1 (Microsoft) y JavaFX 21.0.6. Detalle en `docs/PRUEBAS.md` (C2-UNITARIAS, C2-BD, C2-MANUAL, C2-RECONEXIÓN y C2-ESTABILIZACIÓN).

Estabilización tras la revisión de André (C2-ESTABILIZACIÓN), sobre el código final:

- Las 12 pruebas nuevas de las vistas y las 3 del teléfono se escribieron antes de corregir: 9 fallaron por los defectos que cubren.
- Con las correcciones:
  - `.\mvnw.cmd clean verify` sin conexión: 71/71.
  - Contra la base desechable: 94/94.
  - Recorrido con `Launcher` y entrada nativa (borrador al filtrar y teléfono): 7/7.

Las cifras siguientes son de la ronda anterior, antes de la estabilización:

- `.\mvnw.cmd clean verify` sin conexión: 56 pruebas, 0 fallos.
- Contra PostgreSQL 17.12 en Docker, recreado con V001–V004, `crear_cuenta_app.sql` y S001, con `verify-full` y una CA local:
  - 79/79 pruebas: C2, C1 (`DonanteDAOIT`, `DonantesT01IT`, `DonantesConflictoIT`, `DonanteServiceTest`) y A.
  - `validate` rechaza un esquema alterado.
  - Restricciones con psql: 14/14.
- La aplicación arrancada con `Launcher` y conectada a esa base, manejada con el ratón y el teclado del sistema mediante `javafx.scene.robot.Robot`:
  - Campañas y Hospitales: 24/24, con capturas `C2-*.png` a 1200 × 700 y al mínimo de 1024 × 640.
  - Reconexión tras detener y arrancar el contenedor: 13/13, incluida la lista de Donantes.
- Este recorrido encontró y corrigió:
  - «Reintentar» recortado junto al aviso largo de desconexión.
  - El departamento elegido que se borraba al recargar (antes de integrar C1).
- La revisión del código encontró y corrigió el catálogo leído sin traducir los errores, comprobado después con S1–S4.

Contra Supabase, reportado por Erving y no comprobado por el asistente (C2-SUPABASE): desde `Launcher` en IntelliJ, con su configuración, Donantes, Campañas y Hospitales cargaron los datos de demostración. Hibernate conectó con PostgreSQL 17.12 mediante `verify-full`. Fue una comprobación de solo lectura y no tiene capturas.

**Pendiente:**

- Scene Builder: abrir `campanias-view.fxml` y `hospitales-view.fxml`, que ganaron `minWidth="-Infinity"` en `btnReintentar`. Se revisará con André.
- Revisión visual y recorrido con ratón y teclado por una persona (André): el del asistente generó la entrada con el `Robot` de JavaFX.
- La prueba de lectura de `CampaniasHospitalesIT` con la conexión de Supabase (no escribe nada).
- Donaciones también enlaza su botón por defecto con `focusWithin` y tiene un campo de fecha. No se modificó porque su implementación definitiva corresponde a E, que debería usar `BotonPredeterminado`.
- «Reintentar» de Donantes, Donaciones, Inicio, Inventario y Solicitudes no tiene ancho mínimo. Con avisos cortos no se recorta, pero conviene aplicar el mismo atributo cuando cada módulo lo revise.

```powershell
.\mvnw.cmd test -Dtest=CampaniasHospitalesIT
```

Con `BD_URL`, `BD_USER` y `BD_PASSWORD` de Supabase, ese comando ejecuta solo la lectura. Las de escritura se habilitan solas cuando `BD_URL` apunta a `localhost` o `127.0.0.1`.

## Referencias de prácticas anteriores de PAE

| Repositorio | Qué se tomó | Qué se cambió |
|---|---|---|
| `ErvingMiranda/ProyectoHibernateG3` (`LibroDAO`, `Libro`) | DAO con un `EntityManager` por operación, `begin`/`commit`/`rollback` y `close()` en `finally`; `JOIN FETCH` para usar la relación con el `EntityManager` cerrado; `@ManyToOne(fetch = LAZY, optional = false)`. | Tras integrar C1, la transacción la gestiona `DAOBase`; las validaciones de negocio están en el servicio. |
| `ErvingMiranda/LaboratorioORM` (`EquipoDAO`, `EquipoController`) | Consulta JPQL armada según los filtros, con parámetros con nombre; detectar `23505` por el nombre de la restricción para dar un mensaje de duplicado. | El duplicado se busca en toda la cadena de causas y se comprueba antes de guardar. Sin `Alert` ni `printStackTrace`: mensajes en la vista y `System.Logger`. |
| `ErvingMiranda/Practica_CRUD_y_busqueda_parametrizada` (`ProductosController`) | La idea de un mensaje propio para los errores de base de datos (`mostrarErrorBaseDatos`), distinto del de validación. | Es JDBC directo; no se tomó código. |
| `ErvingMiranda/RepoPracticaSQLJavaFX` | Solo se revisó su estructura: es JDBC directo y no aporta nada que JPA no cubra mejor aquí. | — |

Nuevo respecto a esas prácticas: el `Task` de JavaFX, porque `AGENTS.md` exige que la base de datos no bloquee la ventana y las prácticas consultaban en el hilo de JavaFX.
