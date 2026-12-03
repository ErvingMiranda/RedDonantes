package ni.edu.uam.reddonantes.controller;

import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.DestinoUnidad;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.service.InformeService;
import ni.edu.uam.reddonantes.service.InformeService.FiltroInventario;
import ni.edu.uam.reddonantes.service.InventarioService;
import ni.edu.uam.reddonantes.service.SolicitudService;
import ni.edu.uam.reddonantes.service.InventarioService.Caducidad;
import ni.edu.uam.reddonantes.service.InventarioService.Unidad;
import ni.edu.uam.reddonantes.service.ServicioException;
import ni.edu.uam.reddonantes.service.ValidacionException;
import ni.edu.uam.reddonantes.ui.BotonPredeterminado;
import ni.edu.uam.reddonantes.ui.CeldaEtiqueta;
import ni.edu.uam.reddonantes.ui.CeldaFecha;
import ni.edu.uam.reddonantes.ui.Etiqueta;
import ni.edu.uam.reddonantes.ui.FormatoFecha;
import ni.edu.uam.reddonantes.ui.VarianteEtiqueta;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

public class InventarioController implements ModificaDatosInicio {

    private Runnable actualizarInicio = () -> {};

    @FXML private ProgressIndicator pgrCarga;
    @FXML private Button btnInformePdf;
    @FXML private HBox boxDesconexion;
    @FXML private Label lblDesconexion;
    @FXML private Button btnReintentar;
    @FXML private Label lblError;
    @FXML private Label lblResultado;
    @FXML private Label lblExistencias;
    @FXML private Label lblSinUnidades;
    @FXML private ComboBox<String> cmbFiltroComponente;
    @FXML private ComboBox<String> cmbFiltroGrupo;
    @FXML private ComboBox<String> cmbFiltroDestino;
    @FXML private ComboBox<String> cmbFiltroCaducidad;
    @FXML private TableView<Unidad> tblUnidades;
    @FXML private TableColumn<Unidad, Long> colUnidad;
    @FXML private TableColumn<Unidad, String> colComponente;
    @FXML private TableColumn<Unidad, String> colGrupo;
    @FXML private TableColumn<Unidad, LocalDate> colVencimiento;
    @FXML private TableColumn<Unidad, Etiqueta> colDias;
    @FXML private TableColumn<Unidad, Etiqueta> colDestino;
    @FXML private VBox boxDescarte;
    @FXML private Label lblUnidadSeleccionada;
    @FXML private Label lblMotivo;
    @FXML private TextField txtMotivo;
    @FXML private Label lblErrorMotivo;
    @FXML private Button btnDescartar;

    private final InventarioService servicio;
    private final InformeService informes;
    private final GeneracionPdf.SelectorArchivo selectorArchivo;
    private final PedirFiltro pedirFiltro;
    private final TareaSegundoPlano tareas = new TareaSegundoPlano(cargando -> mostrarNodo(pgrCarga, cargando));
    private final ObservableList<Unidad> unidades = FXCollections.observableArrayList();
    private final FilteredList<Unidad> unidadesFiltradas = new FilteredList<>(unidades);
    private boolean ocupado;
    private boolean generandoPdf;
    private BorradorDescarte borradorPendiente;

    private record BorradorDescarte(long id, String motivo) {
    }

    // Muestra los parámetros del informe; vacío si el operador cancela.
    @FunctionalInterface
    interface PedirFiltro {
        Optional<FiltroInventario> pedir(Window ventana, FiltroInventario sugerido);
    }

    public InventarioController() {
        this(new InventarioService());
    }

    InventarioController(InventarioService servicio) {
        this(servicio, new InformeService(), GeneracionPdf.FILE_CHOOSER, InformeInventarioDialogoController::mostrar);
    }

