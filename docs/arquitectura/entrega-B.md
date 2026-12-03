# Entrega B · Interfaz JavaFX y contratos de las vistas

Entrega B en `feature/ventana-principal`, con PR hacia `develop`. Incluye la ventana principal, la navegación, los estilos comunes y una vista por módulo con su controlador y datos de muestra. Cada dueño de datos conecta después su vista al servicio sin cambiar el FXML.

Todos los datos son ficticios y las reglas son simulaciones académicas. La interfaz no calcula ninguna regla: aptitud, vencimientos, compatibilidad, saldo, estados y candidatos llegan ya decididos en las muestras.

## Archivos

| Archivo | Qué hace |
|---|---|
| `src/main/java/ni/edu/uam/reddonantes/RedDonantesApplication.java` | Solo cambia `start()`: carga `main-view.fxml`, pone el título «RedDonantes» y el tamaño mínimo de 1024 × 640. |
| `main-view.fxml` y `controller/MainController.java` | Ventana principal: barra lateral con los 7 módulos y sus contadores, área de contenido y título «RedDonantes · ‹módulo›». Si una vista falta o falla al cargar, avisa en el área de contenido sin cerrar la ventana. |
| `inicio-view.fxml` y `controller/InicioController.java` | Resumen de la jornada según la maqueta: indicadores, glóbulos rojos por grupo, solicitudes urgentes y unidades próximas a vencer. |
| `donantes-view.fxml` y `controller/DonantesController.java` | Filtros, tabla y ficha de alta y edición, con baja lógica que pide motivo. Datos: Moisés. |
| `donaciones-view.fxml` y `controller/DonacionesController.java` | Búsqueda del donante con su aptitud, registro de la donación con sus unidades e historial del donante. Datos: Víctor. |
| `inventario-view.fxml` y `controller/InventarioController.java` | Filtros, tabla de unidades con días restantes y destino, y descarte con motivo obligatorio. Datos: André. |
| `solicitudes-view.fxml` y `controller/SolicitudesController.java` | Según la maqueta: lista, detalle de la seleccionada, unidades propuestas, candidatos de demostración y alta. Datos: Erving. |
| `campanias-view.fxml` y `controller/CampaniasController.java` | Tabla con filtro, ficha, búsqueda de localidad y aviso de feriado. Datos: Moisés; servicios REST: Erving. |
| `hospitales-view.fxml` y `controller/HospitalesController.java` | Tabla y ficha. Datos: Moisés. |
| `ui/Etiqueta.java`, `ui/VarianteEtiqueta.java` y `ui/CeldaEtiqueta.java` | Etiqueta de estado con texto y variante de color (`OK`, `AVISO`, `ERROR`, `NEUTRA`). Se usa en tablas con `CeldaEtiqueta` y fuera de ellas con `crearLabel()` o `aplicarA(label)`. |
| `ui/FormatoFecha.java` y `ui/CeldaFecha.java` | Formato único dd/MM/yyyy para tablas y DatePicker. Al escribir acepta «2/12/2026» y rechaza fechas imposibles como «31/02/2026». La columna se ordena por fecha, no por texto. |
| `ui/CeldaBotonCombo.java` | Vuelve a mostrar el `promptText` («Elegir…») cuando un ComboBox queda sin valor; JavaFX lo deja en blanco. |
| `css/estilos.css` | Paleta de las maquetas como variables `-rd-*`, barra lateral, botones primario y secundario, etiquetas, avisos, tarjetas, tablas, campos con error y deshabilitados, y foco visible. |
| `AGENTS.md` | Añade el paquete `ui` a la organización. |
| `docs/evidencias/B-*.png` | 37 capturas de las 7 vistas: a 1200 × 700 y 1024 × 640, sus estados y los flujos principales. |

## Cómo abrir las vistas

1. En IntelliJ, ejecutar `Launcher`. Abre el Inicio; los demás módulos se abren desde la barra lateral.
2. La entrega B no se conecta a la base: no necesita `BD_URL`, `BD_USER` ni `BD_PASSWORD`.
3. Para ver los estados en Scene Builder se marcan *Visible* y *Managed* en `pgrCarga`, `boxDesconexion` y `lblError`. El estado vacío se ve comentando un momento la llamada a `cargarMuestras()`.

