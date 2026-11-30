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
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import ni.edu.uam.reddonantes.ui.CeldaEtiqueta;
import ni.edu.uam.reddonantes.ui.CeldaFecha;
import ni.edu.uam.reddonantes.ui.Etiqueta;
import ni.edu.uam.reddonantes.ui.FormatoFecha;
import ni.edu.uam.reddonantes.ui.VarianteEtiqueta;

import java.time.LocalDate;
import java.util.List;

public class InventarioController {
    private static final String DISPONIBLE = "Disponible";
    private static final String ASIGNADA = "Asignada";
    private static final String DESCARTADA = "Descartada";
    private static final String VIGENTE = "Vigente";
    private static final String POR_VENCER = "Por vencer";
    private static final String VENCIDA = "Vencida";

    @FXML private ProgressIndicator pgrCarga;
    @FXML private HBox boxDesconexion;
    @FXML private Label lblDesconexion;
    @FXML private Label lblError;
    @FXML private ComboBox<String> cmbFiltroComponente;
    @FXML private ComboBox<String> cmbFiltroGrupo;
    @FXML private ComboBox<String> cmbFiltroDestino;
    @FXML private ComboBox<String> cmbFiltroCaducidad;
    @FXML private TableView<Unidad> tblUnidades;
    @FXML private TableColumn<Unidad, String> colUnidad;
    @FXML private TableColumn<Unidad, String> colComponente;
    @FXML private TableColumn<Unidad, String> colGrupo;
    @FXML private TableColumn<Unidad, LocalDate> colVencimiento;
    @FXML private TableColumn<Unidad, Etiqueta> colDias;
    @FXML private TableColumn<Unidad, Etiqueta> colDestino;
    @FXML private VBox boxDescarte;
    @FXML private Label lblUnidadSeleccionada;
    @FXML private TextField txtMotivo;
    @FXML private Label lblErrorMotivo;
    @FXML private Button btnDescartar;

    private final ObservableList<Unidad> unidades = FXCollections.observableArrayList();
    private final FilteredList<Unidad> unidadesFiltradas = new FilteredList<>(unidades);

