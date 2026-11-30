# Entrega C2 · Campañas y hospitales

Entrega C2 en `feature/campanias-hospitales`, desde `develop` (`403b7b4`). Responsable: Erving Miranda (reasignada; el plan v7 la daba a Moisés). Conecta las vistas de Campañas y Hospitales de la entrega B con PostgreSQL mediante JPA/Hibernate. Cubre R2 y su prueba T02.

Todos los datos son ficticios. La entrega no consulta servicios externos: la búsqueda de localidades y los feriados quedan para la entrega D.

**Estado:** implementada y verificada contra PostgreSQL 17.12 en una base desechable (ver [Qué se verificó y qué no](#qué-se-verificó-y-qué-no)). No se integra a `develop` hasta conciliarla con C1.

## Archivos

| Archivo | Qué hace |
|---|---|
| `model/Campania.java` | Entidad de `campania`: nombre, lugar, departamento, fechas, meta, estado y coordenadas opcionales. `creado_en` no se mapea: lo llena la base. |
| `model/EstadoCampania.java` | Los cuatro estados de `ck_campania_estado`, con el texto que ve el operador. |
| `model/Hospital.java` | Entidad de `hospital`: nombre, departamento, teléfono opcional y `activo`. |
| `dao/DepartamentoDAO.java` | Lista el catálogo en el orden de V003 y obtiene el departamento dentro de la transacción de quien guarda. |
| `dao/CampaniaDAO.java` | Lista campañas con su departamento y guarda (alta o edición) en una transacción. |
| `dao/HospitalDAO.java` | Lista hospitales, comprueba nombres repetidos sin distinguir mayúsculas y guarda en una transacción. |
| `service/CampaniaService.java` | Normaliza y valida la campaña antes de guardarla. |
| `service/HospitalService.java` | Normaliza y valida el hospital, rechaza nombres duplicados y traduce `uq_hospital_nombre`. |
| `service/Textos.java` | Reglas de texto comunes: recortar espacios, obligatorio y largo máximo. |
| `service/ValidacionException.java`, `service/NombreDuplicadoException.java` | Errores con un mensaje para el operador. El segundo permite marcar el campo del nombre. |
| `controller/TareaSegundoPlano.java` | Ejecuta una operación lenta en un `Task` y devuelve el resultado o el error al hilo de JavaFX. |
| `controller/CampaniasController.java`, `controller/HospitalesController.java` | Sustituyen las muestras por datos persistidos. FXML, `fx:id`, eventos y estilos sin cambios. |
| `META-INF/persistence.xml` | Registra `Campania` y `Hospital`. |
| `test/.../service/CampaniaServiceTest.java`, `HospitalServiceTest.java` | 21 pruebas JUnit de las reglas, sin base de datos. |
| `test/.../service/CampaniasHospitalesIT.java` | 7 pruebas de integración: 1 de lectura con `BD_URL` y 6 de escritura que solo corren con `BD_DESECHABLE=si`. |
| `docs/evidencias/C2-*.png`, `docs/evidencias/C2-BD.txt` | Desconexión y errores de la ficha; vistas con datos de la base desechable; resultados exactos de la verificación con PostgreSQL. |

No se modificaron los FXML, el CSS, `module-info.java`, `pom.xml`, `JPAUtil`, `Departamento` ni las migraciones.

## Cómo funciona

```
Vista (FXML) ─► Controlador ─► TareaSegundoPlano (Task) ─► Servicio ─► DAO ─► PostgreSQL
                   ▲                                          │
                   └──── resultado o error en el hilo FX ─────┘
```

- **Carga.** Al abrir la vista, un `Task` trae el catálogo de departamentos y la lista. Mientras tanto se ve `pgrCarga`; si falla, `boxDesconexion` con «Reintentar».
- **Guardado.** El controlador valida lo que escribió el operador y arma un objeto nuevo con la ficha. El servicio recorta espacios, aplica las reglas y llama al DAO. Al terminar, la ficha muestra lo guardado y la tabla se recarga desde la base.
- **Transacción.** Cada guardado abre su `EntityManager`, busca el departamento con `em.find` en esa misma transacción, inserta (`persist`) o actualiza (`merge`) y confirma. Ante cualquier error hace `rollback()` y cierra el `EntityManager` en `finally`.
- **Errores.** Un `ValidacionException` se muestra tal cual (el duplicado de hospital, junto al nombre). Cualquier otro error se registra con `System.Logger` y la vista avisa sin cerrarse; la ficha conserva lo escrito.

### Reglas

| Regla | Dónde | Respaldo en el esquema |
|---|---|---|
| Nombre y lugar obligatorios, sin espacios sobrantes, de hasta 120 y 160 caracteres | `CampaniaService` | `ck_campania_textos`, `varchar` |
| Fin igual o posterior al inicio (una campaña de un día es válida) | Controlador y `CampaniaService` | `ck_campania_fechas` |
| Meta entera mayor que cero | Controlador y `CampaniaService` | `ck_campania_meta` |
| Estado entre los cuatro definidos | `EstadoCampania` | `ck_campania_estado` |
| Latitud y longitud juntas y en rango, o ninguna | `CampaniaService` | `ck_campania_coordenadas` (V004) |
| Departamento existente | `DepartamentoDAO.obtener` | `fk_*_departamento` |
| Nombre de hospital único, sin distinguir mayúsculas | `HospitalService` + `HospitalDAO.existeNombre` | `uq_hospital_nombre` (distingue mayúsculas) |
| Teléfono opcional de hasta 20 caracteres; vacío se guarda como NULL | `HospitalService` | `varchar(20)` |
| Un hospital no se borra: se desactiva | `Hospital.activo` | La cuenta de aplicación no tiene `DELETE` (V002); `fk_solicitud_hospital` es `RESTRICT` |

El controlador repite dos reglas (fechas y meta) para marcar el campo exacto al mismo tiempo que los demás errores. El servicio es la regla que vale para cualquier llamador, y el esquema la última barrera.

## Decisiones

1. **El filtro de campañas trabaja sobre la lista cargada**, como en B: responde al escribir sin una consulta por tecla. Con pocas campañas basta; si crecieran mucho, se pasaría a una consulta parametrizada al pulsar Enter.
2. **Duplicados en dos pasos.** Una consulta parametrizada avisa antes de guardar, incluso si solo cambian las mayúsculas. Si otro equipo guarda el mismo nombre entre la consulta y el guardado, lo detiene `uq_hospital_nombre`; el servicio reconoce esa violación en la cadena de causas y da el mismo mensaje.
3. **Edición con el mismo id.** El controlador arma un objeto nuevo con el id de la ficha, así la fila de la tabla no cambia si el guardado falla. El DAO comprueba que el id existe antes del `merge`, porque `merge` con un id inexistente insertaría otra fila.
4. **Recargar sin perder la ficha.** Al recargar la tabla, la selección se vuelve a marcar sin tocar la ficha. Si un guardado falla y se pulsa «Reintentar», lo escrito se conserva. El catálogo de departamentos se carga una sola vez por vista: volver a llenar el `ComboBox` borraba el departamento elegido, y el siguiente guardado fallaba. Este error apareció en la prueba con base de datos (C2-BD en `docs/PRUEBAS.md`).
5. **El controlador lee el catálogo directo de `DepartamentoDAO`**: es una lectura sin reglas, y `AGENTS.md` pide no añadir una capa si una clase basta.
6. **Sin datos simulados.** Se quitaron las localidades y los feriados de muestra de B, que podían parecer respuestas reales. «Buscar» avisa que el servicio no está disponible y activa la edición manual.
7. **Último en guardar gana.** Dos operadores que editan la misma campaña u hospital a la vez se sobrescriben: el esquema no tiene una columna de versión. Para catálogos de este tamaño se acepta; si hiciera falta, la solución sería una migración nueva con `version` y `@Version`.
8. **Sin reglas entre estados.** Se puede elegir cualquiera de los cuatro estados en cualquier momento, porque el esquema los marca como supuesto y no hay transiciones acordadas.

## Contrato para la entrega D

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

## Puntos a conciliar con C1

C1 (Víctor, `feature/donantes`) se integra primero. Al actualizar esta rama con `develop` habrá que revisar:

| Archivo | Qué puede chocar | Qué hacer |
|---|---|---|
| `META-INF/persistence.xml` | Las dos ramas añaden `<class>` debajo de `Departamento`. Conflicto de texto seguro. | Dejar las tres líneas (`Donante`, `Campania`, `Hospital`) y la de `Departamento`. |
| `dao/DepartamentoDAO.java` | Si C1 crea un DAO con el mismo nombre, conflicto de archivo nuevo en las dos ramas. | Quedarse con uno solo. C2 necesita `listar()` ordenado por id y el método `obtener(em, departamento)` del paquete. |
| Ejecución en segundo plano | Si C1 crea su propio ayudante para el `Task`, habría dos formas de hacer lo mismo. | Unificar en una clase; `TareaSegundoPlano` puede servir para todos los módulos. |
| Excepciones de validación | Si C1 define su propia excepción para mensajes al operador. | Unificar con `ValidacionException` o adaptar C2 a la de C1. |
| `module-info.java` | C2 no lo cambió. Si C1 abre `dao` o `service` a otro módulo, no afecta a C2. | Revisar que siga abriendo `model` a Hibernate. |
| `docs/PRUEBAS.md` | Las dos ramas añaden secciones al final. | Conservar ambas. |

No se incorporó ningún cambio de C1.

## Qué se verificó y qué no

Probado el 29 nov 2026 en Windows 11, con Java 21.0.13.1 (Microsoft) y JavaFX 21.0.6. Detalle en `docs/PRUEBAS.md` (C2-UNITARIAS y C2-VISTAS).

- `.\mvnw.cmd clean verify`: BUILD SUCCESS, 28 pruebas (7 de `JPAUtilTest` y 21 nuevas), 0 fallos.
- Programa temporal fuera del repositorio que carga cada vista desde el módulo compilado, con `BD_URL` apuntando a un host que no responde: 24/24 comprobaciones. Las vistas cargan, Hibernate arranca y espera la conexión en segundo plano, el hilo de JavaFX sigue respondiendo y aparece el aviso de desconexión. También funcionan «Reintentar», los mensajes de la ficha y la búsqueda de localidades sin datos simulados.

Contra PostgreSQL 17.12 en un contenedor Docker desechable (C2-BD en `docs/PRUEBAS.md`, salida exacta en `docs/evidencias/C2-BD.txt`):

- Base preparada con V001–V004, `crear_cuenta_app.sql` (cuenta `rd_prueba`) y S001, en ese orden. Conexión con `sslmode=verify-full` y una CA local de pruebas, sin tocar `JPAUtil`.
- `CampaniasHospitalesIT` 7/7 y `ConexionSupabaseIT` 2/2, como `rd_prueba`.
- `hbm2ddl.auto=validate`: acepta el esquema real y rechaza uno alterado (`missing column [meta_unidades]`).
- Restricciones con psql, en una transacción revertida: 14/14 (permisos `42501`, FK `23503`, único `23505` y CHECK `23514`; desactivar un hospital con solicitudes se acepta).
- La aplicación arrancada con `Launcher.main()` y conectada a esa base: 21/21. Carga, filtros, alta, edición, duplicado, desactivación y persistencia al volver a abrir cada vista. Este paso encontró el error del catálogo descrito en la decisión 4, ya corregido.

**Pendiente:**

- La prueba de lectura de `CampaniasHospitalesIT` contra Supabase compartida, con las credenciales de un integrante (no escribe nada).
- Recorrer las vistas a mano con ratón y teclado desde IntelliJ: la verificación con `Launcher` accionó los controles desde código.

```powershell
.\mvnw.cmd test -Dtest=CampaniasHospitalesIT
```

Con `BD_URL`, `BD_USER` y `BD_PASSWORD` configuradas, ese comando ejecuta solo la lectura. Las de escritura necesitan además `BD_DESECHABLE=si` y nunca se ejecutan sobre Supabase compartida.

## Referencias de prácticas anteriores de PAE

| Repositorio | Qué se tomó | Qué se cambió |
|---|---|---|
| `ErvingMiranda/ProyectoHibernateG3` (`LibroDAO`, `Libro`) | DAO con un `EntityManager` por operación, `begin`/`commit`/`rollback` y `close()` en `finally`; buscar la entidad relacionada con `em.find` dentro de la transacción; `JOIN FETCH` para usar la relación con el `EntityManager` cerrado; `@ManyToOne(fetch = LAZY, optional = false)`. | Alta y edición en un solo método `guardar`; las validaciones de negocio pasan al servicio. |
| `ErvingMiranda/LaboratorioORM` (`EquipoDAO`, `EquipoController`) | Consulta JPQL armada según los filtros, con parámetros con nombre; detectar `23505` por el nombre de la restricción para dar un mensaje de duplicado. | El duplicado se busca en toda la cadena de causas, no solo en la primera, y se comprueba antes de guardar. Sin `Alert` ni `printStackTrace`: mensajes en la vista y `System.Logger`. |
| `ErvingMiranda/Practica_CRUD_y_busqueda_parametrizada` (`ProductosController`) | La idea de un mensaje propio para los errores de base de datos (`mostrarErrorBaseDatos`), distinto del de validación. | Es JDBC directo; no se tomó código. |
| `ErvingMiranda/RepoPracticaSQLJavaFX` | Solo se revisó su estructura: es JDBC directo y no aporta nada que JPA no cubra mejor aquí. | — |

Nuevo respecto a esas prácticas: el `Task` de JavaFX, porque `AGENTS.md` exige que la base de datos no bloquee la ventana y las prácticas consultaban en el hilo de JavaFX.
