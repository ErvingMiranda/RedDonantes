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
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.Hospital;
import ni.edu.uam.reddonantes.service.ConflictoException;
import ni.edu.uam.reddonantes.service.HospitalService;
import ni.edu.uam.reddonantes.service.NombreDuplicadoException;
import ni.edu.uam.reddonantes.service.ServicioException;
import ni.edu.uam.reddonantes.service.ValidacionException;
import ni.edu.uam.reddonantes.ui.BotonPredeterminado;
import ni.edu.uam.reddonantes.ui.CeldaBotonCombo;
import ni.edu.uam.reddonantes.ui.CeldaEtiqueta;
import ni.edu.uam.reddonantes.ui.Deshabilitar;
import ni.edu.uam.reddonantes.ui.Etiqueta;
import ni.edu.uam.reddonantes.ui.VarianteEtiqueta;

import java.util.List;
import java.util.Objects;

public class HospitalesController {
    private static final System.Logger REGISTRO = System.getLogger(HospitalesController.class.getName());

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
    @FXML private ComboBox<Departamento> cmbDepartamento;
    @FXML private Label lblErrorDepartamento;
    @FXML private TextField txtTelefono;
    @FXML private CheckBox chkActivo;
    @FXML private Button btnNuevo;
    @FXML private Button btnGuardar;

    private final HospitalService hospitalService;
    private Control campoConError;
    // Conserva la versión que vio el operador aunque se actualice la tabla.
    private Hospital fichaOriginal;
    // Al recargar la tabla, la selección cambia sola; esta marca evita que eso toque lo escrito en la ficha.
    private boolean actualizandoTabla;
    private boolean fichaEnConflicto;
    // Mismo esquema que Donantes: el indicador de carga sigue visible mientras quede alguna tarea, y solo la
    // consulta más reciente llena la tabla o muestra su error.
    private final TareaSegundoPlano tareasBD = new TareaSegundoPlano(this::mostrarCarga);
    private long ultimaConsulta;

    public HospitalesController() {
        this(new HospitalService());
    }

    // Las pruebas de la vista pasan un servicio cuyas respuestas controlan.
    HospitalesController(HospitalService hospitalService) {
        this.hospitalService = hospitalService;
    }