## Contrato de las vistas

### Convenciones comunes

- Raíz `VBox` con `styleClass="vista"` y `stylesheets="@css/estilos.css"`, para que se vea igual en Scene Builder y en la aplicación. Tamaños y márgenes van en el FXML; colores, fuentes y estados, en el CSS.
- Cada vista lleva su encabezado: título, subtítulo, `pgrCarga` y la acción principal del módulo.
- Estados, con sus nodos ocultos en el FXML y un método privado en el controlador:

| Estado | Nodos | Método |
|---|---|---|
| Carga | `pgrCarga` | `mostrarCarga(boolean)` |
| Desconexión | `boxDesconexion`, `lblDesconexion` y `btnReintentar` (`#reintentar`) | `mostrarDesconexion(String)` |
| Error | `lblError` | `mostrarError(String)` |
| Vacío | Placeholder de la tabla principal | `mostrarVacio()` |
| Sin avisos | — | `ocultarAvisos()` |

- `cargarMuestras()` llena combos y tablas. Las tablas usan un `record` privado del controlador y `setCellValueFactory` con lambdas; no se usa `PropertyValueFactory`.
- Validación: cada campo tiene debajo un `lblError‹Campo›` oculto; el campo recibe la clase `campo-error` y el foco va al primero con error. Solo se valida lo que escribe el operador: obligatorios, formatos iguales a los CHECK del esquema y fechas posibles. Ninguna regla de negocio.
- Las acciones que necesitan el servicio (`guardar…`, `registrar…`, `confirmar…`, `descartar…`) validan y dejan un comentario donde va la llamada.
- El `defaultButton` de cada formulario solo se activa con el foco dentro de él (`focusWithin`).
- Los botones de PDF están deshabilitados, con su `onAction` vacío para JasperReports.
- Los combos de departamento usan los 17 del catálogo de V003, en su orden.
- La política de columnas de cada tabla (`CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS` o `CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN`, de JavaFX 20) se aplica con `setColumnResizePolicy` en el `initialize()` del controlador, no en el FXML: el Scene Builder integrado de IntelliJ no reconoce esas constantes y no abriría la vista.

### Ventana principal · `main-view.fxml`

| Parte | Detalle |
|---|---|
| Nodos | `btnInicio`, `btnDonantes`, `btnDonaciones`, `btnInventario`, `btnSolicitudes`, `btnCampanias`, `btnHospitales`, `lblContadorInventario`, `lblContadorSolicitudes`, `panelContenido`, `panelAviso`, `lblTituloAviso`, `lblAviso` |
| `onAction` | `#mostrarInicio`, `#mostrarDonantes`, `#mostrarDonaciones`, `#mostrarInventario`, `#mostrarSolicitudes`, `#mostrarCampanias`, `#mostrarHospitales` |
| Estados | Aviso amarillo si la vista no existe y rojo si falla al cargar; el error se registra con `System.Logger`. |
| Muestras | Contadores: 3 unidades por vencer y 2 solicitudes urgentes. |

### Inicio · `inicio-view.fxml`

| Parte | Detalle |
|---|---|
| Nodos | `lblSubtitulo`, `lblAvisoPorVencer`, `lblDonantesActivos`, `lblUnidadesElegibles`, `lblVencidasSinDescartar`, `lblPorVencer`, `lblSolicitudesUrgentes`, `lblGrupoOMenos` … `lblGrupoABMas`, `boxSolicitudesUrgentes`, `lblSinSolicitudesUrgentes`, `tblProximasVencer` (`colUnidad`, `colComponente`, `colGrupo`, `colDias`) |
| `onAction` | `#reintentar` |
| Métodos de datos | `mostrarResumen(…)`, `mostrarGrupo(label, cantidad, existenciaBaja)`, `mostrarSolicitudesUrgentes(lista)` |
| Muestras | Indicadores 24, 38, 3 y 2; grupos O−, A−, B− y AB− en rojo; SOL-014 «1 disponible» y SOL-015 «Sin existencias»; U-024, U-030 y U-031 por vencer. El rojo de los grupos, la disponibilidad y el color de los días vienen en la muestra. |

