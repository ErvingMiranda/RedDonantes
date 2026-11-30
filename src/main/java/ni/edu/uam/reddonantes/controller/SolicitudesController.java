package ni.edu.uam.reddonantes.controller;

import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.SelectionMode;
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
import java.util.List;
import java.util.stream.Collectors;

public class SolicitudesController {
    private static final String URGENTE = "Urgente";
    private static final String NORMAL = "Normal";
    private static final String PENDIENTE = "Pendiente";
    private static final String PARCIAL = "Parcial";
    private static final String COMPLETA = "Completa";

    @FXML private ProgressIndicator pgrCarga;
    @FXML private HBox boxDesconexion;
    @FXML private Label lblDesconexion;
    @FXML private Label lblError;
    @FXML private TableView<Solicitud> tblSolicitudes;
    @FXML private TableColumn<Solicitud, String> colCodigo;
    @FXML private TableColumn<Solicitud, LocalDate> colFecha;
    @FXML private TableColumn<Solicitud, String> colHospital;
    @FXML private TableColumn<Solicitud, String> colComponente;
    @FXML private TableColumn<Solicitud, String> colGrupo;
    @FXML private TableColumn<Solicitud, Integer> colCantidad;
    @FXML private TableColumn<Solicitud, Etiqueta> colPrioridad;
    @FXML private TableColumn<Solicitud, Integer> colSaldo;
    @FXML private TableColumn<Solicitud, Etiqueta> colEstado;
    @FXML private VBox boxDetalle;
    @FXML private Label lblTituloDetalle;
    @FXML private Label lblHospitalDetalle;
    @FXML private Label lblPedidoDetalle;
    @FXML private Label lblSaldoDetalle;
    @FXML private Label lblObservacionesDetalle;
    @FXML private Label lblUnidadesAsignadas;
    @FXML private TableView<UnidadSolicitud> tblPropuestas;
    @FXML private TableColumn<UnidadSolicitud, String> colPropuestaUnidad;
    @FXML private TableColumn<UnidadSolicitud, String> colPropuestaGrupo;
    @FXML private TableColumn<UnidadSolicitud, LocalDate> colPropuestaVence;
    @FXML private Button btnVerCandidatos;
    @FXML private Button btnConfirmar;
    @FXML private TableView<Candidato> tblCandidatos;
    @FXML private TableColumn<Candidato, String> colCandidatoNombre;
    @FXML private TableColumn<Candidato, String> colCandidatoGrupo;
    @FXML private TableColumn<Candidato, String> colCandidatoDepartamento;
    @FXML private TableColumn<Candidato, Etiqueta> colCandidatoAptitud;
    @FXML private Label lblSinCandidatos;
    @FXML private VBox boxNuevaSolicitud;
    @FXML private ComboBox<String> cmbHospital;
    @FXML private Label lblErrorHospital;
    @FXML private ComboBox<String> cmbComponente;
    @FXML private Label lblErrorComponente;
    @FXML private ComboBox<String> cmbGrupoReceptor;
    @FXML private Label lblErrorGrupoReceptor;
    @FXML private TextField txtCantidad;
    @FXML private Label lblErrorCantidad;
    @FXML private ComboBox<String> cmbPrioridad;
    @FXML private DatePicker dpFechaSolicitud;
    @FXML private Label lblErrorFechaSolicitud;
    @FXML private TextField txtObservaciones;
    @FXML private Button btnGuardarSolicitud;

    private Control campoConError;

