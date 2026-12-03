package ni.edu.uam.reddonantes.controller;

import javafx.animation.PauseTransition;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import javafx.util.StringConverter;
import ni.edu.uam.reddonantes.dao.FiltroDonantes;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.Sexo;
import ni.edu.uam.reddonantes.service.Aptitud;
import ni.edu.uam.reddonantes.service.CampoDonante;
import ni.edu.uam.reddonantes.service.ConflictoException;
import ni.edu.uam.reddonantes.service.DatosDonante;
import ni.edu.uam.reddonantes.service.DonanteInvalidoException;
import ni.edu.uam.reddonantes.service.DonanteService;
import ni.edu.uam.reddonantes.service.FichaDonante;
import ni.edu.uam.reddonantes.service.InformeService;
import ni.edu.uam.reddonantes.service.ServicioException;
import ni.edu.uam.reddonantes.service.ValidacionException;
import ni.edu.uam.reddonantes.ui.BotonPredeterminado;
import ni.edu.uam.reddonantes.ui.CeldaBotonCombo;
import ni.edu.uam.reddonantes.ui.CeldaEtiqueta;
import ni.edu.uam.reddonantes.ui.Deshabilitar;
import ni.edu.uam.reddonantes.ui.Etiqueta;
import ni.edu.uam.reddonantes.ui.FormatoFecha;
import ni.edu.uam.reddonantes.ui.VarianteEtiqueta;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;

public class DonantesController implements ModificaDatosInicio {

    private Runnable actualizarInicio = () -> {};
    private static final System.Logger REGISTRO = System.getLogger(DonantesController.class.getName());

    @FXML private ProgressIndicator pgrCarga;
    @FXML private HBox boxDesconexion;
    @FXML private Label lblDesconexion;
    @FXML private Label lblError;
    @FXML private TextField txtFiltroNombre;
    @FXML private ComboBox<Opcion<GrupoSanguineo>> cmbFiltroGrupo;
    @FXML private ComboBox<Opcion<Departamento>> cmbFiltroDepartamento;
    @FXML private ComboBox<Opcion<Boolean>> cmbFiltroEstado;
    @FXML private TableView<FilaDonante> tblDonantes;
    @FXML private TableColumn<FilaDonante, String> colCedula;
    @FXML private TableColumn<FilaDonante, String> colNombre;
    @FXML private TableColumn<FilaDonante, String> colGrupo;
    @FXML private TableColumn<FilaDonante, String> colDepartamento;
    @FXML private TableColumn<FilaDonante, Etiqueta> colEstado;
    @FXML private TableColumn<FilaDonante, Etiqueta> colAptitud;
    @FXML private VBox boxFicha;
    @FXML private Label lblTituloFicha;
    @FXML private Label lblInfoBaja;
    @FXML private HBox boxResumen;
    @FXML private Label lblUltimaDonacion;
    @FXML private Label lblTotalDonaciones;
    @FXML private Label lblAptitud;
    @FXML private TextField txtCedula;
    @FXML private Label lblErrorCedula;
    @FXML private TextField txtNombres;
    @FXML private Label lblErrorNombres;
    @FXML private TextField txtApellidos;
    @FXML private Label lblErrorApellidos;
    @FXML private DatePicker dpFechaNacimiento;
    @FXML private Label lblErrorFechaNacimiento;
    @FXML private ComboBox<Sexo> cmbSexo;
    @FXML private Label lblErrorSexo;
    @FXML private ComboBox<GrupoSanguineo> cmbGrupo;
    @FXML private Label lblErrorGrupo;
    @FXML private ComboBox<Departamento> cmbDepartamento;
    @FXML private Label lblErrorDepartamento;
    @FXML private TextField txtTelefono;
    @FXML private Label lblErrorTelefono;
    @FXML private TextField txtCorreo;
    @FXML private Label lblErrorCorreo;
    @FXML private DatePicker dpFinImpedimento;
    @FXML private Label lblErrorFinImpedimento;
    @FXML private TextField txtMotivoImpedimento;
    @FXML private Label lblErrorMotivoImpedimento;
    @FXML private GridPane boxBaja;
    @FXML private DatePicker dpFechaBaja;
    @FXML private Label lblErrorFechaBaja;
    @FXML private TextField txtMotivoBaja;
    @FXML private Label lblErrorMotivoBaja;
    @FXML private Button btnConfirmarBaja;
    @FXML private Button btnCarnetPdf;
    @FXML private Button btnDarBaja;
    @FXML private Button btnReactivar;
    @FXML private Label lblResultado;
    @FXML private Button btnNuevo;
    @FXML private Button btnGuardar;