    @FXML
    private void initialize() {
        tblHospitales.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colNombre.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().getNombre()));
        colDepartamento.setCellValueFactory(fila -> new SimpleStringProperty(
                fila.getValue().getDepartamento().getNombre()));
        colTelefono.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().getTelefono()));
        colEstado.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().isActivo()
                ? new Etiqueta("Activo", VarianteEtiqueta.OK)
                : new Etiqueta("Inactivo", VarianteEtiqueta.NEUTRA)));
        colEstado.setCellFactory(columna -> new CeldaEtiqueta<>());
        cmbDepartamento.setButtonCell(new CeldaBotonCombo<>(cmbDepartamento));
        tblHospitales.getSelectionModel().selectedItemProperty().addListener((propiedad, antes, hospital) -> {
            if (!actualizandoTabla) {
                mostrarEnFicha(hospital);
            }
        });

        // Enter guarda solo con el foco en la ficha, no desde la tabla.
        BotonPredeterminado.soloDentroDe(btnGuardar, boxFicha);

        mostrarEnFicha(null);
        cargarDatos();
    }

    private void cargarDatos() {
        // El catálogo de departamentos no cambia (V003, solo lectura): se carga una vez. Volver a llenar el combo
        // borraría el departamento ya elegido en la ficha.
        boolean cargarCatalogo = cmbDepartamento.getItems().isEmpty();
        long consulta = ++ultimaConsulta;
        tareasBD.ejecutarConIndicador(
                () -> new DatosVista(cargarCatalogo ? hospitalService.listarDepartamentos() : List.of(), hospitalService.listar()),
                datos -> {
                    if (cargarCatalogo && cmbDepartamento.getItems().isEmpty()) {
                        cmbDepartamento.getItems().setAll(datos.departamentos());
                    }
                    // Una consulta anterior que termina tarde no reemplaza la lista ni los avisos actuales.
                    if (consulta == ultimaConsulta) {
                        mostrarHospitales(datos.hospitales());
                    }
                },
                error -> {
                    if (consulta == ultimaConsulta) {
                        mostrarFallo(error, "");
                    }
                });
    }

    // Cambia las filas sin que la selección automática cargue otro hospital en la ficha, y vuelve a marcar el
    // que se está editando si sigue en la lista.
    private void mostrarHospitales(List<Hospital> hospitales) {
        actualizandoTabla = true;
        try {
            if (hospitales.isEmpty()) {
                mostrarVacio();
            } else {
                tblHospitales.getItems().setAll(hospitales);
            }
            tblHospitales.getSelectionModel().clearSelection();
            if (fichaOriginal != null && !fichaEnConflicto) {
                hospitales.stream()
                        .filter(hospital -> hospital.getId().equals(fichaOriginal.getId()))
                        .findFirst()
                        .ifPresent(hospital -> tblHospitales.getSelectionModel().select(hospital));
            }
        } finally {
            actualizandoTabla = false;
        }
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
        ocultarAvisos();
        if (txtNombre.getText().isBlank()) {
            marcarError(txtNombre, lblErrorNombre, "Escriba el nombre del hospital.");
        }
        if (cmbDepartamento.getValue() == null) {
            marcarError(cmbDepartamento, lblErrorDepartamento, "Elija el departamento.");
        }
        if (campoConError != null) {
            return;
        }
        Hospital hospital = leerFicha();
        mostrarGuardando(true);
        tareasBD.ejecutarConIndicador(() -> hospitalService.guardar(hospital), this::terminarGuardado,
                this::avisarFalloAlGuardar);
    }

    // Tras guardar se recarga la tabla desde la base: así se ve lo que de verdad quedó persistido.
    private void terminarGuardado(Hospital guardado) {
        mostrarGuardando(false);
        mostrarEnFicha(guardado);
        cargarDatos();
    }

    private void avisarFalloAlGuardar(Throwable error) {
        mostrarGuardando(false);
        if (error instanceof NombreDuplicadoException) {
            marcarError(txtNombre, lblErrorNombre, error.getMessage());
        } else {
            mostrarFallo(error, " La ficha conserva lo escrito: pulse «Reintentar», revise la lista y vuelva a guardar.");
        }
    }

    private void mostrarFallo(Throwable error, String siSinConexion) {
        if (error instanceof ValidacionException) {
            mostrarError(error.getMessage());
        } else if (error instanceof ConflictoException) {
            fichaEnConflicto = true;
            btnGuardar.setDisable(true);
            mostrarError(error.getMessage() + " Se conserva el borrador. Seleccione el registro para abrir la ficha actual.");
            cargarDatos();
        } else if (error instanceof ServicioException servicio && servicio.isSinConexion()) {
            mostrarDesconexion(servicio.getMessage() + siSinConexion);
        } else if (error instanceof ServicioException) {
            mostrarError(error.getMessage());
        } else {
            REGISTRO.log(System.Logger.Level.ERROR, "Error inesperado en Hospitales", error);
            mostrarError("Ocurrió un error inesperado. Intente de nuevo; si el problema sigue, avise al equipo.");
        }
    }

    @FXML
    private void reintentar() {
        ocultarAvisos();
        cargarDatos();
    }

    private void mostrarEnFicha(Hospital hospital) {
        limpiarErrores();
        if (fichaEnConflicto) {
            mostrarNodo(lblError, false);
        }
        fichaEnConflicto = false;
        btnGuardar.setDisable(false);
        fichaOriginal = hospital;
        if (hospital == null) {
            lblTituloFicha.setText("Nuevo hospital");
            txtNombre.clear();
            cmbDepartamento.setValue(null);
            txtTelefono.clear();
            chkActivo.setSelected(true);
        } else {
            lblTituloFicha.setText("Editar hospital");
            txtNombre.setText(hospital.getNombre());
            cmbDepartamento.setValue(hospital.getDepartamento());
            txtTelefono.setText(Objects.requireNonNullElse(hospital.getTelefono(), ""));
            chkActivo.setSelected(hospital.isActivo());
        }
    }

    // Objeto nuevo con los datos de la ficha: si el guardado falla, la fila de la tabla no queda alterada.
    private Hospital leerFicha() {
        Hospital hospital = new Hospital();
        if (fichaOriginal != null) {
            hospital.setId(fichaOriginal.getId());
            hospital.setVersion(fichaOriginal.getVersion());
        }
        hospital.setNombre(txtNombre.getText());
        hospital.setDepartamento(cmbDepartamento.getValue());
        hospital.setTelefono(txtTelefono.getText());
        hospital.setActivo(chkActivo.isSelected());
        return hospital;
    }

    // La respuesta del guardado pertenece a esta ficha hasta que termina la operación.
    private void mostrarGuardando(boolean guardando) {
        Deshabilitar.conservandoFoco(boxFicha, guardando);
        tblHospitales.setDisable(guardando);
        btnNuevo.setDisable(guardando);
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

    private record DatosVista(List<Departamento> departamentos, List<Hospital> hospitales) {
    }
}