### Donantes · `donantes-view.fxml`

| Parte | Detalle |
|---|---|
| Nodos | `txtFiltroNombre`, `cmbFiltroGrupo`, `cmbFiltroDepartamento`, `cmbFiltroEstado`, `btnLimpiarFiltros`, `tblDonantes` (`colCedula`, `colNombre`, `colGrupo`, `colDepartamento`, `colEstado`, `colAptitud`), `boxFicha`, `lblTituloFicha`, `lblInfoBaja`, `boxResumen` (`lblUltimaDonacion`, `lblTotalDonaciones`, `lblAptitud`), `txtCedula`, `txtNombres`, `txtApellidos`, `dpFechaNacimiento`, `cmbSexo`, `cmbGrupo`, `cmbDepartamento`, `txtTelefono`, `txtCorreo`, `dpFinImpedimento`, `txtMotivoImpedimento`, `boxBaja` (`GridPane`), `dpFechaBaja`, `txtMotivoBaja`, `btnNuevo`, `btnCarnetPdf`, `btnDarBaja`, `btnReactivar`, `btnCancelarBaja`, `btnConfirmarBaja`, `lblResultado`, `btnGuardar` |
| Mensajes | `lblErrorCedula`, `lblErrorNombres`, `lblErrorApellidos`, `lblErrorFechaNacimiento`, `lblErrorSexo`, `lblErrorGrupo`, `lblErrorDepartamento`, `lblErrorTelefono`, `lblErrorCorreo`, `lblErrorFinImpedimento`, `lblErrorMotivoImpedimento`, `lblErrorFechaBaja`, `lblErrorMotivoBaja` |
| `onAction` | `#nuevoDonante`, `#aplicarFiltros`, `#limpiarFiltros`, `#guardarDonante`, `#darDeBaja`, `#confirmarBaja`, `#cancelarBaja`, `#reactivar`, `#generarCarnetPdf`, `#reintentar` |
| Esquema | `cedula`, `nombres`, `apellidos`, `fecha_nacimiento`, `sexo`, `grupo_abo` + `factor_rh` (`cmbGrupo`), `departamento_id`, `telefono`, `correo`, `impedimento_hasta`, `impedimento_motivo`, `activo`, `fecha_baja` (`dpFechaBaja`, hoy por defecto) y `motivo_baja` (`txtMotivoBaja`). Última donación y total, de `v_donante_ultima_donacion`. |
| Validación | La hace `DonanteService.validar` y `validarBaja`: cédula `000-000000-0000A` y correo con los formatos de sus CHECK; nombres, apellidos, nacimiento, sexo, grupo y departamento obligatorios; teléfono con dígitos, espacios, `-`, `+` o paréntesis; motivo de impedimento solo con fecha de fin; nacimiento no futuro y posterior a 1900; fecha y motivo de baja obligatorios. La edad de 18 a 65 años no se valida: es regla de aptitud (E). |
| Datos | Desde C1, `DonanteService` en un `Task` (ver `docs/PRUEBAS.md`, T01). La columna y el campo de aptitud muestran «Pendiente» hasta integrar Donaciones (E). |

### Donaciones · `donaciones-view.fxml`

| Parte | Detalle |
|---|---|
| Nodos | `boxRegistro`, `txtCedula`, `btnBuscar`, `lblSinDonante`, `boxDonante`, `lblNombreDonante`, `lblDatosDonante`, `lblAptitud`, `lblMotivo`, `dpFecha`, `cmbCampania`, `chkGlobulosRojos`, `chkPlasma`, `chkPlaquetas`, `txtObservaciones`, `btnConstanciaPdf`, `btnRegistrar`, `tblHistorial` (`colFecha`, `colCampania`, `colUnidades`) |
| Mensajes | `lblErrorCedula`, `lblErrorFecha`, `lblErrorUnidades` |
| `onAction` | `#buscarDonante` (campo y botón), `#registrarDonacion`, `#generarConstanciaPdf`, `#reintentar` |
| Esquema | `donacion.fecha_donacion`, `campania_id` (opcional), `observaciones`; una `unidad_sanguinea` por casilla marcada. |
| Validación | Cédula obligatoria y existente, fecha no futura y al menos una unidad. «Registrar» se habilita solo si la muestra dice que el donante es apto; si no, se muestra el motivo. |
| Muestras | Los donantes Ana, Bruno, Carla y Elena, con su historial. Campañas C, B y A (sin las planificadas ni la cancelada). |

