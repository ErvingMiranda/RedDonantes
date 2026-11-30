package ni.edu.uam.reddonantes.controller;

import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import ni.edu.uam.reddonantes.ui.CeldaEtiqueta;
import ni.edu.uam.reddonantes.ui.Etiqueta;
import ni.edu.uam.reddonantes.ui.VarianteEtiqueta;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public class InicioController {
    private static final DateTimeFormatter FORMATO_FECHA =
            DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM 'de' yyyy", Locale.of("es", "NI"));

    @FXML private Label lblSubtitulo;
    @FXML private ProgressIndicator pgrCarga;
    @FXML private Label lblAvisoPorVencer;
    @FXML private HBox boxDesconexion;
    @FXML private Label lblDesconexion;
    @FXML private Label lblError;
    @FXML private Label lblDonantesActivos;
    @FXML private Label lblUnidadesDisponibles;
    @FXML private Label lblPorVencer;
    @FXML private Label lblSolicitudesUrgentes;
    @FXML private Label lblGrupoOMenos;
    @FXML private Label lblGrupoOMas;
    @FXML private Label lblGrupoAMenos;
    @FXML private Label lblGrupoAMas;
    @FXML private Label lblGrupoBMenos;
    @FXML private Label lblGrupoBMas;
    @FXML private Label lblGrupoABMenos;
    @FXML private Label lblGrupoABMas;
    @FXML private VBox boxSolicitudesUrgentes;
    @FXML private Label lblSinSolicitudesUrgentes;
    @FXML private TableView<UnidadPorVencer> tblProximasVencer;
    @FXML private TableColumn<UnidadPorVencer, String> colUnidad;
    @FXML private TableColumn<UnidadPorVencer, String> colComponente;
    @FXML private TableColumn<UnidadPorVencer, String> colGrupo;
    @FXML private TableColumn<UnidadPorVencer, Etiqueta> colDias;

    @FXML
    private void initialize() {
        lblSubtitulo.setText("Resumen de la jornada · " + LocalDate.now().format(FORMATO_FECHA));
        tblProximasVencer.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        colUnidad.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().unidad()));
        colComponente.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().componente()));
        colGrupo.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().grupo()));
        colDias.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().dias()));
        colDias.setCellFactory(columna -> new CeldaEtiqueta<>());
        cargarMuestras();
    }

    private void cargarMuestras() {
        mostrarResumen(24, 38, 3, 2);
        // El rojo de los grupos es de muestra: lo decidirá el servicio cuando se conecten los datos.
        mostrarGrupo(lblGrupoOMenos, 2, true);
        mostrarGrupo(lblGrupoOMas, 9, false);
        mostrarGrupo(lblGrupoAMenos, 1, true);
        mostrarGrupo(lblGrupoAMas, 8, false);
        mostrarGrupo(lblGrupoBMenos, 2, true);
        mostrarGrupo(lblGrupoBMas, 7, false);
        mostrarGrupo(lblGrupoABMenos, 0, true);
        mostrarGrupo(lblGrupoABMas, 3, false);
        // La etiqueta de disponibilidad es de muestra: la decidirá el servicio cuando se conecten los datos.
        mostrarSolicitudesUrgentes(List.of(
                new SolicitudUrgente("SOL-014", "Hospital de demostración A", "O−", "Glóbulos rojos", 3,
                        new Etiqueta("1 disponible", VarianteEtiqueta.AVISO)),
                new SolicitudUrgente("SOL-015", "Hospital de demostración B", "AB−", "Glóbulos rojos", 1,
                        new Etiqueta("Sin existencias", VarianteEtiqueta.ERROR))));
        // El color de los días es de muestra: lo decidirá la regla de vencimiento del servicio (entrega E).
        tblProximasVencer.setItems(FXCollections.observableArrayList(
                new UnidadPorVencer("U-024", "Plaquetas", "O+", new Etiqueta("1", VarianteEtiqueta.ERROR)),
                new UnidadPorVencer("U-030", "Glóbulos rojos", "A−", new Etiqueta("2", VarianteEtiqueta.AVISO)),
                new UnidadPorVencer("U-031", "Glóbulos rojos", "O−", new Etiqueta("2", VarianteEtiqueta.AVISO))));
    }

    @FXML
    private void reintentar() {
        ocultarAvisos();
        cargarMuestras();
    }

    private void mostrarResumen(int donantesActivos, int unidadesDisponibles, int porVencer, int solicitudesUrgentes) {
        lblDonantesActivos.setText(String.valueOf(donantesActivos));
        lblUnidadesDisponibles.setText(String.valueOf(unidadesDisponibles));
        lblPorVencer.setText(String.valueOf(porVencer));
        lblSolicitudesUrgentes.setText(String.valueOf(solicitudesUrgentes));
        lblAvisoPorVencer.setText("⚠ " + porVencer + (porVencer == 1 ? " unidad por vencer" : " unidades por vencer"));
        mostrarNodo(lblAvisoPorVencer, porVencer > 0);
    }

    private void mostrarGrupo(Label lblCantidad, int cantidad, boolean existenciaBaja) {
        lblCantidad.setText(String.valueOf(cantidad));
        Node casilla = lblCantidad.getParent();
        casilla.getStyleClass().remove("grupo-bajo");
        if (existenciaBaja) {
            casilla.getStyleClass().add("grupo-bajo");
        }
    }

    private void mostrarSolicitudesUrgentes(List<SolicitudUrgente> solicitudes) {
        if (solicitudes.isEmpty()) {
            boxSolicitudesUrgentes.getChildren().setAll(lblSinSolicitudesUrgentes);
        } else {
            boxSolicitudesUrgentes.getChildren().setAll(solicitudes.stream().map(this::crearElementoSolicitud).toList());
        }
    }

    private HBox crearElementoSolicitud(SolicitudUrgente solicitud) {
        Label codigo = new Label(solicitud.codigo());
        codigo.getStyleClass().add("codigo");
        HBox encabezado = new HBox(4, codigo, new Label("· " + solicitud.hospital()));
        Label detalle = new Label(solicitud.grupo() + " · " + solicitud.componente() + " · " + solicitud.solicitadas()
                + (solicitud.solicitadas() == 1 ? " solicitada" : " solicitadas"));
        detalle.getStyleClass().add("texto-secundario");
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox elemento = new HBox(8, new VBox(2, encabezado, detalle), espacio, solicitud.disponibilidad().crearLabel());
        elemento.setAlignment(Pos.CENTER_LEFT);
        elemento.setPadding(new Insets(6, 8, 6, 8));
        elemento.getStyleClass().add("elemento-lista");
        return elemento;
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
        mostrarSolicitudesUrgentes(List.of());
        tblProximasVencer.getItems().clear();
    }

    private void ocultarAvisos() {
        mostrarNodo(boxDesconexion, false);
        mostrarNodo(lblError, false);
    }

    private static void mostrarNodo(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

    private record SolicitudUrgente(String codigo, String hospital, String grupo, String componente,
                                    int solicitadas, Etiqueta disponibilidad) {
    }

    private record UnidadPorVencer(String unidad, String componente, String grupo, Etiqueta dias) {
    }
}
