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
import ni.edu.uam.reddonantes.ui.CeldaBotonCombo;
import ni.edu.uam.reddonantes.ui.CeldaEtiqueta;
import ni.edu.uam.reddonantes.ui.Etiqueta;
import ni.edu.uam.reddonantes.ui.FormatoFecha;
import ni.edu.uam.reddonantes.ui.VarianteEtiqueta;

import java.time.LocalDate;
import java.util.List;

public class DonantesController {
    private static final String TODOS = "Todos";
    // Mismos formatos que las restricciones CHECK de la tabla donante.
    private static final String FORMATO_CEDULA = "\\d{3}-\\d{6}-\\d{4}[A-Z]";
    private static final String FORMATO_CORREO = "[^@\\s]+@[^@\\s]+\\.[^@\\s]+";

    @FXML private ProgressIndicator pgrCarga;
    @FXML private HBox boxDesconexion;
    @FXML private Label lblDesconexion;
    @FXML private Label lblError;
    @FXML private TextField txtFiltroNombre;
    @FXML private ComboBox<String> cmbFiltroGrupo;
    @FXML private ComboBox<String> cmbFiltroDepartamento;
    @FXML private TableView<Donante> tblDonantes;
    @FXML private TableColumn<Donante, String> colCedula;
    @FXML private TableColumn<Donante, String> colNombre;
    @FXML private TableColumn<Donante, String> colGrupo;
    @FXML private TableColumn<Donante, String> colDepartamento;
    @FXML private TableColumn<Donante, Etiqueta> colEstado;
    @FXML private TableColumn<Donante, Etiqueta> colAptitud;
    @FXML private VBox boxFicha;
    @FXML private Label lblTituloFicha;
    @FXML private Label lblInfoBaja;
    @FXML private TextField txtCedula;
    @FXML private Label lblErrorCedula;
    @FXML private TextField txtNombres;
    @FXML private Label lblErrorNombres;
    @FXML private TextField txtApellidos;
    @FXML private Label lblErrorApellidos;
    @FXML private DatePicker dpFechaNacimiento;
    @FXML private Label lblErrorFechaNacimiento;
    @FXML private ComboBox<String> cmbSexo;
    @FXML private Label lblErrorSexo;
    @FXML private ComboBox<String> cmbGrupo;
    @FXML private Label lblErrorGrupo;
    @FXML private ComboBox<String> cmbDepartamento;
    @FXML private Label lblErrorDepartamento;
    @FXML private TextField txtTelefono;
    @FXML private TextField txtCorreo;
    @FXML private Label lblErrorCorreo;
    @FXML private DatePicker dpFinImpedimento;
    @FXML private Label lblErrorFinImpedimento;
    @FXML private TextField txtMotivoImpedimento;
    @FXML private VBox boxBaja;
    @FXML private TextField txtMotivoBaja;
    @FXML private Label lblErrorMotivoBaja;
    @FXML private Button btnDarBaja;
    @FXML private Button btnGuardar;

    private final ObservableList<Donante> donantes = FXCollections.observableArrayList();
    private final FilteredList<Donante> donantesFiltrados = new FilteredList<>(donantes);
    private Control campoConError;