    private final DonanteService servicio;
    private final InformeService informes;
    private final GeneracionPdf.SelectorArchivo selectorArchivo;
    private final ObservableList<FilaDonante> filas = FXCollections.observableArrayList();
    private final Map<CampoDonante, Control> campos = new EnumMap<>(CampoDonante.class);
    private final Map<CampoDonante, Label> mensajes = new EnumMap<>(CampoDonante.class);
    // Espera a que el operador deje de escribir en el filtro de nombre antes de consultar la base.
    private final PauseTransition pausaFiltroNombre = new PauseTransition(Duration.millis(350));

    private Donante donanteCargado;
    private Control campoConError;
    private final TareaSegundoPlano tareasBD = new TareaSegundoPlano(this::mostrarCarga);
    private final ConsultaSecuencial<FiltroDonantes, DatosIniciales> consultaFilas =
            new ConsultaSecuencial<>(tareasBD, this::consultarDatos, this::mostrarDatos, this::mostrarFallo);
    // Un solo resumen en curso: al recorrer la tabla con las flechas no se acumulan consultas que ocupan conexiones.
    private final ConsultaSecuencial<Long, FichaDonante> consultaResumen =
            new ConsultaSecuencial<>(tareasBD, this::consultarResumen, this::mostrarResumen, this::mostrarFalloResumen);
    private volatile boolean departamentosCargados;
    private long revisionFicha;
    private boolean actualizandoTabla;
    // Cambiar el valor de un combo dispara su onAction; mientras se ajustan varios a la vez no se consulta.
    private boolean cambiandoFiltros;
    private boolean guardando;
    private boolean fichaEnConflicto;
    private boolean generandoPdf;

    public DonantesController() {
        this(new DonanteService());
    }

    DonantesController(DonanteService servicio) {
        this(servicio, new InformeService(), GeneracionPdf.FILE_CHOOSER);
    }

    DonantesController(DonanteService servicio, InformeService informes, GeneracionPdf.SelectorArchivo selectorArchivo) {
        this.servicio = servicio;
        this.informes = informes;
        this.selectorArchivo = selectorArchivo;
    }

    @Override
    public void alModificarDatosInicio(Runnable actualizar) {
        actualizarInicio = actualizar;
    }

    @FXML
    private void initialize() {
        configurarTabla();
        cambiandoFiltros = true;
        configurarCombos();
        cambiandoFiltros = false;
        configurarCampos();
        mostrarEnFicha(null);
        cargarDatos();
    }

