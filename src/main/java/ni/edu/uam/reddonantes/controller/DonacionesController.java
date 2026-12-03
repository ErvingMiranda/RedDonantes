package ni.edu.uam.reddonantes.controller;

import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import ni.edu.uam.reddonantes.model.Campania;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.Donacion;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.service.Aptitud;
import ni.edu.uam.reddonantes.service.ConflictoException;
import ni.edu.uam.reddonantes.service.DonacionService;
import ni.edu.uam.reddonantes.service.DonacionService.ConsultaDonante;
import ni.edu.uam.reddonantes.service.InformeService;
import ni.edu.uam.reddonantes.service.ServicioException;
import ni.edu.uam.reddonantes.service.ValidacionException;
import ni.edu.uam.reddonantes.ui.BotonPredeterminado;
import ni.edu.uam.reddonantes.ui.CeldaBotonCombo;
import ni.edu.uam.reddonantes.ui.CeldaEtiqueta;
import ni.edu.uam.reddonantes.ui.CeldaFecha;
import ni.edu.uam.reddonantes.ui.Etiqueta;
import ni.edu.uam.reddonantes.ui.FormatoFecha;
import ni.edu.uam.reddonantes.ui.VarianteEtiqueta;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class DonacionesController implements ModificaDatosInicio {

    private Runnable actualizarInicio = () -> {};
    private static final System.Logger REGISTRO = System.getLogger(DonacionesController.class.getName());
    private static final OpcionCampania SIN_CAMPANIA = new OpcionCampania("Sin campaña", null);

    @FXML private ProgressIndicator pgrCarga;
    @FXML private HBox boxDesconexion;
    @FXML private Label lblDesconexion;
    @FXML private Label lblError;
    @FXML private VBox boxRegistro;
    @FXML private TextField txtCedula;
    @FXML private Button btnBuscar;
    @FXML private Label lblErrorCedula;
    @FXML private Label lblSinDonante;
    @FXML private VBox boxDonante;
    @FXML private Label lblNombreDonante;
    @FXML private Label lblDatosDonante;
    @FXML private Label lblAptitud;
    @FXML private Label lblMotivo;
    @FXML private DatePicker dpFecha;
    @FXML private Label lblErrorFecha;
    @FXML private ComboBox<OpcionCampania> cmbCampania;
    @FXML private CheckBox chkGlobulosRojos;
    @FXML private CheckBox chkPlasma;
    @FXML private CheckBox chkPlaquetas;
    @FXML private Label lblErrorUnidades;
    @FXML private TextField txtObservaciones;
    @FXML private Button btnRegistrar;
    @FXML private TableView<Donacion> tblHistorial;
    @FXML private TableColumn<Donacion, Long> colNumero;
    @FXML private TableColumn<Donacion, LocalDate> colFecha;
    @FXML private TableColumn<Donacion, String> colCampania;
    @FXML private TableColumn<Donacion, String> colUnidades;
    @FXML private Label lblNumeroDonacion;
    @FXML private TextField txtNumeroDonacion;
    @FXML private Button btnConstanciaPdf;
    @FXML private Label lblErrorNumero;
    @FXML private Label lblResultadoConstancia;

    private final DonacionService donacionService;
    private final InformeService informes;
    private final GeneracionPdf.SelectorArchivo selectorArchivo;
    private final TareaSegundoPlano tareas = new TareaSegundoPlano(this::mostrarCarga);
    private ConsultaDonante consultaActual;
    private String cedulaBuscada;
    private final ConsultaSecuencial<BusquedaDonante, ConsultaDonante> busqueda;
    private Control campoConError;
    private boolean consultandoDonante;
    private boolean cargandoCampanias;
    private boolean otrasTareas;
    private boolean guardando;
    private boolean avisoDeGuardado;
    private boolean generandoPdf;
    private long revisionConstancia;

    public DonacionesController() {
        this(new DonacionService());
    }

    DonacionesController(DonacionService donacionService) {
        this(donacionService, new InformeService(), GeneracionPdf.FILE_CHOOSER);
    }

    DonacionesController(DonacionService donacionService, InformeService informes,
                         GeneracionPdf.SelectorArchivo selectorArchivo) {
        this.donacionService = donacionService;
        busqueda = new ConsultaSecuencial<>(new TareaSegundoPlano(this::mostrarCargaBusqueda),
                clave -> donacionService.consultarPorCedula(clave.cedula(), clave.fecha()),
                resultado -> {
                    if (!avisoDeGuardado) {
                        ocultarAvisos();
                    }
                    mostrarDonante(resultado);
                },
                error -> {
                    if (error instanceof ValidacionException) {
                        marcarError(txtCedula, lblErrorCedula, error.getMessage());
                    } else if (!avisoDeGuardado) {
                        mostrarFallo(error, "");
                    }
                });
        this.informes = informes;
        this.selectorArchivo = selectorArchivo;
    }

    @Override
    public void alModificarDatosInicio(Runnable actualizar) {
        actualizarInicio = actualizar;
    }

    @FXML
    private void initialize() {
        tblHistorial.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colNumero.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().getId()));
        colFecha.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().getFechaDonacion()));
        colFecha.setCellFactory(columna -> new CeldaFecha<>());
        colCampania.setCellValueFactory(fila -> new SimpleStringProperty(
                fila.getValue().getCampania() == null ? "Sin campaña" : fila.getValue().getCampania().getNombre()));
        colUnidades.setCellValueFactory(fila -> new SimpleStringProperty(formatearUnidades(fila.getValue())));

        cmbCampania.setButtonCell(new CeldaBotonCombo<>(cmbCampania));
        cmbCampania.getItems().setAll(SIN_CAMPANIA);
        cmbCampania.setValue(SIN_CAMPANIA);
        FormatoFecha.aplicarA(dpFecha);

        // Si la cédula cambia después de buscar, el donante mostrado o pendiente ya no corresponde.
        txtCedula.textProperty().addListener((propiedad, antes, ahora) -> {
            cedulaBuscada = null;
            invalidarConsulta();
        });
        // La aptitud depende de la fecha: al cambiarla se descarta la evaluación anterior y se vuelve a consultar.
        dpFecha.valueProperty().addListener((propiedad, antes, ahora) -> {
            if (cedulaBuscada != null) {
                if (guardando) {
                    invalidarConsulta();
                } else {
                    consultarDonanteBuscado();
                }
            }
        });

        BotonPredeterminado.soloDentroDe(btnRegistrar, boxRegistro);
        // Elegir una fila del historial llena el número; también se puede escribir el de cualquier donación.
        lblNumeroDonacion.setLabelFor(txtNumeroDonacion);
        tblHistorial.getSelectionModel().selectedItemProperty().addListener((propiedad, antes, donacion) -> {
            if (donacion != null) {
                txtNumeroDonacion.setText(String.valueOf(donacion.getId()));
            }
        });
        txtNumeroDonacion.textProperty().addListener((propiedad, antes, ahora) -> {
            revisionConstancia++;
            ocultarErrorNumero();
            actualizarBotonConstancia();
        });
        txtNumeroDonacion.setOnAction(evento -> generarConstanciaPdf());

        limpiarFormulario();
        mostrarDonante(null);
        cargarCampanias();
    }

    private void cargarCampanias() {
        if (cargandoCampanias) {
            return;
        }
        cargandoCampanias = true;
        ejecutarEnSegundoPlano(donacionService::listarCampaniasElegibles,
                campanias -> {
                    cargandoCampanias = false;
                    OpcionCampania elegida = cmbCampania.getValue();
                    List<OpcionCampania> opciones = new ArrayList<>();
                    opciones.add(SIN_CAMPANIA);
                    campanias.forEach(c -> opciones.add(new OpcionCampania(c.getNombre(), c)));
                    cmbCampania.getItems().setAll(opciones);
                    cmbCampania.setValue(opciones.contains(elegida) ? elegida : SIN_CAMPANIA);
                },
                error -> {
                    cargandoCampanias = false;
                    mostrarFallo(error, "");
                });
    }

    @FXML
    private void buscarDonante() {
        if (guardando) {
            return;
        }
        limpiarErrores();
        ocultarAvisos();
        String cedula = txtCedula.getText().trim();
        if (cedula.isEmpty()) {
            cedulaBuscada = null;
            invalidarConsulta();
            marcarError(txtCedula, lblErrorCedula, "Escriba la cédula del donante.");
            return;
        }
        cedulaBuscada = cedula;
        consultarDonanteBuscado();
    }

    private void consultarDonanteBuscado() {
        mostrarDonante(null);
        quitarError(dpFecha, lblErrorFecha);
        LocalDate fecha = dpFecha.getValue();
        String errorFecha = FormatoFecha.tieneTextoInvalido(dpFecha) ? FormatoFecha.MENSAJE_INVALIDA : validarFecha(fecha);
        if (errorFecha != null) {
            busqueda.invalidar();
            marcarError(dpFecha, lblErrorFecha, errorFecha);
            return;
        }
        busqueda.solicitar(new BusquedaDonante(cedulaBuscada, fecha));
    }

    private void invalidarConsulta() {
        busqueda.invalidar();
        mostrarDonante(null);
    }

    private record BusquedaDonante(String cedula, LocalDate fecha) {
    }

    @FXML
    private void registrarDonacion() {
        if (guardando || consultaActual == null || consultaActual.aptitud().estado() != Aptitud.Estado.APTO) {
            return;
        }
        limpiarErrores();
        ocultarAvisos();

        // Lo escrito en la fecha sin confirmar (incompleto o distinto) no cambia el valor del DatePicker:
        // se lee el texto para no registrar con una fecha diferente de la que ve el operador.
        LocalDate fecha;
        try {
            fecha = FormatoFecha.fechaEscrita(dpFecha);
        } catch (DateTimeParseException e) {
            marcarError(dpFecha, lblErrorFecha, FormatoFecha.MENSAJE_INVALIDA);
            return;
        }
        if (!Objects.equals(fecha, dpFecha.getValue())) {
            // Al confirmarla, el cambio de fecha vuelve a evaluar la aptitud antes de permitir el registro.
            dpFecha.setValue(fecha);
            return;
        }
        String errorFecha = validarFecha(fecha);
        if (errorFecha != null) {
            marcarError(dpFecha, lblErrorFecha, errorFecha);
        }

        Set<Componente> componentes = leerComponentesSeleccionados();
        if (componentes.isEmpty()) {
            for (CheckBox unidad : List.of(chkGlobulosRojos, chkPlasma, chkPlaquetas)) {
                marcarError(unidad, lblErrorUnidades, "Marque al menos una unidad.");
            }
        }
        if (campoConError != null) {
            return;
        }

        Long donanteId = consultaActual.donante().getId();
        String cedula = cedulaBuscada;
        OpcionCampania opcionCampania = cmbCampania.getValue();
        Long campaniaId = opcionCampania == null || opcionCampania.campania() == null
                ? null : opcionCampania.campania().getId();
        String observaciones = txtObservaciones.getText();

        guardando = true;
        btnBuscar.setDisable(true);
        actualizarBotonRegistrar();
        ejecutarEnSegundoPlano(
                () -> donacionService.registrar(donanteId, campaniaId, fecha, componentes, observaciones),
                guardada -> {
                    actualizarInicio.run();
                    limpiarFormulario();
                    guardando = false;
                    btnBuscar.setDisable(consultandoDonante);
                    if (cedula.equals(cedulaBuscada)) {
                        consultarDonanteBuscado();
                    }
                },
                error -> {
                    guardando = false;
                    btnBuscar.setDisable(consultandoDonante);
                    actualizarBotonRegistrar();
                    avisoDeGuardado = true;
                    mostrarFallo(error, " El formulario conserva lo escrito: pulse «Reintentar» y vuelva a guardar.");
                    // Un cambio de fecha durante el guardado invalida la evaluación; un conflicto también exige releerla.
                    if (cedulaBuscada != null && (consultaActual == null || error instanceof ConflictoException)) {
                        consultarDonanteBuscado();
                    }
                });
    }

    @FXML
    private void generarConstanciaPdf() {
        if (generandoPdf) {
            return;
        }
        ocultarAvisos();
        ocultarErrorNumero();
        mostrarNodo(lblResultadoConstancia, false);
        long numero;
        try {
            numero = InformeService.leerNumeroDonacion(txtNumeroDonacion.getText());
        } catch (ValidacionException e) {
            mostrarErrorNumero(e.getMessage());
            return;
        }
        long revision = revisionConstancia;
        GeneracionPdf.generar(btnConstanciaPdf, tareas, informes, selectorArchivo,
                () -> informes.prepararConstancia(numero),
                () -> revisionConstancia == revision, null,
                ocupado -> {
                    generandoPdf = ocupado;
                    actualizarBotonConstancia();
                },
                mensaje -> {
                    lblResultadoConstancia.setText(mensaje);
                    mostrarNodo(lblResultadoConstancia, true);
                },
                error -> {
                    if (error instanceof ValidacionException) {
                        mostrarErrorNumero(error.getMessage());
                    } else {
                        mostrarFallo(error, "");
                    }
                });
    }

    private void actualizarBotonConstancia() {
        btnConstanciaPdf.setDisable(generandoPdf || txtNumeroDonacion.getText().isBlank());
    }

    private void mostrarErrorNumero(String mensaje) {
        txtNumeroDonacion.getStyleClass().add("campo-error");
        lblErrorNumero.setText(mensaje);
        mostrarNodo(lblErrorNumero, true);
        txtNumeroDonacion.requestFocus();
    }

    private void ocultarErrorNumero() {
        txtNumeroDonacion.getStyleClass().remove("campo-error");
        mostrarNodo(lblErrorNumero, false);
    }

    @FXML
    private void reintentar() {
        ocultarAvisos();
        cargarCampanias();
        if (!txtCedula.getText().isBlank()) {
            buscarDonante();
        }
    }

    private void mostrarDonante(ConsultaDonante consulta) {
        consultaActual = consulta;
        mostrarNodo(lblSinDonante, consulta == null);
        mostrarNodo(boxDonante, consulta != null);
        actualizarBotonRegistrar();

        if (consulta == null) {
            tblHistorial.getItems().clear();
            return;
        }
        Donante donante = consulta.donante();
        Aptitud aptitud = consulta.aptitud();
        boolean esApto = aptitud.estado() == Aptitud.Estado.APTO;

        lblNombreDonante.setText(donante.getNombreCompleto());
        String grupo = donante.getGrupoAbo() + (donante.getFactorRh() == FactorRh.POSITIVO ? "+" : "−");
        lblDatosDonante.setText(donante.getCedula() + " · " + grupo + " · " + donante.getDepartamento().getNombre());

        Etiqueta etiqueta = esApto
                ? new Etiqueta("Apto", VarianteEtiqueta.OK)
                : new Etiqueta("No apto", VarianteEtiqueta.ERROR);
        etiqueta.aplicarA(lblAptitud);

        lblMotivo.setText("No puede donar: " + aptitud.detalle());
        mostrarNodo(lblMotivo, !esApto);
        tblHistorial.getItems().setAll(consulta.historial());
    }

    private void actualizarBotonRegistrar() {
        boolean apto = consultaActual != null && consultaActual.aptitud().estado() == Aptitud.Estado.APTO;
        btnRegistrar.setDisable(guardando || !apto);
    }

    private Set<Componente> leerComponentesSeleccionados() {
        Set<Componente> seleccionados = EnumSet.noneOf(Componente.class);
        if (chkGlobulosRojos.isSelected()) {
            seleccionados.add(Componente.GLOBULOS_ROJOS);
        }
        if (chkPlasma.isSelected()) {
            seleccionados.add(Componente.PLASMA);
        }
        if (chkPlaquetas.isSelected()) {
            seleccionados.add(Componente.PLAQUETAS);
        }
        return seleccionados;
    }

    private static String formatearUnidades(Donacion donacion) {
        return donacion.getUnidades().stream()
                .map(u -> u.getComponente().toString())
                .sorted(Comparator.naturalOrder())
                .collect(Collectors.joining(", "));
    }

    private void limpiarFormulario() {
        limpiarErrores();
        FormatoFecha.mostrar(dpFecha, LocalDate.now());
        cmbCampania.setValue(SIN_CAMPANIA);
        chkGlobulosRojos.setSelected(false);
        chkPlasma.setSelected(false);
        chkPlaquetas.setSelected(false);
        txtObservaciones.clear();
    }

    // El indicador sigue visible hasta que termine la última tarea, incluida la de un PDF.
    private <T> void ejecutarEnSegundoPlano(Callable<T> operacion, Consumer<T> alTerminar,
                                            Consumer<Throwable> alFallar) {
        tareas.ejecutarConIndicador(operacion, alTerminar, alFallar);
    }

    private void mostrarFallo(Throwable error, String siSinConexion) {
        if (error instanceof ValidacionException) {
            mostrarError(error.getMessage());
        } else if (error instanceof ServicioException servicio && servicio.isSinConexion()) {
            mostrarDesconexion(servicio.getMessage() + siSinConexion);
        } else if (error instanceof ServicioException) {
            mostrarError(error.getMessage());
        } else {
            REGISTRO.log(System.Logger.Level.ERROR, "Error inesperado en Donaciones", error);
            mostrarError("Ocurrió un error inesperado. Intente de nuevo; si el problema sigue, avise al equipo.");
        }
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

    private void quitarError(Control campo, Label mensaje) {
        campo.getStyleClass().remove("campo-error");
        mostrarNodo(mensaje, false);
        if (campoConError == campo) {
            campoConError = null;
        }
    }

    private static String validarFecha(LocalDate fecha) {
        if (fecha == null) {
            return "Elija la fecha de la donación.";
        }
        if (fecha.isAfter(LocalDate.now())) {
            return "La fecha no puede ser posterior a hoy.";
        }
        return null;
    }

    private void limpiarErrores() {
        campoConError = null;
        for (Control campo : List.of(txtCedula, dpFecha, chkGlobulosRojos, chkPlasma, chkPlaquetas)) {
            campo.getStyleClass().remove("campo-error");
        }
        for (Label mensaje : List.of(lblErrorCedula, lblErrorFecha, lblErrorUnidades)) {
            mostrarNodo(mensaje, false);
        }
    }

    private void mostrarCarga(boolean cargando) {
        otrasTareas = cargando;
        mostrarNodo(pgrCarga, consultandoDonante || otrasTareas);
    }

    private void mostrarCargaBusqueda(boolean cargando) {
        consultandoDonante = cargando;
        btnBuscar.setDisable(cargando || guardando);
        btnBuscar.setText(cargando ? "Buscando…" : "Buscar");
        mostrarNodo(pgrCarga, consultandoDonante || otrasTareas);
    }

    private void mostrarDesconexion(String mensaje) {
        lblDesconexion.setText(mensaje);
        mostrarNodo(boxDesconexion, true);
    }

    private void mostrarError(String mensaje) {
        lblError.setText(mensaje);
        mostrarNodo(lblError, true);
    }

    private void ocultarAvisos() {
        avisoDeGuardado = false;
        mostrarNodo(boxDesconexion, false);
        mostrarNodo(lblError, false);
    }

    private static void mostrarNodo(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

    private record OpcionCampania(String texto, Campania campania) {
        @Override
        public String toString() {
            return texto;
        }
    }
}
