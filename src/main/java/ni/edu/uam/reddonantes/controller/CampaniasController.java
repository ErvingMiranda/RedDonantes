package ni.edu.uam.reddonantes.controller;

import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import ni.edu.uam.reddonantes.integration.ClienteFeriados;
import ni.edu.uam.reddonantes.integration.ClienteLocalidades;
import ni.edu.uam.reddonantes.integration.Feriado;
import ni.edu.uam.reddonantes.integration.Localidad;
import ni.edu.uam.reddonantes.integration.ServicioExternoException;
import ni.edu.uam.reddonantes.model.Campania;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.EstadoCampania;
import ni.edu.uam.reddonantes.service.CampaniaService;
import ni.edu.uam.reddonantes.service.ConflictoException;
import ni.edu.uam.reddonantes.service.ServicioException;
import ni.edu.uam.reddonantes.service.ValidacionException;
import ni.edu.uam.reddonantes.ui.BotonPredeterminado;
import ni.edu.uam.reddonantes.ui.CeldaBotonCombo;
import ni.edu.uam.reddonantes.ui.CeldaEtiqueta;
import ni.edu.uam.reddonantes.ui.CeldaFecha;
import ni.edu.uam.reddonantes.ui.Etiqueta;
import ni.edu.uam.reddonantes.ui.FormatoFecha;
import ni.edu.uam.reddonantes.ui.VarianteEtiqueta;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class CampaniasController {
    private static final System.Logger REGISTRO = System.getLogger(CampaniasController.class.getName());
    private static final String TODOS_LOS_ESTADOS = "Todos";
    private static final int FERIADOS_EN_EL_AVISO = 3;
    // Compartidos entre aperturas de la vista: la caché de feriados dura toda la sesión.
    private static final ClienteLocalidades LOCALIDADES = new ClienteLocalidades();
    private static final ClienteFeriados FERIADOS = new ClienteFeriados();

    @FXML private ProgressIndicator pgrCarga;
    @FXML private HBox boxDesconexion;
    @FXML private Label lblDesconexion;
    @FXML private Label lblError;
    @FXML private TextField txtFiltroCampania;
    @FXML private ComboBox<String> cmbFiltroEstado;
    @FXML private TableView<Campania> tblCampanias;
    @FXML private TableColumn<Campania, String> colNombre;
    @FXML private TableColumn<Campania, String> colLugar;
    @FXML private TableColumn<Campania, LocalDate> colInicio;
    @FXML private TableColumn<Campania, Etiqueta> colEstado;
    @FXML private VBox boxFicha;
    @FXML private Label lblTituloFicha;
    @FXML private TextField txtNombre;
    @FXML private Label lblErrorNombre;
    @FXML private TextField txtBuscarLocalidad;
    @FXML private ProgressIndicator pgrLocalidad;
    @FXML private Button btnBuscarLocalidad;
    @FXML private ListView<Localidad> lstLocalidades;
    @FXML private Label lblLocalidadVacia;
    @FXML private Label lblErrorLocalidad;
    @FXML private CheckBox chkEdicionManual;
    @FXML private TextField txtLugar;
    @FXML private Label lblErrorLugar;
    @FXML private ComboBox<Departamento> cmbDepartamento;
    @FXML private Label lblErrorDepartamento;
    @FXML private DatePicker dpInicio;
    @FXML private Label lblErrorInicio;
    @FXML private DatePicker dpFin;
    @FXML private Label lblErrorFin;
    @FXML private HBox boxFeriado;
    @FXML private ProgressIndicator pgrFeriado;
    @FXML private Label lblFeriado;
    @FXML private TextField txtMeta;
    @FXML private Label lblErrorMeta;
    @FXML private ComboBox<EstadoCampania> cmbEstado;
    @FXML private Label lblErrorEstado;
    @FXML private Button btnGuardar;

    private final CampaniaService campaniaService;
    private final ClienteLocalidades clienteLocalidades;
    private final ClienteFeriados clienteFeriados;
    private final ObservableList<Campania> campanias = FXCollections.observableArrayList();
    private final FilteredList<Campania> campaniasFiltradas = new FilteredList<>(campanias);
    private Control campoConError;
    // Id de la campaña que está en la ficha; null mientras es una nueva.
    private Long idEnEdicion;
    // Coordenadas de la localidad elegida en la búsqueda (entrega D). Quedan vacías si el lugar se escribe a mano.
    private BigDecimal latitud;
    private BigDecimal longitud;
    // Al recargar o filtrar la tabla, la selección cambia sola; esta marca evita que eso toque lo escrito en la ficha.
    private boolean actualizandoTabla;
    // Mismo esquema que Donantes: el indicador de carga sigue visible mientras quede alguna tarea, y solo la
    // consulta más reciente llena la tabla o muestra su error.
    private int tareasEnCurso;
    private long ultimaConsulta;
    // El mismo criterio para los servicios REST: solo la búsqueda y la revisión de feriados más recientes tocan
    // la ficha. Cambiar el texto buscado, las fechas o la ficha deja sin efecto las respuestas pendientes.
    private long ultimaBusquedaLocalidad;
    private long ultimaRevisionFeriados;
    // Mientras se llena la ficha, los DatePicker cambian uno por uno; los feriados se revisan una vez al final.
    private boolean llenandoFicha;

    public CampaniasController() {
        this(new CampaniaService(), LOCALIDADES, FERIADOS);
    }

    // Las pruebas de la vista pasan un servicio y clientes REST cuyas respuestas controlan.
    CampaniasController(CampaniaService campaniaService, ClienteLocalidades clienteLocalidades,
                        ClienteFeriados clienteFeriados) {
        this.campaniaService = campaniaService;
        this.clienteLocalidades = clienteLocalidades;
        this.clienteFeriados = clienteFeriados;
    }

    @FXML
    private void initialize() {
        tblCampanias.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colNombre.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().getNombre()));
        colLugar.setCellValueFactory(fila -> new SimpleStringProperty(
                fila.getValue().getLugar() + " · " + fila.getValue().getDepartamento().getNombre()));
        colInicio.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().getFechaInicio()));
        colInicio.setCellFactory(columna -> new CeldaFecha<>());
        colEstado.setCellValueFactory(fila -> new SimpleObjectProperty<>(etiquetaEstado(fila.getValue().getEstado())));
        colEstado.setCellFactory(columna -> new CeldaEtiqueta<>());

        SortedList<Campania> campaniasOrdenadas = new SortedList<>(campaniasFiltradas);
        campaniasOrdenadas.comparatorProperty().bind(tblCampanias.comparatorProperty());
        tblCampanias.setItems(campaniasOrdenadas);
        txtFiltroCampania.textProperty().addListener((propiedad, antes, ahora) -> aplicarFiltros());
        tblCampanias.getSelectionModel().selectedItemProperty().addListener((propiedad, antes, campania) -> {
            if (!actualizandoTabla) {
                mostrarEnFicha(campania);
            }
        });
        lstLocalidades.getSelectionModel().selectedItemProperty()
                .addListener((propiedad, antes, localidad) -> elegirLocalidad(localidad));
        lstLocalidades.setCellFactory(lista -> new CeldaLocalidad());
        txtBuscarLocalidad.textProperty().addListener((propiedad, antes, ahora) -> descartarBusquedaLocalidad());

        cmbDepartamento.setButtonCell(new CeldaBotonCombo<>(cmbDepartamento));
        cmbEstado.setButtonCell(new CeldaBotonCombo<>(cmbEstado));
        cmbEstado.getItems().setAll(EstadoCampania.values());
        cmbFiltroEstado.getItems().add(TODOS_LOS_ESTADOS);
        for (EstadoCampania estado : EstadoCampania.values()) {
            cmbFiltroEstado.getItems().add(estado.toString());
        }
        cmbFiltroEstado.getSelectionModel().selectFirst();
        FormatoFecha.aplicarA(dpInicio);
        FormatoFecha.aplicarA(dpFin);

        // Enter guarda solo con el foco en la ficha; en el campo de localidad, Enter busca.
        BotonPredeterminado.soloDentroDe(btnGuardar, boxFicha);

        mostrarEnFicha(null);
        cargarDatos();
    }

    private void cargarDatos() {
        // El catálogo de departamentos no cambia (V003, solo lectura): se carga una vez. Volver a llenar el combo
        // borraría el departamento ya elegido en la ficha.
        boolean cargarCatalogo = cmbDepartamento.getItems().isEmpty();
        long consulta = ++ultimaConsulta;
        ejecutarEnSegundoPlano(
                () -> new DatosVista(cargarCatalogo ? campaniaService.listarDepartamentos() : List.of(), campaniaService.listar()),
                datos -> {
                    if (cargarCatalogo && cmbDepartamento.getItems().isEmpty()) {
                        cmbDepartamento.getItems().setAll(datos.departamentos());
                    }
                    // Una consulta anterior que termina tarde no reemplaza la lista ni los avisos actuales.
                    if (consulta == ultimaConsulta) {
                        mostrarCampanias(datos.campanias());
                    }
                },
                error -> {
                    if (consulta == ultimaConsulta) {
                        mostrarFallo(error, "");
                    }
                });
    }

    private void mostrarCampanias(List<Campania> lista) {
        sinTocarLaFicha(() -> {
            if (lista.isEmpty()) {
                mostrarVacio();
            } else {
                campanias.setAll(lista);
            }
        });
    }

    // El filtro se aplica sobre la lista ya cargada: responde al escribir sin consultar la base en cada tecla.
    // No cambia la ficha: un borrador se conserva aunque su campaña quede oculta, y Limpiar no la vacía.
    @FXML
    private void aplicarFiltros() {
        String texto = txtFiltroCampania.getText().trim().toLowerCase();
        String estado = cmbFiltroEstado.getValue();
        boolean todosLosEstados = estado == null || estado.equals(TODOS_LOS_ESTADOS);
        sinTocarLaFicha(() -> campaniasFiltradas.setPredicate(campania -> (campania.getNombre().toLowerCase().contains(texto)
                || campania.getLugar().toLowerCase().contains(texto)
                || campania.getDepartamento().getNombre().toLowerCase().contains(texto))
                && (todosLosEstados || campania.getEstado().toString().equals(estado))));
    }

    // Cambia las filas de la tabla sin que la selección automática cargue otra campaña en la ficha, y vuelve a
    // marcar la que se está editando si está visible. Una ficha nueva sigue sin selección.
    private void sinTocarLaFicha(Runnable cambioDeFilas) {
        actualizandoTabla = true;
        try {
            cambioDeFilas.run();
            tblCampanias.getSelectionModel().clearSelection();
            if (idEnEdicion != null) {
                tblCampanias.getItems().stream()
                        .filter(campania -> campania.getId().equals(idEnEdicion))
                        .findFirst()
                        .ifPresent(campania -> tblCampanias.getSelectionModel().select(campania));
            }
        } finally {
            actualizandoTabla = false;
        }
    }

    @FXML
    private void limpiarFiltros() {
        txtFiltroCampania.clear();
        cmbFiltroEstado.getSelectionModel().selectFirst();
    }

    @FXML
    private void nuevaCampania() {
        tblCampanias.getSelectionModel().clearSelection();
        mostrarEnFicha(null);
        txtNombre.requestFocus();
    }

    // Consulta Open-Meteo en segundo plano. Los resultados solo se muestran: el operador elige uno.
    @FXML
    private void buscarLocalidad() {
        descartarBusquedaLocalidad();
        String texto = txtBuscarLocalidad.getText().strip();
        if (texto.isEmpty()) {
            mostrarErrorLocalidad("Escriba un municipio o un departamento para buscar.");
            return;
        }
        if (texto.length() > ClienteLocalidades.LARGO_MAXIMO) {
            mostrarErrorLocalidad("Escriba como máximo " + ClienteLocalidades.LARGO_MAXIMO + " caracteres para buscar.");
            return;
        }
        long busqueda = ultimaBusquedaLocalidad;
        mostrarCargaLocalidad(true);
        TareaSegundoPlano.ejecutar(() -> clienteLocalidades.buscar(texto),
                localidades -> {
                    if (busqueda == ultimaBusquedaLocalidad) {
                        mostrarCargaLocalidad(false);
                        if (localidades.isEmpty()) {
                            mostrarLocalidadesVacias();
                        } else {
                            mostrarLocalidades(localidades);
                        }
                    }
                },
                error -> {
                    if (busqueda == ultimaBusquedaLocalidad) {
                        mostrarCargaLocalidad(false);
                        avisarFalloLocalidad(error);
                    }
                });
    }

    // Una búsqueda pendiente deja de valer y sus resultados se retiran. Se llama al buscar otra vez, al cambiar
    // el texto buscado y al cambiar de ficha.
    private void descartarBusquedaLocalidad() {
        ultimaBusquedaLocalidad++;
        mostrarCargaLocalidad(false);
        ocultarResultadosLocalidad();
    }

    // Sin el servicio se sigue pudiendo guardar con el lugar escrito a mano. Si la ficha ya tiene una localidad
    // elegida, se conserva con sus coordenadas: una búsqueda fallida no la borra.
    private void avisarFalloLocalidad(Throwable error) {
        String motivo = mensajeDeServicioExterno(error);
        if (latitud == null) {
            mostrarErrorLocalidad(motivo + " Escriba el lugar y el departamento a mano.");
            chkEdicionManual.setSelected(true);
            cambiarEdicionManual();
        } else {
            mostrarErrorLocalidad(motivo + " Se conserva la localidad ya elegida.");
        }
    }

    // Un lugar escrito a mano no tiene coordenadas: las de una localidad elegida antes ya no le corresponden.
    @FXML
    private void cambiarEdicionManual() {
        boolean manual = chkEdicionManual.isSelected();
        txtLugar.setDisable(!manual);
        cmbDepartamento.setDisable(!manual);
        if (manual) {
            latitud = null;
            longitud = null;
            // Así la misma localidad se puede volver a elegir de la lista.
            lstLocalidades.getSelectionModel().clearSelection();
        }
    }

    // Consulta Nager.Date en segundo plano con las fechas de la ficha. Un feriado solo avisa: guardarCampania no
    // lo consulta y nunca se bloquea por él.
    @FXML
    private void revisarFeriados() {
        if (llenandoFicha) {
            return;
        }
        long revision = ++ultimaRevisionFeriados;
        LocalDate inicio = dpInicio.getValue();
        LocalDate fin = dpFin.getValue();
        // Fechas incompletas o invertidas: no se consulta; la validación lo señala al guardar.
        if (inicio == null || fin == null || fin.isBefore(inicio)) {
            ocultarFeriado();
            return;
        }
        if (fin.getYear() - inicio.getYear() >= ClienteFeriados.MAXIMO_ANIOS) {
            mostrarFeriado("No se revisaron los feriados: el intervalo abarca más de " + ClienteFeriados.MAXIMO_ANIOS
                    + " años. Revise las fechas.", "texto-secundario");
            return;
        }
        mostrarCargaFeriado(true);
        TareaSegundoPlano.ejecutar(() -> clienteFeriados.feriadosEntre(inicio, fin),
                feriados -> {
                    if (revision == ultimaRevisionFeriados) {
                        if (feriados.isEmpty()) {
                            ocultarFeriado();
                        } else {
                            mostrarAvisoFeriado(textoFeriados(feriados));
                        }
                    }
                },
                error -> {
                    if (revision == ultimaRevisionFeriados) {
                        mostrarErrorFeriado("No fue posible verificar los feriados. " + mensajeDeServicioExterno(error));
                    }
                });
    }

    // Un feriado regional se presenta con sus regiones y no como si fuera de toda Nicaragua.
    static String textoFeriados(List<Feriado> feriados) {
        if (feriados.size() == 1) {
            Feriado feriado = feriados.get(0);
            return "⚠ El " + FormatoFecha.formatear(feriado.fecha()) + " es feriado: " + descripcion(feriado) + ".";
        }
        String lista = feriados.stream()
                .limit(FERIADOS_EN_EL_AVISO)
                .map(feriado -> FormatoFecha.formatear(feriado.fecha()) + ", " + descripcion(feriado))
                .collect(Collectors.joining("; "));
        int restantes = feriados.size() - FERIADOS_EN_EL_AVISO;
        return "⚠ Hay " + feriados.size() + " feriados en las fechas elegidas: " + lista
                + (restantes > 0 ? "; y " + restantes + " más." : ".");
    }

    private static String descripcion(Feriado feriado) {
        if (feriado.nacional()) {
            return feriado.nombreLocal();
        }
        return feriado.nombreLocal() + " (feriado regional"
                + (feriado.regiones().isEmpty() ? "" : ": " + String.join(", ", feriado.regiones())) + ")";
    }

    // Los clientes REST dan un mensaje listo para el operador; lo demás es inesperado y se registra.
    private static String mensajeDeServicioExterno(Throwable error) {
        if (error instanceof ServicioExternoException) {
            return error.getMessage();
        }
        REGISTRO.log(System.Logger.Level.ERROR, "Error inesperado al consultar un servicio externo", error);
        return "Ocurrió un error inesperado al consultar el servicio.";
    }

    @FXML
    private void guardarCampania() {
        limpiarErrores();
        ocultarAvisos();
        validarFicha();
        if (campoConError != null) {
            return;
        }
        Campania campania = leerFicha();
        mostrarGuardando(true);
        ejecutarEnSegundoPlano(() -> campaniaService.guardar(campania), this::terminarGuardado,
                this::avisarFalloAlGuardar);
    }

    // Cuenta las tareas pendientes para el indicador de carga. El contador baja antes de aplicar el resultado,
    // así un error al mostrarlo no lo deja desajustado.
    private <T> void ejecutarEnSegundoPlano(Callable<T> operacion, Consumer<T> alTerminar,
                                            Consumer<Throwable> alFallar) {
        tareasEnCurso++;
        mostrarCarga(true);
        TareaSegundoPlano.ejecutar(operacion,
                resultado -> {
                    terminarTarea();
                    alTerminar.accept(resultado);
                },
                error -> {
                    terminarTarea();
                    alFallar.accept(error);
                });
    }

    private void terminarTarea() {
        tareasEnCurso--;
        mostrarCarga(tareasEnCurso > 0);
    }

    // Lo que escribe el operador, para marcar cada campo. Las reglas completas las vuelve a revisar CampaniaService.
    private void validarFicha() {
        if (txtNombre.getText().isBlank()) {
            marcarError(txtNombre, lblErrorNombre, "Escriba el nombre de la campaña.");
        }
        if (txtLugar.getText().isBlank()) {
            marcarError(txtLugar, lblErrorLugar, "Busque la localidad o escríbala a mano.");
        }
        if (cmbDepartamento.getValue() == null) {
            marcarError(cmbDepartamento, lblErrorDepartamento, "Elija el departamento.");
        }
        LocalDate inicio = dpInicio.getValue();
        LocalDate fin = dpFin.getValue();
        if (inicio == null) {
            marcarError(dpInicio, lblErrorInicio, "Elija la fecha de inicio.");
        }
        if (fin == null) {
            marcarError(dpFin, lblErrorFin, "Elija la fecha de fin.");
        } else if (inicio != null && fin.isBefore(inicio)) {
            marcarError(dpFin, lblErrorFin, "El fin no puede ser anterior al inicio.");
        }
        if (leerMeta() == null) {
            marcarError(txtMeta, lblErrorMeta, "Escriba una meta entera mayor que cero.");
        }
        if (cmbEstado.getValue() == null) {
            marcarError(cmbEstado, lblErrorEstado, "Elija el estado.");
        }
    }

    // Tras guardar se recarga la tabla desde la base: así se ve lo que de verdad quedó persistido.
    private void terminarGuardado(Campania guardada) {
        mostrarGuardando(false);
        mostrarEnFicha(guardada);
        cargarDatos();
    }

    private void avisarFalloAlGuardar(Throwable error) {
        mostrarGuardando(false);
        mostrarFallo(error, " La ficha conserva lo escrito: pulse «Reintentar», revise la lista y vuelva a guardar.");
    }

    // Mismo criterio que Donantes: sin conexión, aviso con «Reintentar»; si la campaña ya no existe, se recarga
    // la lista; los demás rechazos, como aviso de error. Lo inesperado se registra con su causa.
    private void mostrarFallo(Throwable error, String siSinConexion) {
        if (error instanceof ValidacionException) {
            mostrarError(error.getMessage());
        } else if (error instanceof ConflictoException) {
            mostrarError(error.getMessage() + " Se muestran los datos actuales.");
            mostrarEnFicha(null);
            cargarDatos();
        } else if (error instanceof ServicioException servicio && servicio.isSinConexion()) {
            mostrarDesconexion(servicio.getMessage() + siSinConexion);
        } else if (error instanceof ServicioException) {
            mostrarError(error.getMessage());
        } else {
            REGISTRO.log(System.Logger.Level.ERROR, "Error inesperado en Campañas", error);
            mostrarError("Ocurrió un error inesperado. Intente de nuevo; si el problema sigue, avise al equipo.");
        }
    }

    @FXML
    private void reintentar() {
        ocultarAvisos();
        cargarDatos();
    }

    private void mostrarEnFicha(Campania campania) {
        limpiarErrores();
        txtBuscarLocalidad.clear();
        descartarBusquedaLocalidad();
        chkEdicionManual.setSelected(false);
        cambiarEdicionManual();
        llenandoFicha = true;
        idEnEdicion = campania == null ? null : campania.getId();
        if (campania == null) {
            lblTituloFicha.setText("Nueva campaña");
            txtNombre.clear();
            txtLugar.clear();
            cmbDepartamento.setValue(null);
            dpInicio.setValue(null);
            dpFin.setValue(null);
            txtMeta.clear();
            cmbEstado.setValue(null);
            latitud = null;
            longitud = null;
        } else {
            lblTituloFicha.setText("Editar campaña");
            txtNombre.setText(campania.getNombre());
            txtLugar.setText(campania.getLugar());
            cmbDepartamento.setValue(campania.getDepartamento());
            dpInicio.setValue(campania.getFechaInicio());
            dpFin.setValue(campania.getFechaFin());
            txtMeta.setText(String.valueOf(campania.getMetaUnidades()));
            cmbEstado.setValue(campania.getEstado());
            latitud = campania.getLatitud();
            longitud = campania.getLongitud();
        }
        llenandoFicha = false;
        revisarFeriados();
    }

    // Objeto nuevo con los datos de la ficha: si el guardado falla, la fila de la tabla no queda alterada.
    private Campania leerFicha() {
        Campania campania = new Campania();
        campania.setId(idEnEdicion);
        campania.setNombre(txtNombre.getText());
        campania.setLugar(txtLugar.getText());
        campania.setDepartamento(cmbDepartamento.getValue());
        campania.setFechaInicio(dpInicio.getValue());
        campania.setFechaFin(dpFin.getValue());
        campania.setMetaUnidades(leerMeta());
        campania.setEstado(cmbEstado.getValue());
        campania.setLatitud(latitud);
        campania.setLongitud(longitud);
        return campania;
    }

    // null si el texto no es un entero mayor que cero.
    private Integer leerMeta() {
        try {
            int meta = Integer.parseInt(txtMeta.getText().trim());
            return meta > 0 ? meta : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // Elegir una localidad sale de la edición manual: lugar y coordenadas vienen juntos de la búsqueda y
    // sustituyen a los anteriores. El departamento se busca en el catálogo; si no hay una correspondencia segura,
    // queda vacío y habilitado para que lo elija el operador.
    private void elegirLocalidad(Localidad localidad) {
        if (localidad == null) {
            return;
        }
        chkEdicionManual.setSelected(false);
        txtLugar.setDisable(true);
        txtLugar.setText(localidad.nombre());
        Departamento departamento = cmbDepartamento.getItems().stream()
                .filter(candidato -> ClienteLocalidades.mismoDepartamento(localidad.departamento(), candidato.getNombre()))
                .findFirst()
                .orElse(null);
        cmbDepartamento.setValue(departamento);
        cmbDepartamento.setDisable(departamento != null);
        latitud = localidad.latitud();
        longitud = localidad.longitud();
    }

    private void mostrarCargaLocalidad(boolean cargando) {
        mostrarNodo(pgrLocalidad, cargando);
        btnBuscarLocalidad.setDisable(cargando);
    }

    private void mostrarLocalidades(List<Localidad> localidades) {
        lstLocalidades.getItems().setAll(localidades);
        mostrarNodo(lstLocalidades, true);
    }

    private void mostrarLocalidadesVacias() {
        mostrarNodo(lblLocalidadVacia, true);
    }

    private void mostrarErrorLocalidad(String mensaje) {
        lblErrorLocalidad.setText(mensaje);
        mostrarNodo(lblErrorLocalidad, true);
    }

    private void ocultarResultadosLocalidad() {
        lstLocalidades.getItems().clear();
        mostrarNodo(lstLocalidades, false);
        mostrarNodo(lblLocalidadVacia, false);
        mostrarNodo(lblErrorLocalidad, false);
    }

    private void mostrarCargaFeriado(boolean cargando) {
        if (!cargando) {
            ocultarFeriado();
            return;
        }
        mostrarFeriado("Consultando feriados…", "texto-secundario");
        mostrarNodo(pgrFeriado, true);
    }

    private void mostrarAvisoFeriado(String mensaje) {
        mostrarFeriado(mensaje, "aviso");
    }

    private void mostrarErrorFeriado(String mensaje) {
        mostrarFeriado(mensaje, "mensaje-error");
    }

    private void mostrarFeriado(String mensaje, String estilo) {
        lblFeriado.setText(mensaje);
        lblFeriado.getStyleClass().removeAll("aviso", "mensaje-error", "texto-secundario");
        lblFeriado.getStyleClass().add(estilo);
        mostrarNodo(pgrFeriado, false);
        mostrarNodo(boxFeriado, true);
    }

    private void ocultarFeriado() {
        mostrarNodo(boxFeriado, false);
    }

    private static Etiqueta etiquetaEstado(EstadoCampania estado) {
        return switch (estado) {
            case EN_CURSO -> new Etiqueta(estado.toString(), VarianteEtiqueta.OK);
            case CANCELADA -> new Etiqueta(estado.toString(), VarianteEtiqueta.ERROR);
            default -> new Etiqueta(estado.toString(), VarianteEtiqueta.NEUTRA);
        };
    }

    // El indicador de carga lo lleva el contador de tareas; aquí solo se evita un segundo guardado simultáneo.
    private void mostrarGuardando(boolean guardando) {
        btnGuardar.setDisable(guardando);
    }

    private void marcarError(Control campo, Label mensaje, String texto) {
        campo.getStyleClass().add("campo-error");
        mensaje.setText(texto);
        mostrarNodo(mensaje, true);
        if (campoConError == null) {
            campoConError = campo;
            campo.requestFocus();
        }
    }

    private void limpiarErrores() {
        campoConError = null;
        for (Control campo : List.of(txtNombre, txtLugar, cmbDepartamento, dpInicio, dpFin, txtMeta, cmbEstado)) {
            campo.getStyleClass().remove("campo-error");
        }
        for (Label mensaje : List.of(lblErrorNombre, lblErrorLugar, lblErrorDepartamento, lblErrorInicio, lblErrorFin,
                lblErrorMeta, lblErrorEstado)) {
            mostrarNodo(mensaje, false);
        }
    }

    private void mostrarCarga(boolean cargando) {
        mostrarNodo(pgrCarga, cargando);
    }

    private void mostrarDesconexion(String mensaje) {
        lblDesconexion.setText(mensaje);
        mostrarNodo(boxDesconexion, true);
    }

    private void mostrarError(String mensaje) {
        lblError.setText(mensaje);
        mostrarNodo(lblError, true);
    }

    private void mostrarVacio() {
        campanias.clear();
    }

    private void ocultarAvisos() {
        mostrarNodo(boxDesconexion, false);
        mostrarNodo(lblError, false);
    }

    private static void mostrarNodo(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

    private record DatosVista(List<Departamento> departamentos, List<Campania> campanias) {
    }

    // La lista muestra el texto corto; las coordenadas, en la ayuda emergente, distinguen lugares homónimos.
    private static final class CeldaLocalidad extends ListCell<Localidad> {
        @Override
        protected void updateItem(Localidad localidad, boolean vacia) {
            super.updateItem(localidad, vacia);
            setText(vacia || localidad == null ? null : localidad.toString());
            setTooltip(vacia || localidad == null ? null : new Tooltip(localidad.detalle()));
        }
    }
}
