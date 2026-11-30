package ni.edu.uam.reddonantes.controller;

import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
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
import ni.edu.uam.reddonantes.ui.VarianteEtiqueta;

import java.util.List;

public class HospitalesController {
    @FXML private ProgressIndicator pgrCarga;
    @FXML private HBox boxDesconexion;
    @FXML private Label lblDesconexion;
    @FXML private Label lblError;
    @FXML private TableView<Hospital> tblHospitales;
    @FXML private TableColumn<Hospital, String> colNombre;
    @FXML private TableColumn<Hospital, String> colDepartamento;
    @FXML private TableColumn<Hospital, String> colTelefono;
    @FXML private TableColumn<Hospital, Etiqueta> colEstado;
    @FXML private VBox boxFicha;
    @FXML private Label lblTituloFicha;
    @FXML private TextField txtNombre;
    @FXML private Label lblErrorNombre;
    @FXML private ComboBox<String> cmbDepartamento;
    @FXML private Label lblErrorDepartamento;
    @FXML private TextField txtTelefono;
    @FXML private CheckBox chkActivo;
    @FXML private Button btnGuardar;

    private Control campoConError;

    @FXML
    private void initialize() {
        tblHospitales.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colNombre.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().nombre()));
        colDepartamento.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().departamento()));
        colTelefono.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().telefono()));
        colEstado.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().activo()
                ? new Etiqueta("Activo", VarianteEtiqueta.OK)
                : new Etiqueta("Inactivo", VarianteEtiqueta.NEUTRA)));
        colEstado.setCellFactory(columna -> new CeldaEtiqueta<>());
        cmbDepartamento.setButtonCell(new CeldaBotonCombo<>(cmbDepartamento));
        tblHospitales.getSelectionModel().selectedItemProperty()
                .addListener((propiedad, antes, hospital) -> mostrarEnFicha(hospital));

        // Enter guarda solo con el foco en la ficha, no desde la tabla.
        btnGuardar.defaultButtonProperty().bind(boxFicha.focusWithinProperty());

        cargarMuestras();
        mostrarEnFicha(null);
    }

    private void cargarMuestras() {
        // Catálogo de V003: los 15 departamentos y las 2 regiones autónomas.
        cmbDepartamento.getItems().setAll("Boaco", "Carazo", "Chinandega", "Chontales", "Estelí", "Granada",
                "Jinotega", "León", "Madriz", "Managua", "Masaya", "Matagalpa", "Nueva Segovia", "Río San Juan",
                "Rivas", "Costa Caribe Norte", "Costa Caribe Sur");
        tblHospitales.getItems().setAll(
                new Hospital("Hospital de demostración A", "Managua", "2200-0001", true),
                new Hospital("Hospital de demostración B", "León", "2200-0002", true),
                new Hospital("Hospital de demostración C", "Matagalpa", "2200-0003", true),
                new Hospital("Hospital de demostración D", "Granada", "2200-0004", true));
    }

    @FXML
    private void nuevoHospital() {
        tblHospitales.getSelectionModel().clearSelection();
        mostrarEnFicha(null);
        txtNombre.requestFocus();
    }

    @FXML
    private void guardarHospital() {
        limpiarErrores();
        if (txtNombre.getText().isBlank()) {
            marcarError(txtNombre, lblErrorNombre, "Escriba el nombre del hospital.");
        }
        if (cmbDepartamento.getValue() == null) {
            marcarError(cmbDepartamento, lblErrorDepartamento, "Elija el departamento.");
        }
        if (campoConError != null) {
            return;
        }
        // El servicio guardará el hospital, nuevo o editado.
    }

    @FXML
    private void reintentar() {
        ocultarAvisos();
        cargarMuestras();
    }

    private void mostrarEnFicha(Hospital hospital) {
        limpiarErrores();
        if (hospital == null) {
            lblTituloFicha.setText("Nuevo hospital");
            txtNombre.clear();
            cmbDepartamento.setValue(null);
            txtTelefono.clear();
            chkActivo.setSelected(true);
        } else {
            lblTituloFicha.setText("Editar hospital");
            txtNombre.setText(hospital.nombre());
            cmbDepartamento.setValue(hospital.departamento());
            txtTelefono.setText(hospital.telefono());
            chkActivo.setSelected(hospital.activo());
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

    private void limpiarErrores() {
        campoConError = null;
        for (Control campo : List.of(txtNombre, cmbDepartamento)) {
            campo.getStyleClass().remove("campo-error");
        }
        for (Label mensaje : List.of(lblErrorNombre, lblErrorDepartamento)) {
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
        tblHospitales.getItems().clear();
    }

    private void ocultarAvisos() {
        mostrarNodo(boxDesconexion, false);
        mostrarNodo(lblError, false);
    }

    private static void mostrarNodo(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

    private record Hospital(String nombre, String departamento, String telefono, boolean activo) {
    }
}