    @FXML
    private void initialize() {
        tblUnidades.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colUnidad.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().codigo()));
        colComponente.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().componente()));
        colGrupo.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().grupo()));
        colVencimiento.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().vencimiento()));
        colVencimiento.setCellFactory(columna -> new CeldaFecha<>());
        colDias.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().dias()));
        colDias.setCellFactory(columna -> new CeldaEtiqueta<>());
        colDestino.setCellValueFactory(fila -> new SimpleObjectProperty<>(etiquetaDestino(fila.getValue().destino())));
        colDestino.setCellFactory(columna -> new CeldaEtiqueta<>());

        SortedList<Unidad> unidadesOrdenadas = new SortedList<>(unidadesFiltradas);
        unidadesOrdenadas.comparatorProperty().bind(tblUnidades.comparatorProperty());
        tblUnidades.setItems(unidadesOrdenadas);
        tblUnidades.getSelectionModel().selectedItemProperty()
                .addListener((propiedad, antes, unidad) -> mostrarEnDescarte(unidad));

        // Enter descarta solo con el foco en el panel de descarte, no desde los filtros ni la tabla.
        btnDescartar.defaultButtonProperty().bind(boxDescarte.focusWithinProperty());

        cargarMuestras();
        mostrarEnDescarte(null);
    }

    private void cargarMuestras() {
        llenarFiltro(cmbFiltroComponente, "Todos", List.of("Glóbulos rojos", "Plasma", "Plaquetas"));
        llenarFiltro(cmbFiltroGrupo, "Todos", List.of("O−", "O+", "A−", "A+", "B−", "B+", "AB−", "AB+"));
        llenarFiltro(cmbFiltroDestino, "Todos", List.of(DISPONIBLE, ASIGNADA, DESCARTADA));
        llenarFiltro(cmbFiltroCaducidad, "Todas", List.of(VIGENTE, POR_VENCER, VENCIDA));

        // Los días, su color y la caducidad son de muestra, tomados al 28/11/2026:
        // los calculará la regla de vencimiento del servicio (entrega E).
        unidades.setAll(
                new Unidad("U-018", "Glóbulos rojos", "B+", LocalDate.of(2026, 11, 25),
                        new Etiqueta("Vencida", VarianteEtiqueta.ERROR), VENCIDA, DISPONIBLE, ""),
                new Unidad("U-021", "Plasma", "AB+", LocalDate.of(2027, 11, 10),
                        new Etiqueta("347 días", VarianteEtiqueta.NEUTRA), VIGENTE, DISPONIBLE, ""),
                new Unidad("U-022", "Glóbulos rojos", "O+", LocalDate.of(2026, 12, 20),
                        new Etiqueta("22 días", VarianteEtiqueta.NEUTRA), VIGENTE, ASIGNADA, ""),
                new Unidad("U-024", "Plaquetas", "O+", LocalDate.of(2026, 11, 29),
                        new Etiqueta("1 día", VarianteEtiqueta.ERROR), POR_VENCER, DISPONIBLE, ""),
                new Unidad("U-026", "Plaquetas", "A+", LocalDate.of(2026, 11, 24),
                        new Etiqueta("Vencida", VarianteEtiqueta.ERROR), VENCIDA, DESCARTADA,
                        "Vencida antes de usarse."),
                new Unidad("U-027", "Glóbulos rojos", "A+", LocalDate.of(2026, 12, 28),
                        new Etiqueta("30 días", VarianteEtiqueta.NEUTRA), VIGENTE, DESCARTADA,
                        "Bolsa dañada durante el traslado."),
                new Unidad("U-029", "Glóbulos rojos", "O−", LocalDate.of(2026, 12, 8),
                        new Etiqueta("10 días", VarianteEtiqueta.NEUTRA), VIGENTE, ASIGNADA, ""),
                new Unidad("U-030", "Glóbulos rojos", "A−", LocalDate.of(2026, 11, 30),
                        new Etiqueta("2 días", VarianteEtiqueta.AVISO), POR_VENCER, DISPONIBLE, ""),
                new Unidad("U-031", "Glóbulos rojos", "O−", LocalDate.of(2026, 11, 30),
                        new Etiqueta("2 días", VarianteEtiqueta.AVISO), POR_VENCER, DISPONIBLE, ""),
                new Unidad("U-033", "Plasma", "O−", LocalDate.of(2027, 10, 2),
                        new Etiqueta("308 días", VarianteEtiqueta.NEUTRA), VIGENTE, DISPONIBLE, ""),
                new Unidad("U-035", "Glóbulos rojos", "B−", LocalDate.of(2027, 1, 5),
                        new Etiqueta("38 días", VarianteEtiqueta.NEUTRA), VIGENTE, DISPONIBLE, ""));
    }

    @FXML
    private void aplicarFiltros() {
        unidadesFiltradas.setPredicate(unidad -> coincide(cmbFiltroComponente, unidad.componente())
                && coincide(cmbFiltroGrupo, unidad.grupo())
                && coincide(cmbFiltroDestino, unidad.destino())
                && coincide(cmbFiltroCaducidad, unidad.caducidad()));
    }

    @FXML
    private void limpiarFiltros() {
        for (ComboBox<String> filtro : List.of(cmbFiltroComponente, cmbFiltroGrupo, cmbFiltroDestino, cmbFiltroCaducidad)) {
            filtro.getSelectionModel().selectFirst();
        }
    }

    @FXML
    private void descartarUnidad() {
        ocultarErrorMotivo();
        if (txtMotivo.getText().isBlank()) {
            txtMotivo.getStyleClass().add("campo-error");
            mostrarNodo(lblErrorMotivo, true);
            txtMotivo.requestFocus();
            return;
        }
        // El servicio marcará la unidad como descartada y guardará el motivo.
    }

    @FXML
    private void generarInformePdf() {
        // Pendiente: el informe en PDF se generará con JasperReports.
    }

    @FXML
    private void reintentar() {
        ocultarAvisos();
        cargarMuestras();
    }

    private void mostrarEnDescarte(Unidad unidad) {
        ocultarErrorMotivo();
        txtMotivo.clear();
        boolean sePuedeDescartar = unidad != null && unidad.destino().equals(DISPONIBLE);
        txtMotivo.setDisable(!sePuedeDescartar);
        btnDescartar.setDisable(!sePuedeDescartar);
        if (unidad == null) {
            lblUnidadSeleccionada.setText("Seleccione una unidad disponible en la tabla.");
        } else if (unidad.destino().equals(DESCARTADA)) {
            lblUnidadSeleccionada.setText(unidad.codigo() + " ya está descartada: " + unidad.motivoDescarte());
        } else if (unidad.destino().equals(ASIGNADA)) {
            lblUnidadSeleccionada.setText(unidad.codigo() + " está asignada a una solicitud; solo se descartan unidades disponibles.");
        } else {
            lblUnidadSeleccionada.setText(unidad.codigo() + " · " + unidad.componente() + " " + unidad.grupo()
                    + " · vence el " + FormatoFecha.formatear(unidad.vencimiento()));
        }
    }

    private static Etiqueta etiquetaDestino(String destino) {
        return switch (destino) {
            case DISPONIBLE -> new Etiqueta(destino, VarianteEtiqueta.OK);
            case DESCARTADA -> new Etiqueta(destino, VarianteEtiqueta.ERROR);
            default -> new Etiqueta(destino, VarianteEtiqueta.NEUTRA);
        };
    }

    private static void llenarFiltro(ComboBox<String> filtro, String todos, List<String> opciones) {
        filtro.getItems().setAll(todos);
        filtro.getItems().addAll(opciones);
        filtro.getSelectionModel().selectFirst();
    }

    /** La primera opción de cada filtro («Todos» o «Todas») deja pasar cualquier valor. */
    private static boolean coincide(ComboBox<String> filtro, String valor) {
        return filtro.getSelectionModel().getSelectedIndex() <= 0 || filtro.getValue().equals(valor);
    }

    private void ocultarErrorMotivo() {
        txtMotivo.getStyleClass().remove("campo-error");
        mostrarNodo(lblErrorMotivo, false);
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
        unidades.clear();
    }

    private void ocultarAvisos() {
        mostrarNodo(boxDesconexion, false);
        mostrarNodo(lblError, false);
    }

    private static void mostrarNodo(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

    private record Unidad(String codigo, String componente, String grupo, LocalDate vencimiento, Etiqueta dias,
                          String caducidad, String destino, String motivoDescarte) {
    }
}