    private void configurarTabla() {
        tblDonantes.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colCedula.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().donante().getCedula()));
        colNombre.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().donante().getNombreCompleto()));
        colGrupo.setCellValueFactory(fila -> new SimpleStringProperty(
                GrupoSanguineo.de(fila.getValue().donante()).toString()));
        colDepartamento.setCellValueFactory(fila -> new SimpleStringProperty(
                fila.getValue().donante().getDepartamento().getNombre()));
        colEstado.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().donante().isActivo()
                ? new Etiqueta("Activo", VarianteEtiqueta.OK)
                : new Etiqueta("Inactivo", VarianteEtiqueta.NEUTRA)));
        colEstado.setCellFactory(columna -> new CeldaEtiqueta<>());
        colAptitud.setCellValueFactory(fila -> new SimpleObjectProperty<>(etiquetaDe(fila.getValue().aptitud())));
        colAptitud.setCellFactory(columna -> new CeldaEtiqueta<>());

        SortedList<FilaDonante> ordenadas = new SortedList<>(filas);
        ordenadas.comparatorProperty().bind(tblDonantes.comparatorProperty());
        tblDonantes.setItems(ordenadas);
        tblDonantes.getSelectionModel().selectedItemProperty().addListener((propiedad, antes, fila) -> {
            if (!actualizandoTabla) {
                mostrarEnFicha(fila == null ? null : fila.donante());
            }
        });
    }

    private void configurarCombos() {
        cmbSexo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Sexo sexo) {
                return sexo == null ? "" : sexo == Sexo.F ? "Femenino" : "Masculino";
            }

            @Override
            public Sexo fromString(String texto) {
                return null;
            }
        });
        cmbSexo.getItems().setAll(Sexo.F, Sexo.M);
        cmbGrupo.getItems().setAll(GrupoSanguineo.todos());
        cmbSexo.setButtonCell(new CeldaBotonCombo<>(cmbSexo));
        cmbGrupo.setButtonCell(new CeldaBotonCombo<>(cmbGrupo));
        cmbDepartamento.setButtonCell(new CeldaBotonCombo<>(cmbDepartamento));

        List<Opcion<GrupoSanguineo>> grupos = new ArrayList<>();
        grupos.add(Opcion.todos());
        GrupoSanguineo.todos().forEach(grupo -> grupos.add(new Opcion<>(grupo.toString(), grupo)));
        cmbFiltroGrupo.getItems().setAll(grupos);
        cmbFiltroGrupo.setValue(Opcion.todos());
        cmbFiltroDepartamento.getItems().setAll(List.of(Opcion.todos()));
        cmbFiltroDepartamento.setValue(Opcion.todos());
        cmbFiltroEstado.getItems().setAll(List.of(Opcion.todos(), new Opcion<>("Activos", true),
                new Opcion<>("Inactivos", false)));
        cmbFiltroEstado.setValue(Opcion.todos());

        txtFiltroNombre.textProperty().addListener((propiedad, antes, ahora) -> {
            consultaFilas.invalidar();
            pausaFiltroNombre.playFromStart();
        });
        pausaFiltroNombre.setOnFinished(evento -> aplicarFiltros());
    }

    private void configurarCampos() {
        FormatoFecha.aplicarA(dpFechaNacimiento);
        FormatoFecha.aplicarA(dpFinImpedimento);
        FormatoFecha.aplicarA(dpFechaBaja);
        // Mismos largos que las columnas de la tabla donante.
        limitarLargo(txtCedula, 16);
        limitarLargo(txtNombres, 80);
        limitarLargo(txtApellidos, 80);
        limitarLargo(txtTelefono, 20);
        limitarLargo(txtCorreo, 120);
        limitarLargo(txtMotivoImpedimento, 200);
        limitarLargo(txtMotivoBaja, 200);

        registrarCampo(CampoDonante.CEDULA, txtCedula, lblErrorCedula);
        registrarCampo(CampoDonante.NOMBRES, txtNombres, lblErrorNombres);
        registrarCampo(CampoDonante.APELLIDOS, txtApellidos, lblErrorApellidos);
        registrarCampo(CampoDonante.FECHA_NACIMIENTO, dpFechaNacimiento, lblErrorFechaNacimiento);
        registrarCampo(CampoDonante.SEXO, cmbSexo, lblErrorSexo);
        registrarCampo(CampoDonante.GRUPO, cmbGrupo, lblErrorGrupo);
        registrarCampo(CampoDonante.DEPARTAMENTO, cmbDepartamento, lblErrorDepartamento);
        registrarCampo(CampoDonante.TELEFONO, txtTelefono, lblErrorTelefono);
        registrarCampo(CampoDonante.CORREO, txtCorreo, lblErrorCorreo);
        registrarCampo(CampoDonante.IMPEDIMENTO_HASTA, dpFinImpedimento, lblErrorFinImpedimento);
        registrarCampo(CampoDonante.IMPEDIMENTO_MOTIVO, txtMotivoImpedimento, lblErrorMotivoImpedimento);
        registrarCampo(CampoDonante.FECHA_BAJA, dpFechaBaja, lblErrorFechaBaja);
        registrarCampo(CampoDonante.MOTIVO_BAJA, txtMotivoBaja, lblErrorMotivoBaja);

        // Enter guarda solo con el foco en la ficha, para que no se dispare desde los filtros ni la tabla.
        BotonPredeterminado.soloDentroDe(btnGuardar, boxFicha);
    }

    private void cargarDatos() {
        consultaFilas.solicitar(filtroActual());
    }

    private DatosIniciales consultarDatos(FiltroDonantes filtro) {
        return new DatosIniciales(departamentosCargados ? List.of() : servicio.listarDepartamentos(), consultarFilas(filtro));
    }

    private void mostrarDatos(DatosIniciales datos) {
        if (!departamentosCargados) {
            mostrarDepartamentos(datos.departamentos());
            departamentosCargados = true;
        }
        mostrarFilas(datos.filas(), donanteCargado);
        mostrarNodo(boxDesconexion, false);
    }

    @FXML
    private void aplicarFiltros() {
        if (cambiandoFiltros) {
            return;
        }
        pausaFiltroNombre.stop();
        cargarDatos();
    }

    @FXML
    private void limpiarFiltros() {
        cambiandoFiltros = true;
        try {
            txtFiltroNombre.clear();
            cmbFiltroGrupo.setValue(Opcion.todos());
            cmbFiltroDepartamento.setValue(Opcion.todos());
            cmbFiltroEstado.setValue(Opcion.todos());
        } finally {
            cambiandoFiltros = false;
        }
        aplicarFiltros();
    }

    @FXML
    private void nuevoDonante() {
        tblDonantes.getSelectionModel().clearSelection();
        mostrarEnFicha(null);
        txtCedula.requestFocus();
    }

    @FXML
    private void guardarDonante() {
        if (guardando) {
            return;
        }
        limpiarErrores();
        DatosDonante datos = leerFicha();
        Map<CampoDonante, String> errores = DonanteService.validar(datos, LocalDate.now());
        marcarFechaInvalida(errores, dpFechaNacimiento, CampoDonante.FECHA_NACIMIENTO);
        marcarFechaInvalida(errores, dpFinImpedimento, CampoDonante.IMPEDIMENTO_HASTA);
        if (!errores.isEmpty()) {
            marcarErrores(errores);
            return;
        }
        Donante cargado = donanteCargado;
        guardarEnSegundoPlano(() -> cargado == null ? servicio.registrar(datos) : servicio.editar(cargado, datos),
                cargado == null ? "Donante registrado." : "Cambios guardados.");
    }

    @FXML
    private void darDeBaja() {
        limpiarErrores();
        FormatoFecha.mostrar(dpFechaBaja, LocalDate.now());
        txtMotivoBaja.clear();
        mostrarNodo(boxBaja, true);
        txtMotivoBaja.requestFocus();
    }

    @FXML
    private void confirmarBaja() {
        if (guardando || donanteCargado == null) {
            return;
        }
        limpiarErrores();
        LocalDate fecha = dpFechaBaja.getValue();
        String motivo = txtMotivoBaja.getText();
        Map<CampoDonante, String> errores = DonanteService.validarBaja(fecha, motivo == null ? null : motivo.strip(),
                LocalDate.now());
        marcarFechaInvalida(errores, dpFechaBaja, CampoDonante.FECHA_BAJA);
        if (!errores.isEmpty()) {
            marcarErrores(errores);
            return;
        }
        Long id = donanteCargado.getId();
        guardarEnSegundoPlano(() -> servicio.darDeBaja(id, fecha, motivo), "Donante dado de baja.");
    }

    @FXML
    private void cancelarBaja() {
        limpiarErrores();
        mostrarNodo(boxBaja, false);
        btnDarBaja.requestFocus();
    }

    @FXML
    private void reactivar() {
        if (guardando || donanteCargado == null) {
            return;
        }
        limpiarErrores();
        Long id = donanteCargado.getId();
        guardarEnSegundoPlano(() -> servicio.reactivar(id), "Donante reactivado.");
    }

    // El carnet sale del registro guardado del donante seleccionado, no de lo que esté escrito sin guardar.
    @FXML
    private void generarCarnetPdf() {
        if (generandoPdf || guardando || donanteCargado == null) {
            return;
        }
        ocultarAvisos();
        Long id = donanteCargado.getId();
        long revision = revisionFicha;
        lblResultado.setText("Preparando el carnet…");
        GeneracionPdf.generar(btnCarnetPdf, tareasBD, informes, selectorArchivo, () -> informes.prepararCarnet(id),
                () -> revisionFicha == revision, null,
                ocupado -> {
                    generandoPdf = ocupado;
                    actualizarBotones();
                },
                lblResultado::setText,
                error -> {
                    lblResultado.setText("");
                    if (error instanceof ValidacionException) {
                        mostrarError(error.getMessage());
                    } else {
                        mostrarFallo(error);
                    }
                });
    }

    @FXML
    private void reintentar() {
        ocultarAvisos();
        cargarDatos();
    }

    // Si el guardado falla, la ficha conserva lo escrito.
    private void guardarEnSegundoPlano(Callable<Donante> operacion, String mensajeExito) {
        guardando = true;
        actualizarBotones();
        lblResultado.setText("Guardando…");
        tareasBD.ejecutarConIndicador(operacion,
                guardado -> {
                    actualizarInicio.run();
                    guardando = false;
                    ocultarAvisos();
                    mostrarEnFicha(guardado);
                    lblResultado.setText(mensajeExito);
                    consultaFilas.invalidar();
                    cargarDatos();
                },
                error -> {
                    guardando = false;
                    actualizarBotones();
                    lblResultado.setText("");
                    mostrarFallo(error);
                });
    }

    // Corre en segundo plano: la aptitud de las filas la decide el servicio con su última donación real.
    private List<FilaDonante> consultarFilas(FiltroDonantes filtro) {
        List<Donante> donantes = servicio.filtrar(filtro);
        Map<Long, Aptitud> aptitudes = servicio.evaluarAptitudes(donantes, LocalDate.now());
        return donantes.stream()
                .map(donante -> new FilaDonante(donante, aptitudes.get(donante.getId())))
                .toList();
    }

    // Cambia las filas sin disparar la ficha y vuelve a seleccionar al donante indicado si sigue en la lista.
    private void mostrarFilas(List<FilaDonante> lista, Donante aSeleccionar) {
        actualizandoTabla = true;
        try {
            filas.setAll(lista);
            tblDonantes.getSelectionModel().clearSelection();
            if (aSeleccionar != null && !fichaEnConflicto) {
                for (int i = 0; i < tblDonantes.getItems().size(); i++) {
                    if (tblDonantes.getItems().get(i).donante().getId().equals(aSeleccionar.getId())) {
                        tblDonantes.getSelectionModel().select(i);
                        tblDonantes.scrollTo(i);
                        break;
                    }
                }
            }
        } finally {
            actualizandoTabla = false;
        }
    }

    private void mostrarDepartamentos(List<Departamento> departamentos) {
        Departamento elegido = cmbDepartamento.getValue();
        cmbDepartamento.getItems().setAll(departamentos);
        cmbDepartamento.setValue(elegido);

        Opcion<Departamento> filtro = cmbFiltroDepartamento.getValue();
        List<Opcion<Departamento>> opciones = new ArrayList<>();
        opciones.add(Opcion.todos());
        departamentos.forEach(departamento -> opciones.add(new Opcion<>(departamento.getNombre(), departamento)));
        cambiandoFiltros = true;
        try {
            cmbFiltroDepartamento.getItems().setAll(opciones);
            cmbFiltroDepartamento.setValue(opciones.contains(filtro) ? filtro : Opcion.todos());
        } finally {
            cambiandoFiltros = false;
        }
    }

    private void mostrarEnFicha(Donante donante) {
        revisionFicha++;
        // El resumen que aún esté en curso es de la ficha anterior (o de antes de guardar): no se muestra.
        consultaResumen.invalidar();
        if (fichaEnConflicto) {
            mostrarNodo(lblError, false);
        }
        fichaEnConflicto = false;
        donanteCargado = donante;
        limpiarErrores();
        mostrarNodo(boxBaja, false);
        lblResultado.setText("");
        mostrarNodo(lblInfoBaja, donante != null && !donante.isActivo());
        mostrarNodo(boxResumen, donante != null);
        if (donante == null) {
            lblTituloFicha.setText("Nuevo donante");
            for (TextField campo : List.of(txtCedula, txtNombres, txtApellidos, txtTelefono, txtCorreo,
                    txtMotivoImpedimento)) {
                campo.clear();
            }
            cmbSexo.setValue(null);
            cmbGrupo.setValue(null);
            cmbDepartamento.setValue(null);
            FormatoFecha.mostrar(dpFechaNacimiento, null);
            FormatoFecha.mostrar(dpFinImpedimento, null);
            actualizarBotones();
            return;
        }
        lblTituloFicha.setText("Editar donante");
        if (!donante.isActivo()) {
            lblInfoBaja.setText("Inactivo desde el " + FormatoFecha.formatear(donante.getFechaBaja()) + ": "
                    + donante.getMotivoBaja());
        }
        txtCedula.setText(donante.getCedula());
        txtNombres.setText(donante.getNombres());
        txtApellidos.setText(donante.getApellidos());
        FormatoFecha.mostrar(dpFechaNacimiento, donante.getFechaNacimiento());
        cmbSexo.setValue(donante.getSexo());
        cmbGrupo.setValue(GrupoSanguineo.de(donante));
        cmbDepartamento.setValue(donante.getDepartamento());
        txtTelefono.setText(Objects.requireNonNullElse(donante.getTelefono(), ""));
        txtCorreo.setText(Objects.requireNonNullElse(donante.getCorreo(), ""));
        FormatoFecha.mostrar(dpFinImpedimento, donante.getImpedimentoHasta());
        txtMotivoImpedimento.setText(Objects.requireNonNullElse(donante.getImpedimentoMotivo(), ""));
        actualizarBotones();
        cargarResumen(donante);
    }

    private void cargarResumen(Donante donante) {
        lblUltimaDonacion.setText("Última donación: cargando…");
        lblTotalDonaciones.setText("Donaciones: …");
        lblAptitud.setText("Aptitud: …");
        consultaResumen.solicitar(donante.getId());
    }

    private FichaDonante consultarResumen(Long id) {
        return servicio.consultarFicha(id);
    }

    private void mostrarFalloResumen(Throwable error) {
        lblUltimaDonacion.setText("Última donación: no disponible");
        lblTotalDonaciones.setText("Donaciones: no disponible");
        lblAptitud.setText("Aptitud: no disponible");
        mostrarFallo(error);
    }

    private void mostrarResumen(FichaDonante ficha) {
        lblUltimaDonacion.setText("Última donación: " + (ficha.ultimaDonacion() == null
                ? "nunca" : FormatoFecha.formatear(ficha.ultimaDonacion())));
        lblTotalDonaciones.setText("Donaciones: " + ficha.totalDonaciones());
        lblAptitud.setText("Aptitud: " + ficha.aptitud().detalle());
    }

    private void actualizarBotones() {
        Deshabilitar.conservandoFoco(boxFicha, guardando);
        tblDonantes.setDisable(guardando);
        btnNuevo.setDisable(guardando);
        boolean inactivo = donanteCargado != null && !donanteCargado.isActivo();
        mostrarNodo(btnDarBaja, !inactivo);
        mostrarNodo(btnReactivar, inactivo);
        btnDarBaja.setDisable(guardando || fichaEnConflicto || donanteCargado == null);
        btnReactivar.setDisable(guardando || fichaEnConflicto);
        btnConfirmarBaja.setDisable(guardando || fichaEnConflicto);
        btnGuardar.setDisable(guardando || fichaEnConflicto);
        btnCarnetPdf.setDisable(generandoPdf || guardando || fichaEnConflicto || donanteCargado == null || inactivo);
    }

    private DatosDonante leerFicha() {
        GrupoSanguineo grupo = cmbGrupo.getValue();
        return new DatosDonante(txtCedula.getText(), txtNombres.getText(), txtApellidos.getText(),
                dpFechaNacimiento.getValue(), cmbSexo.getValue(), grupo == null ? null : grupo.abo(),
                grupo == null ? null : grupo.rh(), cmbDepartamento.getValue(), txtTelefono.getText(),
                txtCorreo.getText(), dpFinImpedimento.getValue(), txtMotivoImpedimento.getText());
    }

    private FiltroDonantes filtroActual() {
        GrupoSanguineo grupo = valorDe(cmbFiltroGrupo);
        Departamento departamento = valorDe(cmbFiltroDepartamento);
        return new FiltroDonantes(txtFiltroNombre.getText(), grupo == null ? null : grupo.abo(),
                grupo == null ? null : grupo.rh(), departamento == null ? null : departamento.getId(),
                valorDe(cmbFiltroEstado));
    }

    private void mostrarFallo(Throwable error) {
        if (error instanceof DonanteInvalidoException invalido) {
            marcarErrores(invalido.getErrores());
        } else if (error instanceof ConflictoException conflicto) {
            fichaEnConflicto = true;
            actualizarBotones();
            mostrarError(conflicto.getMessage() + " Se conserva el borrador. Seleccione el registro para abrir la ficha actual.");
            consultaFilas.invalidar();
            cargarDatos();
        } else if (error instanceof ServicioException servicioError && servicioError.isSinConexion()) {
            mostrarDesconexion(servicioError.getMessage());
        } else if (error instanceof ServicioException servicioError) {
            mostrarError(servicioError.getMessage());
        } else {
            REGISTRO.log(System.Logger.Level.ERROR, "Error inesperado en Donantes", error);
            mostrarError("Ocurrió un error inesperado. Intente de nuevo; si el problema sigue, avise al equipo.");
        }
    }

    private void registrarCampo(CampoDonante campo, Control control, Label mensaje) {
        campos.put(campo, control);
        mensajes.put(campo, mensaje);
    }

    // Lo escrito que no es una fecha llega como fecha vacía: se avisa que no es válida en lugar de pedir la fecha.
    private static void marcarFechaInvalida(Map<CampoDonante, String> errores, DatePicker selector, CampoDonante campo) {
        if (FormatoFecha.tieneTextoInvalido(selector)) {
            errores.put(campo, FormatoFecha.MENSAJE_INVALIDA);
        }
    }

    private void marcarErrores(Map<CampoDonante, String> errores) {
        if (errores.containsKey(CampoDonante.FECHA_BAJA) || errores.containsKey(CampoDonante.MOTIVO_BAJA)) {
            mostrarNodo(boxBaja, true);
        }
        errores.forEach((campo, texto) -> marcarError(campos.get(campo), mensajes.get(campo), texto));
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
        campos.values().forEach(campo -> campo.getStyleClass().remove("campo-error"));
        mensajes.values().forEach(mensaje -> mostrarNodo(mensaje, false));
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

    private void ocultarAvisos() {
        mostrarNodo(boxDesconexion, false);
        mostrarNodo(lblError, false);
    }

    private static Etiqueta etiquetaDe(Aptitud aptitud) {
        return switch (aptitud.estado()) {
            case APTO -> new Etiqueta("Apto", VarianteEtiqueta.OK);
            case NO_APTO -> new Etiqueta("No apto", VarianteEtiqueta.ERROR);
            case PENDIENTE -> new Etiqueta("Pendiente", VarianteEtiqueta.NEUTRA);
        };
    }

    private static <T> T valorDe(ComboBox<Opcion<T>> filtro) {
        return filtro.getValue() == null ? null : filtro.getValue().valor();
    }

    private static void limitarLargo(TextField campo, int maximo) {
        campo.setTextFormatter(new TextFormatter<String>(cambio ->
                cambio.getControlNewText().length() <= maximo ? cambio : null));
    }

    private static void mostrarNodo(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

    private record FilaDonante(Donante donante, Aptitud aptitud) {
    }

    private record DatosIniciales(List<Departamento> departamentos, List<FilaDonante> filas) {
    }

    // Opción de un filtro: «Todos» lleva valor null.
    private record Opcion<T>(String texto, T valor) {

        static <T> Opcion<T> todos() {
            return new Opcion<>("Todos", null);
        }

        @Override
        public String toString() {
            return texto;
        }
    }

    // La interfaz muestra el grupo como «O−»; la base lo guarda en dos columnas, grupo_abo y factor_rh.
    private record GrupoSanguineo(GrupoAbo abo, FactorRh rh) {

        static List<GrupoSanguineo> todos() {
            List<GrupoSanguineo> grupos = new ArrayList<>();
            for (GrupoAbo abo : GrupoAbo.values()) {
                grupos.add(new GrupoSanguineo(abo, FactorRh.NEGATIVO));
                grupos.add(new GrupoSanguineo(abo, FactorRh.POSITIVO));
            }
            return grupos;
        }

        static GrupoSanguineo de(Donante donante) {
            return new GrupoSanguineo(donante.getGrupoAbo(), donante.getFactorRh());
        }

        @Override
        public String toString() {
            return abo + (rh == FactorRh.POSITIVO ? "+" : "−");
        }
    }
}
