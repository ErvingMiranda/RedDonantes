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
import ni.edu.uam.reddonantes.ui.CeldaFecha;
import ni.edu.uam.reddonantes.ui.Etiqueta;
import ni.edu.uam.reddonantes.ui.FormatoFecha;
import ni.edu.uam.reddonantes.ui.VarianteEtiqueta;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class DonacionesController {
    private static final String SIN_CAMPANIA = "Sin campaña";

    @FXML private ProgressIndicator pgrCarga;
    @FXML private HBox boxDesconexion;
    @FXML private Label lblDesconexion;
    @FXML private Label lblError;
    @FXML private VBox boxRegistro;
    @FXML private TextField txtCedula;
    @FXML private Label lblErrorCedula;
    @FXML private Label lblSinDonante;
    @FXML private VBox boxDonante;
    @FXML private Label lblNombreDonante;
    @FXML private Label lblDatosDonante;
    @FXML private Label lblAptitud;
    @FXML private Label lblMotivo;
    @FXML private DatePicker dpFecha;
    @FXML private Label lblErrorFecha;
    @FXML private ComboBox<String> cmbCampania;
    @FXML private CheckBox chkGlobulosRojos;
    @FXML private CheckBox chkPlasma;
    @FXML private CheckBox chkPlaquetas;
    @FXML private Label lblErrorUnidades;
    @FXML private Button btnRegistrar;
    @FXML private TableView<Donacion> tblHistorial;
    @FXML private TableColumn<Donacion, LocalDate> colFecha;
    @FXML private TableColumn<Donacion, String> colCampania;
    @FXML private TableColumn<Donacion, String> colUnidades;

    private final List<Donante> donantes = new ArrayList<>();
    private Donante donanteEncontrado;
    private Control campoConError;

    @FXML
    private void initialize() {
        colFecha.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().fecha()));
        colFecha.setCellFactory(columna -> new CeldaFecha<>());
        colCampania.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().campania()));
        colUnidades.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().unidades()));
        FormatoFecha.aplicarA(dpFecha);

        // Si la cédula cambia después de buscar, el donante mostrado ya no corresponde.
        txtCedula.textProperty().addListener((propiedad, antes, ahora) -> mostrarDonante(null));
        // Enter registra solo con el foco en el formulario, no desde el historial.
        btnRegistrar.defaultButtonProperty().bind(boxRegistro.focusWithinProperty());

        cargarMuestras();
        limpiarFormulario();
    }

    private void cargarMuestras() {
        // Las mismas campañas de muestra que en Campañas, sin las planificadas, que aún no empiezan.
        String managua = nombrarCampania("Managua", LocalDate.of(2026, 11, 27));
        String leon = nombrarCampania("León", LocalDate.of(2026, 10, 20));
        String esteli = nombrarCampania("Estelí", LocalDate.of(2026, 8, 14));
        cmbCampania.getItems().setAll(SIN_CAMPANIA, managua, leon, esteli);

        // La aptitud y el motivo son de muestra: los calculará el servicio (entrega E).
        donantes.clear();
        donantes.add(new Donante("000-000000-0001A", "Donante de demostración A", "O+", "Managua", true,
                new Etiqueta("Apto", VarianteEtiqueta.OK), "",
                List.of(new Donacion(LocalDate.of(2026, 8, 14), esteli, "Glóbulos rojos, plasma"),
                        new Donacion(LocalDate.of(2026, 4, 2), SIN_CAMPANIA, "Glóbulos rojos"))));
        donantes.add(new Donante("000-000000-0002B", "Donante de demostración B", "A−", "León", false,
                new Etiqueta("Impedimento temporal", VarianteEtiqueta.AVISO),
                "No puede donar: impedimento temporal hasta el 15/12/2026.",
                List.of(new Donacion(LocalDate.of(2026, 10, 20), leon, "Plaquetas"))));
        donantes.add(new Donante("000-000000-0003C", "Donante de demostración C", "O−", "Granada", true,
                new Etiqueta("Apto", VarianteEtiqueta.OK), "", List.of()));
        donantes.add(new Donante("000-000000-0005E", "Donante de demostración E", "AB+", "Estelí", false,
                new Etiqueta("No apto", VarianteEtiqueta.ERROR),
                "No puede donar: no cumple los requisitos simulados de aptitud.", List.of()));
    }

    @FXML
    private void buscarDonante() {
        limpiarErrores();
        mostrarDonante(null);
        String cedula = txtCedula.getText().trim();
        if (cedula.isEmpty()) {
            marcarError(txtCedula, lblErrorCedula, "Escriba la cédula del donante.");
            return;
        }
        Donante donante = donantes.stream()
                .filter(posible -> posible.cedula().equalsIgnoreCase(cedula))
                .findFirst()
                .orElse(null);
        if (donante == null) {
            marcarError(txtCedula, lblErrorCedula, "No hay un donante con esa cédula.");
            return;
        }
        mostrarDonante(donante);
    }

    @FXML
    private void registrarDonacion() {
        if (donanteEncontrado == null || !donanteEncontrado.apto()) {
            return;
        }
        limpiarErrores();
        LocalDate fecha = dpFecha.getValue();
        if (fecha == null) {
            marcarError(dpFecha, lblErrorFecha, "Elija la fecha de la donación.");
        } else if (fecha.isAfter(LocalDate.now())) {
            marcarError(dpFecha, lblErrorFecha, "La fecha no puede ser posterior a hoy.");
        }
        if (!chkGlobulosRojos.isSelected() && !chkPlasma.isSelected() && !chkPlaquetas.isSelected()) {
            for (CheckBox unidad : List.of(chkGlobulosRojos, chkPlasma, chkPlaquetas)) {
                marcarError(unidad, lblErrorUnidades, "Marque al menos una unidad.");
            }
        }
        if (campoConError != null) {
            return;
        }
        // El servicio registrará la donación y sus unidades en una sola transacción.
    }

    @FXML
    private void generarConstanciaPdf() {
        // Pendiente: la constancia en PDF se generará con JasperReports.
    }

    @FXML
    private void reintentar() {
        ocultarAvisos();
        cargarMuestras();
    }

    private void mostrarDonante(Donante donante) {
        donanteEncontrado = donante;
        mostrarNodo(lblSinDonante, donante == null);
        mostrarNodo(boxDonante, donante != null);
        btnRegistrar.setDisable(donante == null || !donante.apto());
        if (donante == null) {
            tblHistorial.getItems().clear();
            return;
        }
        lblNombreDonante.setText(donante.nombre());
        lblDatosDonante.setText(donante.cedula() + " · " + donante.grupo() + " · " + donante.departamento());
        donante.aptitud().aplicarA(lblAptitud);
        lblMotivo.setText(donante.motivo());
        mostrarNodo(lblMotivo, !donante.apto());
        tblHistorial.getItems().setAll(donante.historial());
    }

    private void limpiarFormulario() {
        limpiarErrores();
        dpFecha.setValue(LocalDate.now());
        cmbCampania.setValue(SIN_CAMPANIA);
        chkGlobulosRojos.setSelected(false);
        chkPlasma.setSelected(false);
        chkPlaquetas.setSelected(false);
    }

    /** Las campañas no tienen nombre: se identifican por su lugar y su fecha de inicio. */
    private static String nombrarCampania(String lugar, LocalDate inicio) {
        return lugar + " · " + FormatoFecha.formatear(inicio);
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
        for (Control campo : List.of(txtCedula, dpFecha, chkGlobulosRojos, chkPlasma, chkPlaquetas)) {
            campo.getStyleClass().remove("campo-error");
        }
        for (Label mensaje : List.of(lblErrorCedula, lblErrorFecha, lblErrorUnidades)) {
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
        tblHistorial.getItems().clear();
    }

    private void ocultarAvisos() {
        mostrarNodo(boxDesconexion, false);
        mostrarNodo(lblError, false);
    }

    private static void mostrarNodo(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

    private record Donante(String cedula, String nombre, String grupo, String departamento, boolean apto,
                           Etiqueta aptitud, String motivo, List<Donacion> historial) {
    }

    private record Donacion(LocalDate fecha, String campania, String unidades) {
    }
}