### Inventario · `inventario-view.fxml`

| Parte | Detalle |
|---|---|
| Nodos | `cmbFiltroComponente`, `cmbFiltroGrupo`, `cmbFiltroDestino`, `cmbFiltroCaducidad`, `btnLimpiarFiltros`, `tblUnidades` (`colUnidad`, `colComponente`, `colGrupo`, `colVencimiento`, `colDias`, `colDestino`), `boxDescarte`, `lblUnidadSeleccionada`, `txtMotivo`, `lblErrorMotivo`, `btnDescartar`, `btnInformePdf` |
| `onAction` | `#aplicarFiltros` (los 4 combos), `#limpiarFiltros`, `#descartarUnidad`, `#generarInformePdf`, `#reintentar` |
| Esquema | `unidad_sanguinea.componente`, `grupo_abo` + `factor_rh`, `fecha_vencimiento`, `destino` y `motivo_descarte` (`txtMotivo`; la fecha del descarte la pone el servicio). |
| Muestras | 11 unidades. U-024, U-030 y U-031 coinciden con el Inicio; U-029 es la asignada a SOL-014 y U-022 la asignada a SOL-012; U-018 está vencida y sigue disponible. La columna de días no se ordena; se ordena por vencimiento. |

### Solicitudes · `solicitudes-view.fxml`

| Parte | Detalle |
|---|---|
| Nodos | `btnNuevaSolicitud`, `tblSolicitudes` (`colCodigo`, `colFecha`, `colHospital`, `colComponente`, `colGrupo`, `colCantidad`, `colPrioridad`, `colSaldo`, `colEstado`), `boxDetalle`, `lblTituloDetalle`, `lblHospitalDetalle`, `lblPedidoDetalle`, `lblSaldoDetalle`, `lblObservacionesDetalle`, `lblUnidadesAsignadas`, `tblPropuestas` (`colPropuestaUnidad`, `colPropuestaGrupo`, `colPropuestaVence`), `btnVerCandidatos`, `btnConfirmar`, `tblCandidatos` (`colCandidatoNombre`, `colCandidatoGrupo`, `colCandidatoDepartamento`, `colCandidatoAptitud`), `lblSinCandidatos`, `boxNuevaSolicitud`, `cmbHospital`, `cmbComponente`, `cmbGrupoReceptor`, `txtCantidad`, `cmbPrioridad`, `dpFechaSolicitud`, `txtObservaciones`, `btnCancelarSolicitud`, `btnGuardarSolicitud` |
| Mensajes | `lblErrorHospital`, `lblErrorComponente`, `lblErrorGrupoReceptor`, `lblErrorCantidad`, `lblErrorFechaSolicitud` |
| `onAction` | `#nuevaSolicitud`, `#verCandidatos`, `#confirmarUnidades`, `#cancelarSolicitud`, `#guardarSolicitud`, `#reintentar` |
| Estados propios | Sin solicitudes se oculta el detalle. «Confirmar n unidades» cambia según las propuestas marcadas y se deshabilita con ninguna. |
| Esquema | `solicitud.hospital_id`, `componente`, `grupo_abo` + `factor_rh` (`cmbGrupoReceptor`), `cantidad`, `prioridad`, `fecha_solicitud` y `observaciones`; saldo y estado de `v_solicitud_saldo`. |
| Muestras | SOL-012 a SOL-015. SOL-014 como en la maqueta: urgente, «Faltan 2», U-029 asignada, U-031 propuesta y la candidata Carla. |

### Campañas · `campanias-view.fxml`

