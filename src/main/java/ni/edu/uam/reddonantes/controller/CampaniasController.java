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
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import ni.edu.uam.reddonantes.ui.CeldaBotonCombo;
import ni.edu.uam.reddonantes.ui.CeldaEtiqueta;
import ni.edu.uam.reddonantes.ui.CeldaFecha;
import ni.edu.uam.reddonantes.ui.Etiqueta;
import ni.edu.uam.reddonantes.ui.FormatoFecha;
import ni.edu.uam.reddonantes.ui.VarianteEtiqueta;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class CampaniasController {
    private static final String PLANIFICADA = "Planificada";
    private static final String EN_CURSO = "En curso";
    private static final String FINALIZADA = "Finalizada";
    private static final String CANCELADA = "Cancelada";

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
    @FXML private ComboBox<String> cmbDepartamento;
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
    @FXML private ComboBox<String> cmbEstado;
    @FXML private Label lblErrorEstado;
    @FXML private Button btnGuardar;

    private final ObservableList<Campania> campanias = FXCollections.observableArrayList();
    private final FilteredList<Campania> campaniasFiltradas = new FilteredList<>(campanias);
    private final List<Localidad> localidadesMuestra = new ArrayList<>();
    private final Map<LocalDate, String> feriadosMuestra = new TreeMap<>();
    private Control campoConError;

    @FXML
    private void initialize() {
        tblCampanias.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colNombre.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().nombre()));
        colLugar.setCellValueFactory(fila -> new SimpleStringProperty(
                fila.getValue().lugar() + " · " + fila.getValue().departamento()));
        colInicio.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().inicio()));
        colInicio.setCellFactory(columna -> new CeldaFecha<>());
        colEstado.setCellValueFactory(fila -> new SimpleObjectProperty<>(etiquetaEstado(fila.getValue().estado())));
        colEstado.setCellFactory(columna -> new CeldaEtiqueta<>());

        SortedList<Campania> campaniasOrdenadas = new SortedList<>(campaniasFiltradas);
        campaniasOrdenadas.comparatorProperty().bind(tblCampanias.comparatorProperty());
        tblCampanias.setItems(campaniasOrdenadas);
        txtFiltroCampania.textProperty().addListener((propiedad, antes, ahora) -> aplicarFiltros());
        tblCampanias.getSelectionModel().selectedItemProperty()
                .addListener((propiedad, antes, campania) -> mostrarEnFicha(campania));
        lstLocalidades.getSelectionModel().selectedItemProperty()
                .addListener((propiedad, antes, localidad) -> elegirLocalidad(localidad));

        cmbDepartamento.setButtonCell(new CeldaBotonCombo<>(cmbDepartamento));
        cmbEstado.setButtonCell(new CeldaBotonCombo<>(cmbEstado));
        FormatoFecha.aplicarA(dpInicio);
        FormatoFecha.aplicarA(dpFin);

        // Enter guarda solo con el foco en la ficha; en el campo de localidad, Enter busca.
        btnGuardar.defaultButtonProperty().bind(boxFicha.focusWithinProperty());

        cargarMuestras();
        mostrarEnFicha(null);
    }

    private void cargarMuestras() {
        // Catálogo de V003: los 15 departamentos y las 2 regiones autónomas.
        cmbDepartamento.getItems().setAll("Boaco", "Carazo", "Chinandega", "Chontales", "Estelí", "Granada",
                "Jinotega", "León", "Madriz", "Managua", "Masaya", "Matagalpa", "Nueva Segovia", "Río San Juan",
                "Rivas", "Costa Caribe Norte", "Costa Caribe Sur");
        cmbEstado.getItems().setAll(PLANIFICADA, EN_CURSO, FINALIZADA, CANCELADA);
        cmbFiltroEstado.getItems().setAll("Todos", PLANIFICADA, EN_CURSO, FINALIZADA, CANCELADA);
        cmbFiltroEstado.getSelectionModel().selectFirst();

        // Localidades y feriados de muestra: simulan las respuestas de los servicios REST de la entrega D.
        localidadesMuestra.clear();
        localidadesMuestra.addAll(List.of(
                new Localidad("Managua", "Managua"), new Localidad("Ciudad Sandino", "Managua"),
                new Localidad("Tipitapa", "Managua"), new Localidad("Masaya", "Masaya"),
                new Localidad("Nindirí", "Masaya"), new Localidad("Granada", "Granada"),
                new Localidad("León", "León"), new Localidad("Estelí", "Estelí"),
                new Localidad("Matagalpa", "Matagalpa"), new Localidad("Jinotepe", "Carazo")));
        feriadosMuestra.clear();
        feriadosMuestra.put(LocalDate.of(2026, 12, 8), "Inmaculada Concepción");
        feriadosMuestra.put(LocalDate.of(2026, 12, 25), "Navidad");
        feriadosMuestra.put(LocalDate.of(2027, 1, 1), "Año Nuevo");

        campanias.setAll(
                new Campania("Campaña de demostración E", "Granada", "Granada",
                        LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 9), 60, PLANIFICADA),
                new Campania("Campaña de demostración D", "Masaya", "Masaya",
                        LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 6), 40, PLANIFICADA),
                new Campania("Campaña de demostración C", "Managua", "Managua",
                        LocalDate.of(2026, 11, 27), LocalDate.of(2026, 11, 30), 80, EN_CURSO),
                new Campania("Campaña de demostración F", "Rivas", "Rivas",
                        LocalDate.of(2026, 11, 15), LocalDate.of(2026, 11, 16), 25, CANCELADA),
                new Campania("Campaña de demostración B", "León", "León",
                        LocalDate.of(2026, 10, 20), LocalDate.of(2026, 10, 21), 35, FINALIZADA),
                new Campania("Campaña de demostración A", "Estelí", "Estelí",
                        LocalDate.of(2026, 8, 14), LocalDate.of(2026, 8, 15), 30, FINALIZADA));
    }

    @FXML
    private void aplicarFiltros() {
        String texto = txtFiltroCampania.getText().trim().toLowerCase();
        boolean todosLosEstados = cmbFiltroEstado.getSelectionModel().getSelectedIndex() <= 0;
        campaniasFiltradas.setPredicate(campania -> (campania.nombre().toLowerCase().contains(texto)
                || campania.lugar().toLowerCase().contains(texto)
                || campania.departamento().toLowerCase().contains(texto))
                && (todosLosEstados || campania.estado().equals(cmbFiltroEstado.getValue())));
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

    @FXML
    private void buscarLocalidad() {
        ocultarResultadosLocalidad();
        String consulta = txtBuscarLocalidad.getText().trim().toLowerCase();
        if (consulta.isEmpty()) {
            mostrarErrorLocalidad("Escriba un municipio o un departamento para buscar.");
            return;
        }
        // Aquí irá la consulta REST de localidades (entrega D), fuera del hilo de JavaFX.
        List<Localidad> encontradas = localidadesMuestra.stream()
                .filter(localidad -> localidad.nombre().toLowerCase().contains(consulta)
                        || localidad.departamento().toLowerCase().contains(consulta))
                .toList();
        if (encontradas.isEmpty()) {
            mostrarLocalidadesVacias();
        } else {
            mostrarLocalidades(encontradas);
        }
    }

    @FXML
    private void cambiarEdicionManual() {
        boolean manual = chkEdicionManual.isSelected();
        txtLugar.setDisable(!manual);
        cmbDepartamento.setDisable(!manual);
    }

    @FXML
    private void revisarFeriados() {
        LocalDate inicio = dpInicio.getValue();
        LocalDate fin = dpFin.getValue();
        if (inicio == null || fin == null || fin.isBefore(inicio)) {
            ocultarFeriado();
            return;
        }
        // Aquí irá la consulta REST de feriados (entrega D), fuera del hilo de JavaFX.
        feriadosMuestra.entrySet().stream()
                .filter(feriado -> !feriado.getKey().isBefore(inicio) && !feriado.getKey().isAfter(fin))
                .findFirst()
                .ifPresentOrElse(feriado -> mostrarAvisoFeriado("⚠ El " + FormatoFecha.formatear(feriado.getKey())
                        + " es feriado: " + feriado.getValue() + "."), this::ocultarFeriado);
    }

    @FXML
    private void guardarCampania() {
        limpiarErrores();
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
        if (!esMetaValida(txtMeta.getText())) {
            marcarError(txtMeta, lblErrorMeta, "Escriba una meta entera mayor que cero.");
        }
        if (cmbEstado.getValue() == null) {
            marcarError(cmbEstado, lblErrorEstado, "Elija el estado.");
        }
        if (campoConError != null) {
            return;
        }
        // El servicio guardará la campaña, nueva o editada.
    }

    @FXML
    private void reintentar() {
        ocultarAvisos();
        cargarMuestras();
    }

    private void mostrarEnFicha(Campania campania) {
        limpiarErrores();
        ocultarResultadosLocalidad();
        txtBuscarLocalidad.clear();
        chkEdicionManual.setSelected(false);
        cambiarEdicionManual();
        if (campania == null) {
            lblTituloFicha.setText("Nueva campaña");
            txtNombre.clear();
            txtLugar.clear();
            cmbDepartamento.setValue(null);
            dpInicio.setValue(null);
            dpFin.setValue(null);
            txtMeta.clear();
            cmbEstado.setValue(null);
        } else {
            lblTituloFicha.setText("Editar campaña");
            txtNombre.setText(campania.nombre());
            txtLugar.setText(campania.lugar());
            cmbDepartamento.setValue(campania.departamento());
            dpInicio.setValue(campania.inicio());
            dpFin.setValue(campania.fin());
            txtMeta.setText(String.valueOf(campania.meta()));
            cmbEstado.setValue(campania.estado());
        }
        revisarFeriados();
    }

    private void elegirLocalidad(Localidad localidad) {
        if (localidad != null) {
            txtLugar.setText(localidad.nombre());
            cmbDepartamento.setValue(localidad.departamento());
        }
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

    private static Etiqueta etiquetaEstado(String estado) {
        return switch (estado) {
            case EN_CURSO -> new Etiqueta(estado, VarianteEtiqueta.OK);
            case CANCELADA -> new Etiqueta(estado, VarianteEtiqueta.ERROR);
            default -> new Etiqueta(estado, VarianteEtiqueta.NEUTRA);
        };
    }

    private static boolean esMetaValida(String texto) {
        try {
            return Integer.parseInt(texto.trim()) > 0;
        } catch (NumberFormatException e) {
            return false;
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

    private record Campania(String nombre, String lugar, String departamento, LocalDate inicio, LocalDate fin,
                            int meta, String estado) {
    }

    private record Localidad(String nombre, String departamento) {
        @Override
        public String toString() {
            return nombre + " · " + departamento;
        }
    }
}