    @FXML
    private void initialize() {
        tblSolicitudes.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colCodigo.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().codigo()));
        colFecha.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().fecha()));
        colFecha.setCellFactory(columna -> new CeldaFecha<>());
        colHospital.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().hospital()));
        colComponente.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().componente()));
        colGrupo.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().grupo()));
        colCantidad.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().cantidad()));
        colPrioridad.setCellValueFactory(fila -> new SimpleObjectProperty<>(etiquetaPrioridad(fila.getValue().prioridad())));
        colPrioridad.setCellFactory(columna -> new CeldaEtiqueta<>());
        colSaldo.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().saldo()));
        colEstado.setCellValueFactory(fila -> new SimpleObjectProperty<>(etiquetaEstado(fila.getValue().estado())));
        colEstado.setCellFactory(columna -> new CeldaEtiqueta<>());

        tblPropuestas.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colPropuestaUnidad.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().codigo()));
        colPropuestaGrupo.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().grupo()));
        colPropuestaVence.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().vence()));
        colPropuestaVence.setCellFactory(columna -> new CeldaFecha<>());
        tblPropuestas.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        tblPropuestas.getSelectionModel().getSelectedItems()
                .addListener((ListChangeListener<UnidadSolicitud>) cambio -> actualizarBotonConfirmar());

        tblCandidatos.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colCandidatoNombre.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().nombre()));
        colCandidatoGrupo.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().grupo()));
        colCandidatoDepartamento.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().departamento()));
        colCandidatoAptitud.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().aptitud()));
        colCandidatoAptitud.setCellFactory(columna -> new CeldaEtiqueta<>());

        cmbHospital.setButtonCell(new CeldaBotonCombo<>(cmbHospital));
        cmbComponente.setButtonCell(new CeldaBotonCombo<>(cmbComponente));
        cmbGrupoReceptor.setButtonCell(new CeldaBotonCombo<>(cmbGrupoReceptor));
        FormatoFecha.aplicarA(dpFechaSolicitud);
        tblSolicitudes.getSelectionModel().selectedItemProperty()
                .addListener((propiedad, antes, solicitud) -> mostrarDetalle(solicitud));

        // Enter guarda solo con el foco en el formulario de nueva solicitud.
        btnGuardarSolicitud.defaultButtonProperty().bind(boxNuevaSolicitud.focusWithinProperty());

        cargarMuestras();
        tblSolicitudes.getSelectionModel().selectFirst();
    }

    private void cargarMuestras() {
        cmbHospital.getItems().setAll("Hospital de demostración A", "Hospital de demostración B",
                "Hospital de demostración C", "Hospital de demostración D");
        cmbComponente.getItems().setAll("Glóbulos rojos", "Plasma", "Plaquetas");
        cmbGrupoReceptor.getItems().setAll("O−", "O+", "A−", "A+", "B−", "B+", "AB−", "AB+");
        cmbPrioridad.getItems().setAll(NORMAL, URGENTE);

        // La compatibilidad, las unidades propuestas, el saldo, el estado y los candidatos son de muestra:
        // los calculará el servicio (entrega E).
        tblSolicitudes.getItems().setAll(
                new Solicitud("SOL-014", LocalDate.of(2026, 11, 28), "Hospital de demostración A", "Glóbulos rojos",
                        "O−", 3, URGENTE, "Observación de demostración.", 2, PARCIAL,
                        List.of(new UnidadSolicitud("U-029", "O−", LocalDate.of(2026, 12, 8))),
                        List.of(new UnidadSolicitud("U-031", "O−", LocalDate.of(2026, 11, 30))),
                        List.of(new Candidato("Carla Demostración Tres", "O−", "Granada",
                                new Etiqueta("Apto", VarianteEtiqueta.OK)))),
                new Solicitud("SOL-015", LocalDate.of(2026, 11, 28), "Hospital de demostración B", "Glóbulos rojos",
                        "AB−", 1, URGENTE, "", 1, PENDIENTE,
                        List.of(), List.of(), List.of()),
                new Solicitud("SOL-013", LocalDate.of(2026, 11, 27), "Hospital de demostración C", "Plaquetas",
                        "O+", 2, NORMAL, "", 2, PENDIENTE,
                        List.of(),
                        List.of(new UnidadSolicitud("U-024", "O+", LocalDate.of(2026, 11, 29))),
                        List.of(new Candidato("Ana Demostración Uno", "O+", "Managua",
                                new Etiqueta("Apto", VarianteEtiqueta.OK)))),
                new Solicitud("SOL-012", LocalDate.of(2026, 11, 20), "Hospital de demostración A", "Glóbulos rojos",
                        "O+", 1, NORMAL, "", 0, COMPLETA,
                        List.of(new UnidadSolicitud("U-022", "O+", LocalDate.of(2026, 12, 20))),
                        List.of(), List.of()));
    }

    @FXML
    private void nuevaSolicitud() {
        tblSolicitudes.getSelectionModel().clearSelection();
        limpiarErrores();
        cmbHospital.setValue(null);
        cmbComponente.setValue(null);
        cmbGrupoReceptor.setValue(null);
        txtCantidad.clear();
        cmbPrioridad.setValue(NORMAL);
        dpFechaSolicitud.setValue(LocalDate.now());
        txtObservaciones.clear();
        mostrarNodo(boxNuevaSolicitud, true);
        cmbHospital.requestFocus();
    }

    @FXML
    private void cancelarSolicitud() {
        mostrarNodo(boxNuevaSolicitud, false);
        tblSolicitudes.getSelectionModel().selectFirst();
    }

    @FXML
    private void guardarSolicitud() {
        limpiarErrores();
        if (cmbHospital.getValue() == null) {
            marcarError(cmbHospital, lblErrorHospital, "Elija el hospital.");
        }
        if (cmbComponente.getValue() == null) {
            marcarError(cmbComponente, lblErrorComponente, "Elija el componente.");
        }
        if (cmbGrupoReceptor.getValue() == null) {
            marcarError(cmbGrupoReceptor, lblErrorGrupoReceptor, "Elija el grupo del receptor.");
        }
        if (!esCantidadValida(txtCantidad.getText())) {
            marcarError(txtCantidad, lblErrorCantidad, "Escriba una cantidad entera mayor que cero.");
        }
        LocalDate fecha = dpFechaSolicitud.getValue();
        if (fecha == null) {
            marcarError(dpFechaSolicitud, lblErrorFechaSolicitud, "Elija la fecha de la solicitud.");
        } else if (fecha.isAfter(LocalDate.now())) {
            marcarError(dpFechaSolicitud, lblErrorFechaSolicitud, "La fecha no puede ser posterior a hoy.");
        }
        if (campoConError != null) {
            return;
        }
        // El servicio registrará la solicitud con su saldo inicial.
    }

    @FXML
    private void verCandidatos() {
        Solicitud solicitud = tblSolicitudes.getSelectionModel().getSelectedItem();
        if (solicitud == null) {
            return;
        }
        lblSinCandidatos.setText("No hay candidatos de demostración para esta solicitud.");
        tblCandidatos.getItems().setAll(solicitud.candidatos());
    }

    @FXML
    private void confirmarUnidades() {
        if (tblPropuestas.getSelectionModel().getSelectedItems().isEmpty()) {
            return;
        }
        // El servicio asignará las unidades y actualizará el saldo en una sola operación atómica,
        // para que una unidad no pueda asignarse dos veces.
    }

    @FXML
    private void reintentar() {
        ocultarAvisos();
        cargarMuestras();
        tblSolicitudes.getSelectionModel().selectFirst();
    }

    private void mostrarDetalle(Solicitud solicitud) {
        tblCandidatos.getItems().clear();
        lblSinCandidatos.setText("Pulse «Ver candidatos» para listar donantes de demostración.");
        mostrarNodo(boxDetalle, solicitud != null);
        if (solicitud == null) {
            tblPropuestas.getItems().clear();
            return;
        }
        mostrarNodo(boxNuevaSolicitud, false);
        lblTituloDetalle.setText(solicitud.codigo() + " · " + solicitud.prioridad());
        lblHospitalDetalle.setText(solicitud.hospital());
        lblPedidoDetalle.setText(solicitud.componente() + " " + solicitud.grupo() + " · " + solicitud.cantidad()
                + (solicitud.cantidad() == 1 ? " solicitada" : " solicitadas") + " el "
                + FormatoFecha.formatear(solicitud.fecha()));
        lblObservacionesDetalle.setText("Observaciones: " + solicitud.observaciones());
        mostrarNodo(lblObservacionesDetalle, !solicitud.observaciones().isBlank());
        etiquetaSaldo(solicitud).aplicarA(lblSaldoDetalle);
        lblUnidadesAsignadas.setText(solicitud.asignadas().isEmpty() ? "Ninguna todavía."
                : solicitud.asignadas().stream()
                        .map(unidad -> unidad.codigo() + " · " + unidad.grupo() + " · vence el " + FormatoFecha.formatear(unidad.vence()))
                        .collect(Collectors.joining("\n")));
        tblPropuestas.getItems().setAll(solicitud.propuestas());
        tblPropuestas.getSelectionModel().selectAll();
        btnVerCandidatos.setDisable(solicitud.estado().equals(COMPLETA));
        actualizarBotonConfirmar();
    }

    private void actualizarBotonConfirmar() {
        int seleccionadas = tblPropuestas.getSelectionModel().getSelectedItems().size();
        btnConfirmar.setText(seleccionadas == 0 ? "Confirmar"
                : "Confirmar " + seleccionadas + (seleccionadas == 1 ? " unidad" : " unidades"));
        btnConfirmar.setDisable(seleccionadas == 0);
    }

    private static Etiqueta etiquetaPrioridad(String prioridad) {
        return new Etiqueta(prioridad, prioridad.equals(URGENTE) ? VarianteEtiqueta.ERROR : VarianteEtiqueta.NEUTRA);
    }

    private static Etiqueta etiquetaEstado(String estado) {
        return switch (estado) {
            case COMPLETA -> new Etiqueta(estado, VarianteEtiqueta.OK);
            case PARCIAL -> new Etiqueta(estado, VarianteEtiqueta.AVISO);
            default -> new Etiqueta(estado, VarianteEtiqueta.NEUTRA);
        };
    }

    private static Etiqueta etiquetaSaldo(Solicitud solicitud) {
        if (solicitud.estado().equals(COMPLETA)) {
            return new Etiqueta(COMPLETA, VarianteEtiqueta.OK);
        }
        String texto = solicitud.saldo() == 1 ? "Falta 1" : "Faltan " + solicitud.saldo();
        return new Etiqueta(texto, VarianteEtiqueta.AVISO);
    }

    private static boolean esCantidadValida(String texto) {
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
        for (Control campo : List.of(cmbHospital, cmbComponente, cmbGrupoReceptor, txtCantidad, dpFechaSolicitud)) {
            campo.getStyleClass().remove("campo-error");
        }
        for (Label mensaje : List.of(lblErrorHospital, lblErrorComponente, lblErrorGrupoReceptor, lblErrorCantidad,
                lblErrorFechaSolicitud)) {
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
        tblSolicitudes.getItems().clear();
    }

    private void ocultarAvisos() {
        mostrarNodo(boxDesconexion, false);
        mostrarNodo(lblError, false);
    }

    private static void mostrarNodo(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

    private record Solicitud(String codigo, LocalDate fecha, String hospital, String componente, String grupo,
                             int cantidad, String prioridad, String observaciones, int saldo, String estado,
                             List<UnidadSolicitud> asignadas, List<UnidadSolicitud> propuestas,
                             List<Candidato> candidatos) {
    }

    private record UnidadSolicitud(String codigo, String grupo, LocalDate vence) {
    }

    private record Candidato(String nombre, String grupo, String departamento, Etiqueta aptitud) {
    }
}