| Parte | Detalle |
|---|---|
| Nodos | `btnNueva`, `txtFiltroCampania`, `cmbFiltroEstado`, `btnLimpiarFiltros`, `tblCampanias` (`colNombre`, `colLugar`, `colInicio`, `colEstado`), `boxFicha`, `lblTituloFicha`, `txtNombre`, `txtBuscarLocalidad`, `pgrLocalidad`, `btnBuscarLocalidad`, `lstLocalidades`, `lblLocalidadVacia`, `lblErrorLocalidad`, `chkEdicionManual`, `txtLugar`, `cmbDepartamento`, `dpInicio`, `dpFin`, `boxFeriado`, `pgrFeriado`, `lblFeriado`, `txtMeta`, `cmbEstado`, `btnGuardar` |
| Mensajes | `lblErrorNombre`, `lblErrorLugar`, `lblErrorDepartamento`, `lblErrorInicio`, `lblErrorFin`, `lblErrorMeta`, `lblErrorEstado` |
| `onAction` | `#nuevaCampania`, `#aplicarFiltros`, `#limpiarFiltros`, `#buscarLocalidad` (campo y botón), `#cambiarEdicionManual`, `#revisarFeriados` (los dos DatePicker), `#guardarCampania`, `#reintentar` |
| Estados propios | Localidad: `mostrarCargaLocalidad(boolean)`, `mostrarLocalidades(lista)`, `mostrarLocalidadesVacias()`, `mostrarErrorLocalidad(String)`, `ocultarResultadosLocalidad()`. Feriado: `mostrarCargaFeriado(boolean)`, `mostrarAvisoFeriado(String)`, `mostrarErrorFeriado(String)`, `ocultarFeriado()`. Lugar y departamento se llenan al elegir una localidad y solo se editan con «Escribir el lugar y el departamento a mano». |
| Esquema | `campania.nombre`, `lugar`, `departamento_id`, `fecha_inicio`, `fecha_fin`, `meta_unidades` y `estado` (`PLANIFICADA`, `EN_CURSO`, `FINALIZADA`, `CANCELADA`); `latitud` y `longitud` llegan de la geocodificación. La columna Lugar muestra «lugar · departamento». |
| Validación | Nombre, lugar, departamento, fechas, meta y estado obligatorios; fin no anterior al inicio; meta entera mayor que cero. |
| Datos | Desde C2, `CampaniaService` en un `Task` (ver `docs/arquitectura/entrega-C2.md`). Se retiraron las localidades y los feriados de muestra: hasta la entrega D, «Buscar» activa la edición manual y no se muestra ningún feriado. |

### Hospitales · `hospitales-view.fxml`

| Parte | Detalle |
|---|---|
| Nodos | `btnNuevo`, `tblHospitales` (`colNombre`, `colDepartamento`, `colTelefono`, `colEstado`), `boxFicha`, `lblTituloFicha`, `txtNombre`, `cmbDepartamento`, `txtTelefono`, `chkActivo`, `btnGuardar` |
| Mensajes | `lblErrorNombre`, `lblErrorDepartamento` |
| `onAction` | `#nuevoHospital`, `#guardarHospital`, `#reintentar` |
| Esquema | `hospital.nombre`, `departamento_id`, `telefono` y `activo`. |
| Datos | Desde C2, `HospitalService` en un `Task` (ver `docs/arquitectura/entrega-C2.md`). |

## Qué se verificó y qué no

Probado el 29 nov 2026 en Windows 11, con Java 21.0.13 y JavaFX 21.0.6:

- `.\mvnw.cmd clean verify` termina en BUILD SUCCESS.
- Con un programa de prueba temporal, fuera del repositorio, que carga `main-view.fxml` desde el módulo compilado sin mostrar la ventana:
  - Las 7 vistas abren desde la barra lateral con su título. Cada `onAction` existe: si faltara uno, el FXML no cargaría.
  - Pulsar el módulo activo no lo recarga. Una vista rota a propósito, solo en `target/`, muestra el aviso rojo y se vuelve a cargar al pulsarla una vez corregida.
  - A 1200 × 700 y a 1024 × 640 (área útil de 1008 × 601) todo cabe. Con todos los errores visibles, la tabla de Donantes se reduce y la ficha de Campañas se desplaza.
  - Los cuatro estados se ven en cada vista y «Reintentar» oculta los avisos.
  - Filtros, validaciones y flujos dan lo esperado con las muestras (B-FORMULARIOS en `docs/PRUEBAS.md`).
  - Tab, simulado con eventos de teclado, recorre en orden visual las 6 vistas con formulario; Mayús+Tab se comprobó en Donantes e Inventario.
  - Las fechas se muestran como 02/12/2026; se acepta «2/12/2026» y se rechaza «31/02/2026».
  - No hay advertencias de CSS.
