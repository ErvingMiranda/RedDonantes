package ni.edu.uam.reddonantes.controller;

import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import ni.edu.uam.reddonantes.dao.InicioDAO.DatosInicio;
import ni.edu.uam.reddonantes.dao.InicioDAO.SolicitudUrgente;
import ni.edu.uam.reddonantes.dao.InicioDAO.UnidadPorVencer;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.service.InicioService;
import ni.edu.uam.reddonantes.service.ServicioException;
import ni.edu.uam.reddonantes.service.SolicitudService;
import ni.edu.uam.reddonantes.ui.Animaciones;
import ni.edu.uam.reddonantes.ui.CeldaEtiqueta;
import ni.edu.uam.reddonantes.ui.Etiqueta;
import ni.edu.uam.reddonantes.ui.VarianteEtiqueta;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

public class InicioController {
    private static final DateTimeFormatter FORMATO_FECHA =
            DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM 'de' yyyy", Locale.of("es", "NI"));

    private static final Duration VIGENCIA = Duration.ofMinutes(1);

    @FXML private Button btnActualizar;
    @FXML private Label lblEstadoUnidades;
    @FXML private Label lblVencidasSinDescartar;
    @FXML private Label lblConteoUrgentes;
    @FXML private Label lblConteoVencimientos;
    @FXML private Label lblSubtitulo;
    @FXML private ProgressIndicator pgrCarga;
    @FXML private Label lblAvisoPorVencer;
    @FXML private HBox boxDesconexion;
    @FXML private Label lblDesconexion;
    @FXML private Label lblError;
    @FXML private Label lblDonantesActivos;
    @FXML private Label lblUnidadesElegibles;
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

    private final Clock reloj;
    private final Consumer<DatosInicio> totalesLaterales;
    private final ConsultaSecuencial<LocalDate, DatosInicio> consultas;
    private Instant ultimaActualizacion;
    private LocalDate fechaDelResumen;
    private boolean cargando;
    private Map<Grupo, Label> etiquetasGrupos;

    public InicioController() {
        this(new InicioService(), Clock.system(SolicitudService.ZONA), datos -> {});
    }

    InicioController(InicioService servicio, Clock reloj, Consumer<DatosInicio> totalesLaterales) {
        this.reloj = reloj;
        this.totalesLaterales = totalesLaterales;
        consultas = new ConsultaSecuencial<>(new TareaSegundoPlano(this::mostrarCarga),
                servicio::consultar, this::mostrarResumen, this::mostrarFallo);
    }