    InventarioController(InventarioService servicio, InformeService informes,
                         GeneracionPdf.SelectorArchivo selectorArchivo, PedirFiltro pedirFiltro) {
        this.servicio = servicio;
        this.informes = informes;
        this.selectorArchivo = selectorArchivo;
        this.pedirFiltro = pedirFiltro;
    }

    @Override
    public void alModificarDatosInicio(Runnable actualizar) {
        actualizarInicio = actualizar;
    }

    @FXML
    private void initialize() {
        configurarTabla();
        configurarFiltros();
        lblMotivo.setLabelFor(txtMotivo);
        BotonPredeterminado.soloDentroDe(btnDescartar, boxDescarte);
        txtMotivo.textProperty().addListener((propiedad, antes, texto) -> ocultarErrorMotivo());
        mostrarEnDescarte(null);

        tblUnidades.sceneProperty().addListener((propiedad, antes, escena) -> {
            if (escena != null) {
                reintentar();
            }
        });
    }

    private void configurarTabla() {
        tblUnidades.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colUnidad.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().datos().id()));
        colUnidad.setCellFactory(columna -> new TableCell<>() {
            @Override
            protected void updateItem(Long id, boolean vacia) {
                super.updateItem(id, vacia);
                setText(vacia || id == null ? null : codigoUnidad(id));
            }
        });
        colComponente.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().datos().componente().toString()));
        colGrupo.setCellValueFactory(fila -> new SimpleStringProperty(grupo(fila.getValue())));
        colVencimiento.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().datos().fechaVencimiento()));
        colVencimiento.setCellFactory(columna -> new CeldaFecha<>());
        colDias.setCellValueFactory(fila -> new SimpleObjectProperty<>(etiquetaDias(fila.getValue())));
        colDias.setCellFactory(columna -> new CeldaEtiqueta<>());
        colDestino.setCellValueFactory(fila -> new SimpleObjectProperty<>(etiquetaDestino(fila.getValue().datos().destino())));
        colDestino.setCellFactory(columna -> new CeldaEtiqueta<>());
        colDestino.setComparator((primera, segunda) -> primera.texto().compareTo(segunda.texto()));

        SortedList<Unidad> unidadesOrdenadas = new SortedList<>(unidadesFiltradas);
        unidadesOrdenadas.comparatorProperty().bind(tblUnidades.comparatorProperty());
        tblUnidades.setItems(unidadesOrdenadas);
        tblUnidades.getSelectionModel().selectedItemProperty()
                .addListener((propiedad, antes, unidad) -> mostrarEnDescarte(unidad));
        unidadesFiltradas.addListener((ListChangeListener<Unidad>) cambio -> mostrarExistencias());
    }

    private void configurarFiltros() {
        llenarFiltro(cmbFiltroComponente, "Todos", textos(Componente.values()));
        List<String> grupos = new ArrayList<>();
        for (GrupoAbo abo : GrupoAbo.values()) {
            grupos.add(grupo(abo, FactorRh.NEGATIVO));
            grupos.add(grupo(abo, FactorRh.POSITIVO));
        }
        llenarFiltro(cmbFiltroGrupo, "Todos", grupos);
        llenarFiltro(cmbFiltroDestino, "Todos", textos(DestinoUnidad.values()));
        llenarFiltro(cmbFiltroCaducidad, "Todas", textos(Caducidad.values()));
    }

    @FXML
    private void aplicarFiltros() {
        unidadesFiltradas.setPredicate(unidad -> coincide(cmbFiltroComponente, unidad.datos().componente().toString())
                && coincide(cmbFiltroGrupo, grupo(unidad))
                && coincide(cmbFiltroDestino, unidad.datos().destino().toString())
                && coincide(cmbFiltroCaducidad, unidad.caducidad().toString()));
    }

    @FXML
    private void limpiarFiltros() {
        for (ComboBox<String> filtro : List.of(cmbFiltroComponente, cmbFiltroGrupo, cmbFiltroDestino, cmbFiltroCaducidad)) {
            filtro.getSelectionModel().selectFirst();
        }
    }

    @FXML
    private void descartarUnidad() {
        Unidad seleccionada = tblUnidades.getSelectionModel().getSelectedItem();
        if (ocupado || !disponible(seleccionada)) {
            return;
        }

        ocultarAvisos();
        ocultarErrorMotivo();
        String motivo = txtMotivo.getText();
        try {
            InventarioService.validarMotivo(motivo);
        } catch (ValidacionException e) {
            txtMotivo.getStyleClass().add("campo-error");
            lblErrorMotivo.setText(e.getMessage());
            mostrarNodo(lblErrorMotivo, true);
            txtMotivo.requestFocus();
            return;
        }

        long id = seleccionada.datos().id();
        // El motivo y «Descartar» se deshabilitan durante la operación: el foco espera en la tabla y no salta al menú.
        tblUnidades.requestFocus();
        marcarOcupado(true);
        tareas.ejecutarConIndicador(() -> {
            servicio.descartar(id, motivo);
            return null;
        }, resultado -> {
            actualizarInicio.run();
            Unidad actual = tblUnidades.getSelectionModel().getSelectedItem();
            if (actual != null && actual.datos().id() == id) {
                txtMotivo.clear();
            }
            lblResultado.setText(codigoUnidad(id) + " descartada.");
            mostrarNodo(lblResultado, true);
            cargarUnidades();
        }, error -> {
            if (error instanceof ServicioException servicioError && servicioError.isSinConexion()) {
                mostrarError("No se pudo confirmar el descarte de " + codigoUnidad(id)
                        + ". Recargue el inventario para comprobar su destino.");
                mostrarFalloDeCarga(error);
            } else {
                mostrarError(mensaje(error));
                cargarUnidades();
            }
        });
    }

    // El informe consulta la base por su cuenta: no depende de lo cargado en la tabla. Propone desde hoy hasta el último
    // día de aviso del componente filtrado (o del que avisa con más anticipación) y el grupo filtrado en pantalla.
    @FXML
    private void generarInformePdf() {
        if (generandoPdf) {
            return;
        }
        ocultarAvisos();
        LocalDate hoy = LocalDate.now(SolicitudService.ZONA);
        int grupo = cmbFiltroGrupo.getSelectionModel().getSelectedIndex();
        int componente = cmbFiltroComponente.getSelectionModel().getSelectedIndex();
        Componente filtrado = componente <= 0 ? null : Componente.values()[componente - 1];
        LocalDate hasta = filtrado == null
                ? InventarioService.finAvisoVencimiento(hoy)
                : InventarioService.finAvisoVencimiento(filtrado, hoy);
        FiltroInventario sugerido = new FiltroInventario(hoy, hasta, filtrado,
                grupo <= 0 ? null : GrupoAbo.values()[(grupo - 1) / 2],
                grupo <= 0 ? null : (grupo - 1) % 2 == 0 ? FactorRh.NEGATIVO : FactorRh.POSITIVO);
        pedirParametrosInforme(sugerido);
    }

    private void pedirParametrosInforme(FiltroInventario sugerido) {
        Window ventana = btnInformePdf.getScene() == null ? null : btnInformePdf.getScene().getWindow();
        marcarGeneracionPdf(true);
        Optional<FiltroInventario> elegido;
        try {
            elegido = pedirFiltro.pedir(ventana, sugerido);
        } finally {
            marcarGeneracionPdf(false);
        }
        if (elegido.isEmpty()) {
            return;
        }
        FiltroInventario filtro = elegido.get();
        GeneracionPdf.generar(btnInformePdf, tareas, informes, selectorArchivo,
                () -> informes.prepararInventario(filtro),
                () -> true, () -> pedirParametrosInforme(filtro),
                this::marcarGeneracionPdf,
                mensaje -> {
                    lblResultado.setText(mensaje);
                    mostrarNodo(lblResultado, true);
                },
                error -> mostrarError(error instanceof ValidacionException ? error.getMessage() : mensaje(error)));
    }

    private void marcarGeneracionPdf(boolean enCurso) {
        generandoPdf = enCurso;
        btnInformePdf.setDisable(enCurso);
    }

    @FXML
    private void reintentar() {
        if (!ocupado) {
            ocultarAvisos();
            cargarUnidades();
        }
    }

    // La vista conserva una sola operación en curso, incluida la recarga que sigue a un descarte.
    private void cargarUnidades() {
        marcarOcupado(true);
        lblSinUnidades.setText("Cargando unidades…");
        tareas.ejecutarConIndicador(servicio::listar, resultado -> {
            BorradorDescarte borrador = borradorActual();
            tblUnidades.getSelectionModel().clearSelection();
            unidades.setAll(resultado);
            if (borrador != null) {
                recuperarUnidad(borrador);
            }
            lblSinUnidades.setText("No hay unidades para mostrar.");
            mostrarExistencias();
            mostrarNodo(lblExistencias, true);
            marcarOcupado(false);
        }, this::mostrarFalloDeCarga);
    }

    private BorradorDescarte borradorActual() {
        Unidad seleccionada = tblUnidades.getSelectionModel().getSelectedItem();
        return seleccionada == null ? borradorPendiente
                : new BorradorDescarte(seleccionada.datos().id(), txtMotivo.getText());
    }

    private void recuperarUnidad(BorradorDescarte borrador) {
        // Incluso si un filtro oculta la fila, se comprueba el destino en la lista recién cargada.
        Unidad actual = unidades.stream().filter(unidad -> unidad.datos().id() == borrador.id())
                .findFirst().orElse(null);
        borradorPendiente = null;
        if (actual == null) {
            txtMotivo.clear();
            lblUnidadSeleccionada.setText(codigoUnidad(borrador.id()) + " ya no figura en el inventario.");
        } else if (tblUnidades.getItems().contains(actual)) {
            borradorPendiente = borrador;
            tblUnidades.getSelectionModel().select(actual);
        } else if (disponible(actual)) {
            borradorPendiente = borrador;
            txtMotivo.setText(borrador.motivo());
            lblUnidadSeleccionada.setText(codigoUnidad(borrador.id())
                    + " sigue disponible. Ajuste los filtros para seleccionarla.");
        } else {
            mostrarEnDescarte(actual);
        }
    }

    private void mostrarFalloDeCarga(Throwable error) {
        BorradorDescarte borrador = borradorActual();
        tblUnidades.getSelectionModel().clearSelection();
        unidades.clear();
        borradorPendiente = borrador;
        if (borrador != null) {
            txtMotivo.setText(borrador.motivo());
            lblUnidadSeleccionada.setText(codigoUnidad(borrador.id()) + " · Destino pendiente de comprobar.");
        }
        mostrarNodo(lblExistencias, false);
        lblSinUnidades.setText("Inventario sin cargar.");
        lblDesconexion.setText(mensaje(error));
        mostrarNodo(boxDesconexion, true);
        marcarOcupado(false);
    }

    private void marcarOcupado(boolean valor) {
        ocupado = valor;
        btnReintentar.setDisable(valor);
        habilitarDescarte(tblUnidades.getSelectionModel().getSelectedItem());
    }

    private void mostrarExistencias() {
        long disponibles = unidadesFiltradas.stream().filter(InventarioController::disponible).count();
        long elegibles = unidadesFiltradas.stream().filter(Unidad::elegible).count();
        lblExistencias.setText("Disponibles por destino: " + disponibles + " · Elegibles: " + elegibles);
    }

    private void mostrarEnDescarte(Unidad unidad) {
        ocultarErrorMotivo();
        if (borradorPendiente != null && disponible(unidad) && unidad.datos().id() == borradorPendiente.id()) {
            txtMotivo.setText(borradorPendiente.motivo());
        } else {
            txtMotivo.clear();
        }
        borradorPendiente = null;
        habilitarDescarte(unidad);
        if (unidad == null) {
            lblUnidadSeleccionada.setText("Seleccione una unidad disponible en la tabla.");
            return;
        }

        String codigo = codigoUnidad(unidad.datos().id());
        String detalle = switch (unidad.datos().destino()) {
            case ASIGNADA -> codigo + " está asignada a una solicitud.";
            case DESCARTADA -> codigo + " está descartada. Motivo: " + unidad.datos().motivoDescarte();
            case DISPONIBLE -> codigo + " · " + unidad.datos().componente() + " " + grupo(unidad)
                    + " · " + etiquetaDias(unidad).texto() + " · " + FormatoFecha.formatear(unidad.datos().fechaVencimiento());
        };
        lblUnidadSeleccionada.setText(detalle);
    }

    private void habilitarDescarte(Unidad unidad) {
        boolean permitido = !ocupado && disponible(unidad);
        txtMotivo.setDisable(!permitido);
        btnDescartar.setDisable(!permitido);
    }

    private static boolean disponible(Unidad unidad) {
        return unidad != null && unidad.datos().destino() == DestinoUnidad.DISPONIBLE;
    }

    private static Etiqueta etiquetaDias(Unidad unidad) {
        long dias = unidad.diasRestantes();
        return switch (unidad.caducidad()) {
            case VENCIDA -> new Etiqueta("Vencida (" + dias + ")", VarianteEtiqueta.ERROR);
            case POR_VENCER -> new Etiqueta(dias == 0 ? "Vence hoy" : dias + (dias == 1 ? " día" : " días"),
                    dias <= 1 ? VarianteEtiqueta.ERROR : VarianteEtiqueta.AVISO);
            case VIGENTE -> new Etiqueta(dias + " días", VarianteEtiqueta.NEUTRA);
        };
    }

    private static Etiqueta etiquetaDestino(DestinoUnidad destino) {
        VarianteEtiqueta variante = switch (destino) {
            case DISPONIBLE -> VarianteEtiqueta.OK;
            case DESCARTADA -> VarianteEtiqueta.ERROR;
            case ASIGNADA -> VarianteEtiqueta.NEUTRA;
        };
        return new Etiqueta(destino.toString(), variante);
    }

    private static String codigoUnidad(long id) {
        return "U-%03d".formatted(id);
    }

    private static String grupo(Unidad unidad) {
        return grupo(unidad.datos().grupoAbo(), unidad.datos().factorRh());
    }

    private static String grupo(GrupoAbo grupo, FactorRh factor) {
        return grupo + (factor == FactorRh.POSITIVO ? "+" : "−");
    }

    private static List<String> textos(Enum<?>[] valores) {
        return Arrays.stream(valores).map(Object::toString).toList();
    }

    private static void llenarFiltro(ComboBox<String> filtro, String todos, List<String> opciones) {
        filtro.getItems().setAll(todos);
        filtro.getItems().addAll(opciones);
        filtro.getSelectionModel().selectFirst();
    }

    private static boolean coincide(ComboBox<String> filtro, String valor) {
        return filtro.getSelectionModel().getSelectedIndex() <= 0 || valor.equals(filtro.getValue());
    }

    private void ocultarErrorMotivo() {
        txtMotivo.getStyleClass().remove("campo-error");
        mostrarNodo(lblErrorMotivo, false);
    }

    private void mostrarError(String mensaje) {
        lblError.setText(mensaje);
        mostrarNodo(lblError, true);
    }

    private static String mensaje(Throwable error) {
        return error instanceof ServicioException ? error.getMessage()
                : "No se pudo completar la operación. Intente de nuevo.";
    }

    private void ocultarAvisos() {
        mostrarNodo(boxDesconexion, false);
        mostrarNodo(lblError, false);
        mostrarNodo(lblResultado, false);
    }

    private static void mostrarNodo(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }
}