- Las 37 capturas `B-*.png` salen del mismo programa.

Comprobado a mano con la ventana real, en IntelliJ IDEA 2026.3.0.1 (B-VENTANA y B-SCENEBUILDER en `docs/PRUEBAS.md`):

- La aplicación abre desde `Launcher` sin excepciones y las 7 vistas cargan desde la barra lateral.
- La ventana no baja de 1024 × 640.
- El foco avanza con Tab y se ve en el control activo. Enter en un filtro o en una tabla no guarda; dentro de la ficha de Donantes ejecuta Guardar: vacía muestra los mensajes y lleva el foco a la cédula, y con datos válidos los mensajes desaparecen.
- Los FXML abren en el Scene Builder integrado con sus estilos, y cambiar y deshacer un texto no altera los archivos.
- Una vista inexistente muestra el aviso amarillo «Este módulo todavía no está disponible.» con el título del módulo (corrección pedida en la revisión del PR).

**No verificado todavía:** la interfaz con datos reales, que llega cuando cada módulo se conecte a su servicio.

## Avisos para quien conecte los datos

- **Servicio.** `cargarMuestras()` se cambia por la llamada al servicio, fuera del hilo de JavaFX (por ejemplo, con un `Task`), usando `mostrarCarga`, `mostrarDesconexion` y `mostrarError`. Los resultados se aplican a la vista en el hilo de JavaFX.
- **Fechas de las muestras.** Los días restantes están tomados al 28/11/2026 y no se recalculan: abiertas otro día, no cuadran con la fecha actual.
- **Grupo y sexo.** La UI muestra el grupo como «O−» y el sexo como «Femenino» o «Masculino». El servicio los traduce a `grupo_abo` + `factor_rh` y a `F`/`M`.
- **Etiquetas.** El texto y la variante de las etiquetas que dependen de una regla (aptitud, días restantes, disponibilidad, existencias bajas del Inicio) los decide el servicio; el controlador solo los presenta con `Etiqueta`. Los colores de valores guardados (activo, destino, prioridad, estado) se asignan en el controlador.
- **Coordenadas.** Una campaña con el lugar escrito a mano se guarda sin coordenadas, porque V004 exige las dos o ninguna (`ck_campania_coordenadas`).
- **Unidades vencidas.** En Inventario, una unidad vencida aún figura como «Disponible», porque ese es su destino en la tabla. El servicio debe distinguirla y sacarla del stock elegible; las muestras la marcan con la caducidad «Vencida».
- **Compatibilidad.** SOL-015 sigue la maqueta (sin unidades propuestas y «Sin existencias» en el Inicio), pero con la matriz ABO/Rh completa un receptor AB− puede recibir A−, B− y O− (F2).
- **Módulos.** El paquete `ui` solo se usa desde los controladores y no está abierto en `module-info.java`. Si una vista llegara a usar una clase de `ui` en el FXML, habría que abrirlo a `javafx.fxml`.

## Decisiones

1. **Paquete `ui`**, aprobado por Erving: componentes reutilizables solo de presentación y estilos. Las reglas que deciden estados, aptitud o vencimientos quedan en cada módulo.
2. **Encabezado dentro de cada vista**, no en la ventana principal: cada módulo controla su título, su indicador de carga y su acción principal, y se ve completo en Scene Builder.
3. **Tamaño mínimo de 1024 × 640 y sin librerías visuales** (solo controles estándar de JavaFX y CSS propio, sin Ikonli, ControlsFX ni ValidatorFX), como propuesta para cerrar D03.
4. **Enter solo dentro de su formulario**: el `defaultButton` se activa con el foco dentro del formulario, para que Enter en un filtro o en una tabla no guarde.
5. **El módulo activo no se recarga** al pulsarlo de nuevo, salvo que haya fallado, para poder reintentar.
6. **Solo se descartan unidades disponibles** (escenario S3): con una asignada o ya descartada, el panel de descarte queda deshabilitado y explica por qué, en línea con los destinos terminales de la entrega A.