    @FXML
    private void initialize() {
        tblDonantes.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colCedula.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().cedula()));
        colNombre.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().nombreCompleto()));
        colGrupo.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().grupo()));
        colDepartamento.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().departamento()));
        colEstado.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().activo()
                ? new Etiqueta("Activo", VarianteEtiqueta.OK)
                : new Etiqueta("Inactivo", VarianteEtiqueta.NEUTRA)));
        colEstado.setCellFactory(columna -> new CeldaEtiqueta<>());
        colAptitud.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().aptitud()));
        colAptitud.setCellFactory(columna -> new CeldaEtiqueta<>());
        cmbSexo.setButtonCell(new CeldaBotonCombo<>(cmbSexo));
        cmbGrupo.setButtonCell(new CeldaBotonCombo<>(cmbGrupo));
        cmbDepartamento.setButtonCell(new CeldaBotonCombo<>(cmbDepartamento));
        FormatoFecha.aplicarA(dpFechaNacimiento);
        FormatoFecha.aplicarA(dpFinImpedimento);

        SortedList<Donante> donantesOrdenados = new SortedList<>(donantesFiltrados);
        donantesOrdenados.comparatorProperty().bind(tblDonantes.comparatorProperty());
        tblDonantes.setItems(donantesOrdenados);
        txtFiltroNombre.textProperty().addListener((propiedad, antes, ahora) -> aplicarFiltros());
        tblDonantes.getSelectionModel().selectedItemProperty()
                .addListener((propiedad, antes, donante) -> mostrarEnFicha(donante));

        // Enter guarda solo con el foco en la ficha, para que no se dispare desde los filtros ni la tabla.
        btnGuardar.defaultButtonProperty().bind(boxFicha.focusWithinProperty());

        cargarMuestras();
        mostrarEnFicha(null);
    }

    private void cargarMuestras() {
        List<String> grupos = List.of("O−", "O+", "A−", "A+", "B−", "B+", "AB−", "AB+");
        // Catálogo de V003: los 15 departamentos y las 2 regiones autónomas.
        List<String> departamentos = List.of("Boaco", "Carazo", "Chinandega", "Chontales", "Estelí", "Granada",
                "Jinotega", "León", "Madriz", "Managua", "Masaya", "Matagalpa", "Nueva Segovia", "Río San Juan",
                "Rivas", "Costa Caribe Norte", "Costa Caribe Sur");
        cmbSexo.getItems().setAll("Femenino", "Masculino");
        cmbGrupo.getItems().setAll(grupos);
        cmbDepartamento.getItems().setAll(departamentos);
        llenarFiltro(cmbFiltroGrupo, grupos);
        llenarFiltro(cmbFiltroDepartamento, departamentos);

        // La aptitud es de muestra: la calculará el servicio (entrega E).
        donantes.setAll(
                new Donante("000-000000-0001A", "Ana", "Demostración Uno", LocalDate.of(1990, 3, 15), "Femenino",
                        "O+", "Managua", "8800-0001", "ana.demo@example.org", true,
                        new Etiqueta("Apto", VarianteEtiqueta.OK), null, "", null, ""),
                new Donante("000-000000-0002B", "Bruno", "Demostración Dos", LocalDate.of(1985, 8, 22), "Masculino",
                        "A−", "León", "8800-0002", "", true,
                        new Etiqueta("Impedimento temporal", VarianteEtiqueta.AVISO),
                        LocalDate.of(2026, 12, 15), "Impedimento temporal de demostración.", null, ""),
                new Donante("000-000000-0003C", "Carla", "Demostración Tres", LocalDate.of(1995, 1, 1), "Femenino",
                        "O−", "Granada", "8800-0003", "", true,
                        new Etiqueta("Apto", VarianteEtiqueta.OK), null, "", null, ""),
                new Donante("000-000000-0004D", "Diego", "Demostración Cuatro", LocalDate.of(1970, 9, 9), "Masculino",
                        "B+", "Masaya", "", "", false,
                        new Etiqueta("Sin evaluar", VarianteEtiqueta.NEUTRA), null, "",
                        LocalDate.of(2026, 10, 30), "Baja de demostración a petición del donante."),
                new Donante("000-000000-0005E", "Elena", "Demostración Cinco", LocalDate.of(1988, 6, 12), "Femenino",
                        "AB+", "Estelí", "8800-0005", "elena.demo@example.org", true,
                        new Etiqueta("No apto", VarianteEtiqueta.ERROR), null, "", null, ""),
                new Donante("000-000000-0006F", "Félix", "Demostración Seis", LocalDate.of(2001, 3, 14), "Masculino",
                        "A+", "Managua", "", "", true,
                        new Etiqueta("Apto", VarianteEtiqueta.OK), null, "", null, ""));
    }

    @FXML
    private void aplicarFiltros() {
        String nombre = txtFiltroNombre.getText().trim().toLowerCase();
        String grupo = cmbFiltroGrupo.getValue();
        String departamento = cmbFiltroDepartamento.getValue();
        donantesFiltrados.setPredicate(donante -> donante.nombreCompleto().toLowerCase().contains(nombre)
                && (grupo == null || grupo.equals(TODOS) || grupo.equals(donante.grupo()))
                && (departamento == null || departamento.equals(TODOS) || departamento.equals(donante.departamento())));
    }

    @FXML
    private void limpiarFiltros() {
        txtFiltroNombre.clear();
        cmbFiltroGrupo.setValue(TODOS);
        cmbFiltroDepartamento.setValue(TODOS);
    }

    @FXML
    private void nuevoDonante() {
        tblDonantes.getSelectionModel().clearSelection();
        mostrarEnFicha(null);
        txtCedula.requestFocus();
    }

    @FXML
    private void guardarDonante() {
        limpiarErrores();
        String cedula = txtCedula.getText().trim();
        if (cedula.isEmpty()) {
            marcarError(txtCedula, lblErrorCedula, "Escriba la cédula.");
        } else if (!cedula.matches(FORMATO_CEDULA)) {
            marcarError(txtCedula, lblErrorCedula, "Use el formato 000-000000-0000A.");
        }
        if (txtNombres.getText().isBlank()) {
            marcarError(txtNombres, lblErrorNombres, "Escriba los nombres.");
        }
        if (txtApellidos.getText().isBlank()) {
            marcarError(txtApellidos, lblErrorApellidos, "Escriba los apellidos.");
        }
        LocalDate nacimiento = dpFechaNacimiento.getValue();
        if (nacimiento == null) {
            marcarError(dpFechaNacimiento, lblErrorFechaNacimiento, "Elija la fecha de nacimiento.");
        } else if (nacimiento.isAfter(LocalDate.now())) {
            marcarError(dpFechaNacimiento, lblErrorFechaNacimiento, "La fecha no puede ser posterior a hoy.");
        }
        if (cmbSexo.getValue() == null) {
            marcarError(cmbSexo, lblErrorSexo, "Elija el sexo.");
        }
        if (cmbGrupo.getValue() == null) {
            marcarError(cmbGrupo, lblErrorGrupo, "Elija el grupo ABO/Rh.");
        }
        if (cmbDepartamento.getValue() == null) {
            marcarError(cmbDepartamento, lblErrorDepartamento, "Elija el departamento.");
        }
        String correo = txtCorreo.getText().trim();
        if (!correo.isEmpty() && !correo.matches(FORMATO_CORREO)) {
            marcarError(txtCorreo, lblErrorCorreo, "Escriba un correo válido o déjelo vacío.");
        }
        if (!txtMotivoImpedimento.getText().isBlank() && dpFinImpedimento.getValue() == null) {
            marcarError(dpFinImpedimento, lblErrorFinImpedimento, "Indique hasta cuándo rige el impedimento.");
        }
        if (campoConError != null) {
            return;
        }
        // El servicio guardará el donante, nuevo o editado.
    }

    @FXML
    private void darDeBaja() {
        txtMotivoBaja.clear();
        ocultarErrorMotivoBaja();
        mostrarNodo(boxBaja, true);
        txtMotivoBaja.requestFocus();
    }

    @FXML
    private void confirmarBaja() {
        ocultarErrorMotivoBaja();
        if (txtMotivoBaja.getText().isBlank()) {
            txtMotivoBaja.getStyleClass().add("campo-error");
            mostrarNodo(lblErrorMotivoBaja, true);
            txtMotivoBaja.requestFocus();
            return;
        }
        // Baja lógica: el servicio marcará al donante como inactivo, con la fecha y el motivo de la baja,
        // sin borrar su historial.
    }

    @FXML
    private void cancelarBaja() {
        mostrarNodo(boxBaja, false);
    }

    @FXML
    private void generarCarnetPdf() {
        // Pendiente: el carnet en PDF se generará con JasperReports.
    }

    @FXML
    private void reintentar() {
        ocultarAvisos();
        cargarMuestras();
    }

    private void mostrarEnFicha(Donante donante) {
        limpiarErrores();
        mostrarNodo(boxBaja, false);
        mostrarNodo(lblInfoBaja, donante != null && !donante.activo());
        if (donante == null) {
            lblTituloFicha.setText("Nuevo donante");
            for (TextField campo : List.of(txtCedula, txtNombres, txtApellidos, txtTelefono, txtCorreo,
                    txtMotivoImpedimento)) {
                campo.clear();
            }
            for (ComboBox<String> combo : List.of(cmbSexo, cmbGrupo, cmbDepartamento)) {
                combo.setValue(null);
            }
            dpFechaNacimiento.setValue(null);
            dpFinImpedimento.setValue(null);
            btnDarBaja.setDisable(true);
            return;
        }
        lblTituloFicha.setText("Editar donante");
        if (!donante.activo()) {
            lblInfoBaja.setText("Inactivo desde el " + FormatoFecha.formatear(donante.fechaBaja()) + ": "
                    + donante.motivoBaja());
        }
        txtCedula.setText(donante.cedula());
        txtNombres.setText(donante.nombres());
        txtApellidos.setText(donante.apellidos());
        dpFechaNacimiento.setValue(donante.fechaNacimiento());
        cmbSexo.setValue(donante.sexo());
        cmbGrupo.setValue(donante.grupo());
        cmbDepartamento.setValue(donante.departamento());
        txtTelefono.setText(donante.telefono());
        txtCorreo.setText(donante.correo());
        dpFinImpedimento.setValue(donante.finImpedimento());
        txtMotivoImpedimento.setText(donante.motivoImpedimento());
        btnDarBaja.setDisable(!donante.activo());
    }

    private static void llenarFiltro(ComboBox<String> filtro, List<String> opciones) {
        filtro.getItems().setAll(TODOS);
        filtro.getItems().addAll(opciones);
        filtro.setValue(TODOS);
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
        for (Control campo : List.of(txtCedula, txtNombres, txtApellidos, dpFechaNacimiento, cmbSexo, cmbGrupo,
                cmbDepartamento, txtCorreo, dpFinImpedimento)) {
            campo.getStyleClass().remove("campo-error");
        }
        for (Label mensaje : List.of(lblErrorCedula, lblErrorNombres, lblErrorApellidos, lblErrorFechaNacimiento,
                lblErrorSexo, lblErrorGrupo, lblErrorDepartamento, lblErrorCorreo, lblErrorFinImpedimento)) {
            mostrarNodo(mensaje, false);
        }
        ocultarErrorMotivoBaja();
    }

    private void ocultarErrorMotivoBaja() {
        txtMotivoBaja.getStyleClass().remove("campo-error");
        mostrarNodo(lblErrorMotivoBaja, false);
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
        donantes.clear();
    }

    private void ocultarAvisos() {
        mostrarNodo(boxDesconexion, false);
        mostrarNodo(lblError, false);
    }

    private static void mostrarNodo(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

    private record Donante(String cedula, String nombres, String apellidos, LocalDate fechaNacimiento, String sexo,
                           String grupo, String departamento, String telefono, String correo, boolean activo,
                           Etiqueta aptitud, LocalDate finImpedimento, String motivoImpedimento,
                           LocalDate fechaBaja, String motivoBaja) {

        String nombreCompleto() {
            return nombres + " " + apellidos;
        }
    }
}
