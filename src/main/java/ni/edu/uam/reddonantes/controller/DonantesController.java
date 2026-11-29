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
    private static final String FORMATO_CEDULA = "\\d{3}-\\d{6}-\\d{4}[A-Z]";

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
    @FXML private TextField txtCedula;
    @FXML private Label lblErrorCedula;
    @FXML private TextField txtNombre;
    @FXML private Label lblErrorNombre;
    @FXML private ComboBox<String> cmbGrupo;
    @FXML private Label lblErrorGrupo;
    @FXML private ComboBox<String> cmbDepartamento;
    @FXML private Label lblErrorDepartamento;
    @FXML private DatePicker dpFinImpedimento;
    @FXML private Button btnDarBaja;
    @FXML private Button btnGuardar;

    private final ObservableList<Donante> donantes = FXCollections.observableArrayList();
    private final FilteredList<Donante> donantesFiltrados = new FilteredList<>(donantes);
    private Control campoConError;

    @FXML
    private void initialize() {
        colCedula.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().cedula()));
        colNombre.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().nombre()));
        colGrupo.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().grupo()));
        colDepartamento.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().departamento()));
        colEstado.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().activo()
                ? new Etiqueta("Activo", VarianteEtiqueta.OK)
                : new Etiqueta("Inactivo", VarianteEtiqueta.NEUTRA)));
        colEstado.setCellFactory(columna -> new CeldaEtiqueta<>());
        colAptitud.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().aptitud()));
        colAptitud.setCellFactory(columna -> new CeldaEtiqueta<>());
        cmbGrupo.setButtonCell(new CeldaBotonCombo<>(cmbGrupo));
        cmbDepartamento.setButtonCell(new CeldaBotonCombo<>(cmbDepartamento));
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
        List<String> departamentos = List.of("Boaco", "Carazo", "Chinandega", "Chontales", "Costa Caribe Norte",
                "Costa Caribe Sur", "Estelí", "Granada", "Jinotega", "León", "Madriz", "Managua", "Masaya",
                "Matagalpa", "Nueva Segovia", "Río San Juan", "Rivas");
        cmbGrupo.getItems().setAll(grupos);
        cmbDepartamento.getItems().setAll(departamentos);
        llenarFiltro(cmbFiltroGrupo, grupos);
        llenarFiltro(cmbFiltroDepartamento, departamentos);

        // La aptitud es de muestra: la calculará el servicio (entrega E).
        donantes.setAll(
                new Donante("000-000000-0001A", "Donante de demostración A", "O+", "Managua", true,
                        new Etiqueta("Apto", VarianteEtiqueta.OK), null),
                new Donante("000-000000-0002B", "Donante de demostración B", "A−", "León", true,
                        new Etiqueta("Impedimento temporal", VarianteEtiqueta.AVISO), LocalDate.of(2026, 12, 15)),
                new Donante("000-000000-0003C", "Donante de demostración C", "O−", "Granada", true,
                        new Etiqueta("Apto", VarianteEtiqueta.OK), null),
                new Donante("000-000000-0004D", "Donante de demostración D", "B+", "Masaya", false,
                        new Etiqueta("Sin evaluar", VarianteEtiqueta.NEUTRA), null),
                new Donante("000-000000-0005E", "Donante de demostración E", "AB+", "Estelí", true,
                        new Etiqueta("No apto", VarianteEtiqueta.ERROR), null),
                new Donante("000-000000-0006F", "Donante de demostración F", "A+", "Managua", true,
                        new Etiqueta("Apto", VarianteEtiqueta.OK), null));
    }

    @FXML
    private void aplicarFiltros() {
        String nombre = txtFiltroNombre.getText().trim().toLowerCase();
        String grupo = cmbFiltroGrupo.getValue();
        String departamento = cmbFiltroDepartamento.getValue();
        donantesFiltrados.setPredicate(donante -> donante.nombre().toLowerCase().contains(nombre)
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
        if (txtNombre.getText().isBlank()) {
            marcarError(txtNombre, lblErrorNombre, "Escriba el nombre.");
        }
        if (cmbGrupo.getValue() == null) {
            marcarError(cmbGrupo, lblErrorGrupo, "Elija el grupo ABO/Rh.");
        }
        if (cmbDepartamento.getValue() == null) {
            marcarError(cmbDepartamento, lblErrorDepartamento, "Elija el departamento.");
        }
        if (campoConError != null) {
            return;
        }
        // El servicio guardará el donante, nuevo o editado.
    }

    @FXML
    private void darDeBaja() {
        // Baja lógica: el servicio marcará al donante como inactivo sin borrar su historial.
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
        if (donante == null) {
            lblTituloFicha.setText("Nuevo donante");
            txtCedula.clear();
            txtNombre.clear();
            cmbGrupo.setValue(null);
            cmbDepartamento.setValue(null);
            dpFinImpedimento.setValue(null);
            btnDarBaja.setDisable(true);
        } else {
            lblTituloFicha.setText("Editar donante");
            txtCedula.setText(donante.cedula());
            txtNombre.setText(donante.nombre());
            cmbGrupo.setValue(donante.grupo());
            cmbDepartamento.setValue(donante.departamento());
            dpFinImpedimento.setValue(donante.finImpedimento());
            btnDarBaja.setDisable(!donante.activo());
        }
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
        for (Control campo : List.of(txtCedula, txtNombre, cmbGrupo, cmbDepartamento)) {
            campo.getStyleClass().remove("campo-error");
        }
        for (Label mensaje : List.of(lblErrorCedula, lblErrorNombre, lblErrorGrupo, lblErrorDepartamento)) {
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

    private record Donante(String cedula, String nombre, String grupo, String departamento, boolean activo,
                           Etiqueta aptitud, LocalDate finImpedimento) {
    }
}