    @FXML
    private void initialize() {
        etiquetasGrupos = Map.of(
                new Grupo(GrupoAbo.O, FactorRh.NEGATIVO), lblGrupoOMenos,
                new Grupo(GrupoAbo.O, FactorRh.POSITIVO), lblGrupoOMas,
                new Grupo(GrupoAbo.A, FactorRh.NEGATIVO), lblGrupoAMenos,
                new Grupo(GrupoAbo.A, FactorRh.POSITIVO), lblGrupoAMas,
                new Grupo(GrupoAbo.B, FactorRh.NEGATIVO), lblGrupoBMenos,
                new Grupo(GrupoAbo.B, FactorRh.POSITIVO), lblGrupoBMas,
                new Grupo(GrupoAbo.AB, FactorRh.NEGATIVO), lblGrupoABMenos,
                new Grupo(GrupoAbo.AB, FactorRh.POSITIVO), lblGrupoABMas);
        tblProximasVencer.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        colUnidad.setCellValueFactory(fila -> new SimpleStringProperty(SolicitudService.codigoUnidad(fila.getValue().id())));
        colComponente.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().componente().toString()));
        colGrupo.setCellValueFactory(fila -> new SimpleStringProperty(
                SolicitudService.textoGrupo(fila.getValue().abo(), fila.getValue().rh())));
        colDias.setCellValueFactory(fila -> {
            long dias = ChronoUnit.DAYS.between(fechaDelResumen, fila.getValue().vencimiento());
            return new SimpleObjectProperty<>(new Etiqueta(dias == 0 ? "Hoy" : Long.toString(dias), VarianteEtiqueta.AVISO));
        });
        colDias.setCellFactory(columna -> new CeldaEtiqueta<>());
        reintentar();
    }

    void actualizarSiCorresponde() {
        LocalDate hoy = LocalDate.now(reloj);
        if (!cargando && (ultimaActualizacion == null
                || !hoy.equals(fechaDelResumen)
                || !reloj.instant().isBefore(ultimaActualizacion.plus(VIGENCIA)))) {
            reintentar();
        }
    }

    void datosModificados() {
        ultimaActualizacion = null;
        consultas.invalidar();
        solicitarResumen();
    }

    @FXML
    private void reintentar() {
        if (!cargando) {
            solicitarResumen();
        }
    }

    private void solicitarResumen() {
        fechaDelResumen = LocalDate.now(reloj);
        lblSubtitulo.setText("Resumen de la jornada · " + fechaDelResumen.format(FORMATO_FECHA));
        ocultarAvisos();
        limpiarResumen("Cargando datos…");
        consultas.solicitar(fechaDelResumen);
    }

    private void mostrarResumen(DatosInicio datos) {
        ultimaActualizacion = reloj.instant();
        lblDonantesActivos.setText(Long.toString(datos.donantesActivos()));
        lblUnidadesElegibles.setText(Long.toString(datos.elegibles()));
        lblVencidasSinDescartar.setText("Vencidas sin descartar: " + datos.vencidasSinDescartar());
        lblPorVencer.setText(Long.toString(datos.porVencer()));
        lblSolicitudesUrgentes.setText(Long.toString(datos.urgentesConSaldo()));
        lblAvisoPorVencer.setText(datos.porVencer() + (datos.porVencer() == 1 ? " unidad por vencer" : " unidades por vencer"));
        mostrarNodo(lblAvisoPorVencer, datos.porVencer() > 0);
        // Solo glóbulos rojos elegibles: Inicio no desglosa plaquetas ni plasma por grupo.
        etiquetasGrupos.values().forEach(etiqueta -> mostrarGrupo(etiqueta, 0));
        for (var existencia : datos.existencias()) {
            var grupo = new Grupo(existencia.abo(), existencia.rh());
            mostrarGrupo(etiquetasGrupos.get(grupo), existencia.globulosRojosElegibles());
        }
        lblSinSolicitudesUrgentes.setText("No hay solicitudes urgentes con saldo.");
        lblEstadoUnidades.setText("No hay unidades próximas a vencer.");
        mostrarSolicitudesUrgentes(datos.urgentes());
        tblProximasVencer.getItems().setAll(datos.unidades());
        mostrarConteo(lblConteoUrgentes, datos.urgentes().size(), datos.urgentesConSaldo());
        mostrarConteo(lblConteoVencimientos, datos.unidades().size(), datos.porVencer());
        Animaciones.aparecer(lblDonantesActivos, lblUnidadesElegibles, lblPorVencer, lblSolicitudesUrgentes);
        Animaciones.aparecer(etiquetasGrupos.values().toArray(Node[]::new));
        totalesLaterales.accept(datos);
    }

    // Sin umbral de existencia baja aprobado, solo se resalta el grupo que se quedó sin unidades.
    private static void mostrarGrupo(Label etiqueta, long cantidad) {
        etiqueta.setText(Long.toString(cantidad));
        etiqueta.getParent().getStyleClass().remove("grupo-agotado");
        if (cantidad == 0) {
            etiqueta.getParent().getStyleClass().add("grupo-agotado");
        }
    }

    private static void mostrarConteo(Label etiqueta, int visibles, long total) {
        etiqueta.setText("Se muestran " + visibles + " de " + total + ".");
        mostrarNodo(etiqueta, visibles < total);
    }

    private void limpiarResumen(String estado) {
        for (Label etiqueta : List.of(lblDonantesActivos, lblUnidadesElegibles, lblPorVencer, lblSolicitudesUrgentes)) {
            etiqueta.setText("—");
        }
        lblVencidasSinDescartar.setText("Vencidas sin descartar: —");
        etiquetasGrupos.values().forEach(etiqueta -> {
            etiqueta.setText("—");
            etiqueta.getParent().getStyleClass().remove("grupo-agotado");
        });
        mostrarNodo(lblAvisoPorVencer, false);
        mostrarNodo(lblConteoUrgentes, false);
        mostrarNodo(lblConteoVencimientos, false);
        lblSinSolicitudesUrgentes.setText(estado);
        lblEstadoUnidades.setText(estado);
        mostrarSolicitudesUrgentes(List.of());
        tblProximasVencer.getItems().clear();
        totalesLaterales.accept(null);
    }

    private void mostrarFallo(Throwable error) {
        ultimaActualizacion = null;
        limpiarResumen("Datos sin cargar.");
        if (error instanceof ServicioException servicioError) {
            if (servicioError.isSinConexion()) {
                mostrarDesconexion(servicioError.getMessage());
            } else {
                mostrarError(servicioError.getMessage());
            }
        } else {
            mostrarError("No se pudo cargar el resumen de la jornada. Pulse «Actualizar» para reintentar.");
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
        Label codigo = new Label(SolicitudService.codigoSolicitud(solicitud.id()));
        codigo.getStyleClass().add("codigo");
        HBox encabezado = new HBox(4, codigo, new Label("· " + solicitud.hospital()));
        Label detalle = new Label(SolicitudService.textoGrupo(solicitud.abo(), solicitud.rh())
                + " · " + solicitud.componente());
        detalle.getStyleClass().add("texto-secundario");
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        var saldo = new Etiqueta(solicitud.saldo() + (solicitud.saldo() == 1 ? " pendiente" : " pendientes"), VarianteEtiqueta.AVISO);
        HBox elemento = new HBox(8, new VBox(2, encabezado, detalle), espacio, saldo.crearLabel());
        elemento.setAlignment(Pos.CENTER_LEFT);
        elemento.setPadding(new Insets(6, 8, 6, 8));
        elemento.getStyleClass().add("elemento-lista");
        return elemento;
    }

    private void mostrarCarga(boolean cargando) {
        this.cargando = cargando;
        btnActualizar.setDisable(cargando);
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

    private static void mostrarNodo(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

    private record Grupo(GrupoAbo abo, FactorRh rh) {
    }
}
