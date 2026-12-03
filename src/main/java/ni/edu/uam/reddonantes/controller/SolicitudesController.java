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
import javafx.util.StringConverter;
import ni.edu.uam.reddonantes.dao.SolicitudDAO.DatosSolicitud;
import ni.edu.uam.reddonantes.dao.SolicitudDAO.UnidadAsignada;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.EstadoSolicitud;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.Hospital;
import ni.edu.uam.reddonantes.model.PrioridadSolicitud;
import ni.edu.uam.reddonantes.service.Aptitud;
import ni.edu.uam.reddonantes.service.ConflictoException;
import ni.edu.uam.reddonantes.service.InventarioService.Unidad;
import ni.edu.uam.reddonantes.service.ServicioException;
import ni.edu.uam.reddonantes.service.SolicitudService;
import ni.edu.uam.reddonantes.service.SolicitudService.CampoSolicitud;
import ni.edu.uam.reddonantes.service.SolicitudService.Candidato;
import ni.edu.uam.reddonantes.service.SolicitudService.DetalleSolicitud;
import ni.edu.uam.reddonantes.service.SolicitudService.NuevaSolicitud;
import ni.edu.uam.reddonantes.service.SolicitudService.ResultadoAsignacion;
import ni.edu.uam.reddonantes.service.ValidacionException;
import ni.edu.uam.reddonantes.ui.BotonPredeterminado;
import ni.edu.uam.reddonantes.ui.CeldaBotonCombo;
import ni.edu.uam.reddonantes.ui.CeldaEtiqueta;
import ni.edu.uam.reddonantes.ui.CeldaFecha;
import ni.edu.uam.reddonantes.ui.Etiqueta;
import ni.edu.uam.reddonantes.ui.FormatoFecha;
import ni.edu.uam.reddonantes.ui.VarianteEtiqueta;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class SolicitudesController implements ModificaDatosInicio {

    private Runnable actualizarInicio = () -> {};

    private static final DateTimeFormatter FECHA_Y_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final String AYUDA_PROPUESTAS = "Se preseleccionan las que vencen antes y cubren el saldo. "
            + "Mostrarlas no las reserva.";

    @FXML private ProgressIndicator pgrCarga;
    @FXML private Button btnNuevaSolicitud;
    @FXML private HBox boxDesconexion;
    @FXML private Label lblDesconexion;
    @FXML private Button btnReintentar;
    @FXML private Label lblError;
    @FXML private Label lblResultado;
    @FXML private TableView<DatosSolicitud> tblSolicitudes;
    @FXML private Label lblSinSolicitudes;
    @FXML private TableColumn<DatosSolicitud, String> colCodigo;
    @FXML private TableColumn<DatosSolicitud, LocalDate> colFecha;
    @FXML private TableColumn<DatosSolicitud, String> colHospital;
    @FXML private TableColumn<DatosSolicitud, String> colComponente;
    @FXML private TableColumn<DatosSolicitud, String> colGrupo;
    @FXML private TableColumn<DatosSolicitud, Integer> colCantidad;
    @FXML private TableColumn<DatosSolicitud, Etiqueta> colPrioridad;
    @FXML private TableColumn<DatosSolicitud, Integer> colSaldo;
    @FXML private TableColumn<DatosSolicitud, Etiqueta> colEstado;
    @FXML private VBox boxDetalle;
    @FXML private Label lblTituloDetalle;
    @FXML private Label lblHospitalDetalle;
    @FXML private Label lblPedidoDetalle;
    @FXML private Label lblSaldoDetalle;
    @FXML private Label lblObservacionesDetalle;
    @FXML private Label lblUnidadesAsignadas;
    @FXML private Label lblAyudaPropuestas;
    @FXML private TableView<Unidad> tblPropuestas;
    @FXML private Label lblSinPropuestas;
    @FXML private TableColumn<Unidad, String> colPropuestaUnidad;
    @FXML private TableColumn<Unidad, String> colPropuestaGrupo;
    @FXML private TableColumn<Unidad, LocalDate> colPropuestaVence;
    @FXML private Button btnVerCandidatos;
    @FXML private Button btnConfirmar;
    @FXML private TableView<Candidato> tblCandidatos;
    @FXML private TableColumn<Candidato, String> colCandidatoNombre;
    @FXML private TableColumn<Candidato, String> colCandidatoTelefono;
    @FXML private TableColumn<Candidato, String> colCandidatoGrupo;
    @FXML private TableColumn<Candidato, String> colCandidatoDepartamento;
    @FXML private TableColumn<Candidato, Etiqueta> colCandidatoAptitud;
    @FXML private Label lblSinCandidatos;
    @FXML private VBox boxNuevaSolicitud;
    @FXML private ComboBox<Hospital> cmbHospital;
    @FXML private Label lblErrorHospital;
    @FXML private ComboBox<Componente> cmbComponente;
    @FXML private Label lblErrorComponente;
    @FXML private ComboBox<GrupoReceptor> cmbGrupoReceptor;
    @FXML private Label lblErrorGrupoReceptor;
    @FXML private TextField txtCantidad;
    @FXML private Label lblErrorCantidad;
    @FXML private ComboBox<PrioridadSolicitud> cmbPrioridad;
    @FXML private Label lblErrorPrioridad;
    @FXML private DatePicker dpFechaSolicitud;
    @FXML private Label lblErrorFechaSolicitud;
    @FXML private TextField txtObservaciones;
    @FXML private Label lblErrorObservaciones;
    @FXML private Button btnGuardarSolicitud;

    private final SolicitudService servicio;
    private final TareaSegundoPlano tareas = new TareaSegundoPlano(cargando -> mostrarNodo(pgrCarga, cargando));
    // Una sola escritura o recarga de la lista a la vez: así un segundo clic no confirma dos veces.
    private boolean ocupado;
    private boolean consultandoCandidatos;
    private DetalleSolicitud detalle;
    private Long solicitudEnPantalla;
    // Cada selección pide su detalle; si el operador ya eligió otra, la respuesta anterior se descarta.
    private long consultaDetalle;
    private Control campoConError;

    private record GrupoReceptor(GrupoAbo abo, FactorRh rh) {
        @Override
        public String toString() {
            return SolicitudService.textoGrupo(abo, rh);
        }
    }

    public SolicitudesController() {
        this(new SolicitudService());
    }

    SolicitudesController(SolicitudService servicio) {
        this.servicio = servicio;
    }

    @Override
    public void alModificarDatosInicio(Runnable actualizar) {
        actualizarInicio = actualizar;
    }

    @FXML
    private void initialize() {
        configurarTablas();
        configurarFormulario();
        BotonPredeterminado.soloDentroDe(btnGuardarSolicitud, boxNuevaSolicitud);
        mostrarDetalle(null);
        tblSolicitudes.sceneProperty().addListener((propiedad, antes, escena) -> {
            if (escena != null) {
                reintentar();
            }
        });
    }

    private void configurarTablas() {
        tblSolicitudes.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colCodigo.setCellValueFactory(fila -> new SimpleStringProperty(SolicitudService.codigoSolicitud(fila.getValue().id())));
        colFecha.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().fecha()));
        colFecha.setCellFactory(columna -> new CeldaFecha<>());
        colHospital.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().hospital()));
        colComponente.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().componente().toString()));
        colGrupo.setCellValueFactory(fila -> new SimpleStringProperty(
                SolicitudService.textoGrupo(fila.getValue().grupoAbo(), fila.getValue().factorRh())));
        colCantidad.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().cantidad()));
        colPrioridad.setCellValueFactory(fila -> new SimpleObjectProperty<>(etiquetaPrioridad(fila.getValue().prioridad())));
        colPrioridad.setCellFactory(columna -> new CeldaEtiqueta<>());
        colSaldo.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().saldo()));
        colEstado.setCellValueFactory(fila -> new SimpleObjectProperty<>(etiquetaEstado(fila.getValue().estado())));
        colEstado.setCellFactory(columna -> new CeldaEtiqueta<>());
        tblSolicitudes.getSelectionModel().selectedItemProperty()
                .addListener((propiedad, antes, solicitud) -> mostrarDetalle(solicitud));

        tblPropuestas.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colPropuestaUnidad.setCellValueFactory(fila -> new SimpleStringProperty(
                SolicitudService.codigoUnidad(fila.getValue().datos().id())));
        colPropuestaGrupo.setCellValueFactory(fila -> new SimpleStringProperty(
                SolicitudService.textoGrupo(fila.getValue().datos().grupoAbo(), fila.getValue().datos().factorRh())));
        colPropuestaVence.setCellValueFactory(fila -> new SimpleObjectProperty<>(fila.getValue().datos().fechaVencimiento()));
        colPropuestaVence.setCellFactory(columna -> new CeldaFecha<>());
        tblPropuestas.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        tblPropuestas.getSelectionModel().getSelectedItems()
                .addListener((ListChangeListener<Unidad>) cambio -> actualizarAcciones());

        tblCandidatos.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colCandidatoNombre.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().nombre()));
        colCandidatoTelefono.setCellValueFactory(fila -> new SimpleStringProperty(textoTelefono(fila.getValue().telefono())));
        colCandidatoGrupo.setCellValueFactory(fila -> new SimpleStringProperty(
                SolicitudService.textoGrupo(fila.getValue().grupoAbo(), fila.getValue().factorRh())));
        colCandidatoDepartamento.setCellValueFactory(fila -> new SimpleStringProperty(fila.getValue().departamento()
                + (fila.getValue().mismoDepartamento() ? " (del hospital)" : "")));
        colCandidatoAptitud.setCellValueFactory(fila -> new SimpleObjectProperty<>(etiquetaAptitud(fila.getValue().aptitud())));
        colCandidatoAptitud.setCellFactory(columna -> new CeldaEtiqueta<>());
    }

    private void configurarFormulario() {
        cmbHospital.setConverter(new StringConverter<>() {
            @Override
            public String toString(Hospital hospital) {
                return hospital == null ? "" : hospital.getNombre();
            }

            @Override
            public Hospital fromString(String texto) {
                return null;
            }
        });
        cmbHospital.setButtonCell(new CeldaBotonCombo<>(cmbHospital));
        cmbComponente.getItems().setAll(Componente.values());
        cmbComponente.setButtonCell(new CeldaBotonCombo<>(cmbComponente));
        List<GrupoReceptor> grupos = new ArrayList<>();
        for (GrupoAbo abo : GrupoAbo.values()) {
            grupos.add(new GrupoReceptor(abo, FactorRh.NEGATIVO));
            grupos.add(new GrupoReceptor(abo, FactorRh.POSITIVO));
        }
        cmbGrupoReceptor.getItems().setAll(grupos);
        cmbGrupoReceptor.setButtonCell(new CeldaBotonCombo<>(cmbGrupoReceptor));
        cmbPrioridad.getItems().setAll(PrioridadSolicitud.values());
        FormatoFecha.aplicarA(dpFechaSolicitud);
    }

    @FXML
    private void reintentar() {
        if (!ocupado) {
            ocultarAvisos();
            cargarSolicitudes(solicitudEnPantalla, null);
        }
    }

    // Lee la lista con su saldo derivado y los hospitales activos del formulario en una sola tarea.
    private void cargarSolicitudes(Long seleccionar, String resultado) {
        marcarOcupado(true);
        lblSinSolicitudes.setText("Cargando solicitudes…");
        tareas.ejecutarConIndicador(() -> new Carga(servicio.listar(), servicio.listarHospitalesActivos()), carga -> {
            Hospital elegido = cmbHospital.getValue();
            cmbHospital.getItems().setAll(carga.hospitales());
            cmbHospital.setValue(elegido == null ? null : carga.hospitales().stream()
                    .filter(hospital -> hospital.getId().equals(elegido.getId())).findFirst().orElse(null));
            tblSolicitudes.getItems().setAll(carga.solicitudes());
            lblSinSolicitudes.setText("No hay solicitudes registradas. Use «+ Nueva solicitud» para crear la primera.");
            marcarOcupado(false);
            if (resultado != null) {
                lblResultado.setText(resultado);
                mostrarNodo(lblResultado, true);
            }
            if (!boxNuevaSolicitud.isVisible()) {
                seleccionar(seleccionar);
            }
        }, this::mostrarFalloDeCarga);
    }

    private void seleccionar(Long id) {
        DatosSolicitud fila = id == null ? null : tblSolicitudes.getItems().stream()
                .filter(solicitud -> solicitud.id() == id).findFirst().orElse(null);
        if (fila != null) {
            tblSolicitudes.getSelectionModel().select(fila);
            tblSolicitudes.scrollTo(fila);
        } else {
            tblSolicitudes.getSelectionModel().selectFirst();
        }
    }

    private void mostrarFalloDeCarga(Throwable error) {
        tblSolicitudes.getItems().clear();
        lblSinSolicitudes.setText("Solicitudes sin cargar.");
        mostrarDesconexion(mensaje(error));
        marcarOcupado(false);
    }

    private void mostrarDetalle(DatosSolicitud solicitud) {
        consultaDetalle++;
        detalle = null;
        tblPropuestas.getItems().clear();
        tblCandidatos.getItems().clear();
        mostrarNodo(boxDetalle, solicitud != null);
        if (solicitud == null) {
            actualizarAcciones();
            return;
        }
        solicitudEnPantalla = solicitud.id();
        mostrarNodo(boxNuevaSolicitud, false);
        mostrarEncabezado(solicitud);
        lblUnidadesAsignadas.setText("Cargando…");
        lblSinPropuestas.setText("Cargando unidades propuestas…");
        lblSinCandidatos.setText("Cargando…");
        actualizarAcciones();

        long consulta = consultaDetalle;
        tareas.ejecutarConIndicador(() -> servicio.consultarDetalle(solicitud.id()), resultado -> {
            if (consulta == consultaDetalle) {
                aplicarDetalle(resultado);
            }
        }, error -> {
            if (consulta == consultaDetalle) {
                lblUnidadesAsignadas.setText("Sin cargar.");
                lblSinPropuestas.setText("No se pudieron cargar las unidades propuestas.");
                lblSinCandidatos.setText("Sin cargar.");
                mostrarErrorDeOperacion(error);
            }
        });
    }

    private void mostrarEncabezado(DatosSolicitud solicitud) {
        lblTituloDetalle.setText(SolicitudService.codigoSolicitud(solicitud.id()) + " · " + solicitud.prioridad());
        lblHospitalDetalle.setText(solicitud.hospital() + " · " + solicitud.departamento());
        lblPedidoDetalle.setText(solicitud.componente() + " " + SolicitudService.textoGrupo(solicitud.grupoAbo(),
                solicitud.factorRh()) + " · " + solicitud.cantidad() + (solicitud.cantidad() == 1 ? " solicitada" : " solicitadas")
                + " el " + FormatoFecha.formatear(solicitud.fecha()));
        String observaciones = solicitud.observaciones();
        lblObservacionesDetalle.setText("Observaciones: " + observaciones);
        mostrarNodo(lblObservacionesDetalle, observaciones != null && !observaciones.isBlank());
        etiquetaSaldo(solicitud).aplicarA(lblSaldoDetalle);
    }

    private void aplicarDetalle(DetalleSolicitud nuevo) {
        detalle = nuevo;
        mostrarEncabezado(nuevo.solicitud());
        lblUnidadesAsignadas.setText(nuevo.asignadas().isEmpty() ? "Ninguna todavía."
                : nuevo.asignadas().stream().map(SolicitudesController::textoAsignada).collect(Collectors.joining("\n")));
        lblSinPropuestas.setText(nuevo.solicitud().estado() == EstadoSolicitud.COMPLETA
                ? "La solicitud está completa." : "No hay unidades compatibles y elegibles en el inventario.");
        tblPropuestas.getItems().setAll(nuevo.propuestas());
        tblPropuestas.getSelectionModel().clearSelection();
        if (nuevo.sugeridas() > 0) {
            tblPropuestas.getSelectionModel().selectRange(0, nuevo.sugeridas());
        }
        lblSinCandidatos.setText(nuevo.admiteCandidatos()
                ? (nuevo.faltante() == 1 ? "Falta 1 unidad" : "Faltan " + nuevo.faltante() + " unidades")
                        + " que el inventario elegible no cubre. Pulse «Ver candidatos»."
                : nuevo.motivoSinCandidatos());
        actualizarAcciones();
    }

    private static String textoAsignada(UnidadAsignada unidad) {
        return SolicitudService.codigoUnidad(unidad.id()) + " · " + SolicitudService.textoGrupo(unidad.grupoAbo(),
                unidad.factorRh()) + " · asignada " + FECHA_Y_HORA.format(unidad.fechaAsignacion()
                .atZoneSameInstant(SolicitudService.ZONA)) + " · vence " + FormatoFecha.formatear(unidad.fechaVencimiento());
    }

    private void actualizarAcciones() {
        int seleccionadas = tblPropuestas.getSelectionModel().getSelectedItems().size();
        int saldo = detalle == null ? 0 : detalle.solicitud().saldo();
        btnConfirmar.setText(seleccionadas == 0 ? "Confirmar"
                : "Confirmar " + seleccionadas + (seleccionadas == 1 ? " unidad" : " unidades"));
        btnConfirmar.setDisable(ocupado || detalle == null || seleccionadas == 0 || seleccionadas > saldo);
        lblAyudaPropuestas.setText(detalle != null && seleccionadas > saldo
                ? "Seleccionó " + seleccionadas + " unidades y solo " + (saldo == 1 ? "falta 1." : "faltan " + saldo + ".")
                : AYUDA_PROPUESTAS);
        btnVerCandidatos.setDisable(!puedeConsultarCandidatos());
        btnNuevaSolicitud.setDisable(ocupado);
        btnGuardarSolicitud.setDisable(ocupado);
        btnReintentar.setDisable(ocupado);
    }

    @FXML
    private void confirmarUnidades() {
        if (ocupado || detalle == null) {
            return;
        }
        List<Long> ids = tblPropuestas.getSelectionModel().getSelectedItems().stream()
                .map(unidad -> unidad.datos().id()).toList();
        if (ids.isEmpty() || ids.size() > detalle.solicitud().saldo()) {
            return;
        }
        long id = detalle.solicitud().id();
        ocultarAvisos();
        // «Confirmar» se deshabilita durante la operación: el foco espera en la lista y no salta al menú lateral.
        tblSolicitudes.requestFocus();
        marcarOcupado(true);
        tareas.ejecutarConIndicador(() -> servicio.asignar(id, ids), resultado -> {
            actualizarInicio.run();
            marcarOcupado(false);
            cargarSolicitudes(id, textoResultado(resultado));
        }, error -> {
            marcarOcupado(false);
            if (sinConexion(error)) {
                // La respuesta se perdió: la asignación pudo confirmarse o no. Se lee la base antes de reenviar.
                tblSolicitudes.getItems().clear();
                lblSinSolicitudes.setText("Solicitudes sin cargar.");
                mostrarDesconexion("No se pudo confirmar la asignación a " + SolicitudService.codigoSolicitud(id)
                        + ". Pulse «Reintentar» para comprobar si quedó registrada antes de volver a confirmar.");
            } else {
                mostrarError(mensaje(error));
                if (error instanceof ConflictoException) {
                    // Otro operador cambió los datos: se refrescan saldo y propuesta y se pide una nueva confirmación.
                    cargarSolicitudes(id, null);
                }
            }
        });
    }

    private static String textoResultado(ResultadoAsignacion resultado) {
        return SolicitudService.codigoSolicitud(resultado.solicitudId()) + ": "
                + (resultado.asignadas() == 1 ? "1 unidad asignada. " : resultado.asignadas() + " unidades asignadas. ")
                + (resultado.saldo() == 0 ? "Solicitud completa."
                : resultado.saldo() == 1 ? "Falta 1." : "Faltan " + resultado.saldo() + ".");
    }

    @FXML
    private void verCandidatos() {
        if (!puedeConsultarCandidatos()) {
            return;
        }
        long consulta = consultaDetalle;
        long id = detalle.solicitud().id();
        consultandoCandidatos = true;
        actualizarAcciones();
        lblSinCandidatos.setText("Buscando candidatos…");
        tareas.ejecutarConIndicador(() -> servicio.consultarCandidatos(id), candidatos -> {
            consultandoCandidatos = false;
            if (consulta == consultaDetalle) {
                tblCandidatos.getItems().setAll(candidatos);
                lblSinCandidatos.setText("No hay donantes aptos y compatibles para este faltante.");
            }
            actualizarAcciones();
        }, error -> {
            consultandoCandidatos = false;
            if (consulta == consultaDetalle) {
                lblSinCandidatos.setText("No se pudieron consultar los candidatos.");
                mostrarErrorDeOperacion(error);
            }
            actualizarAcciones();
        });
    }

    private boolean puedeConsultarCandidatos() {
        return !ocupado && !consultandoCandidatos && detalle != null && detalle.admiteCandidatos();
    }

    @FXML
    private void nuevaSolicitud() {
        if (ocupado) {
            return;
        }
        tblSolicitudes.getSelectionModel().clearSelection();
        ocultarAvisos();
        limpiarErrores();
        cmbHospital.setValue(null);
        cmbComponente.setValue(null);
        cmbGrupoReceptor.setValue(null);
        txtCantidad.clear();
        cmbPrioridad.setValue(PrioridadSolicitud.NORMAL);
        FormatoFecha.mostrar(dpFechaSolicitud, servicio.hoy());
        txtObservaciones.clear();
        mostrarNodo(boxNuevaSolicitud, true);
        cmbHospital.requestFocus();
        if (cmbHospital.getItems().isEmpty()) {
            lblErrorHospital.setText("No hay hospitales activos. Active uno en Hospitales o pulse «Reintentar».");
            mostrarNodo(lblErrorHospital, true);
        }
    }

    @FXML
    private void cancelarSolicitud() {
        tblSolicitudes.requestFocus();
        mostrarNodo(boxNuevaSolicitud, false);
        limpiarErrores();
        seleccionar(solicitudEnPantalla);
    }

    @FXML
    private void guardarSolicitud() {
        if (ocupado) {
            return;
        }
        ocultarAvisos();
        limpiarErrores();
        NuevaSolicitud datos = datosDelFormulario();
        Map<CampoSolicitud, String> errores = SolicitudService.validar(datos, servicio.hoy());
        if (FormatoFecha.tieneTextoInvalido(dpFechaSolicitud)) {
            errores.put(CampoSolicitud.FECHA, FormatoFecha.MENSAJE_INVALIDA);
        }
        if (!errores.isEmpty()) {
            errores.forEach(this::marcarError);
            return;
        }
        // El formulario se oculta al registrar: el foco pasa a la lista y no al menú lateral.
        tblSolicitudes.requestFocus();
        marcarOcupado(true);
        tareas.ejecutarConIndicador(() -> servicio.registrar(datos), id -> {
            actualizarInicio.run();
            marcarOcupado(false);
            mostrarNodo(boxNuevaSolicitud, false);
            cargarSolicitudes(id, SolicitudService.codigoSolicitud(id) + " registrada.");
        }, error -> {
            marcarOcupado(false);
            if (sinConexion(error)) {
                // Sin respuesta no se sabe si se guardó: se conservan los datos y se revisa la lista antes de repetir.
                mostrarDesconexion("No se pudo confirmar el registro de la solicitud. Los datos siguen en el formulario: "
                        + "pulse «Reintentar» y revise la lista antes de guardar de nuevo.");
            } else {
                mostrarError(mensaje(error));
                if (error instanceof ConflictoException) {
                    cargarSolicitudes(null, null);
                }
            }
        });
    }

    private NuevaSolicitud datosDelFormulario() {
        Hospital hospital = cmbHospital.getValue();
        GrupoReceptor grupo = cmbGrupoReceptor.getValue();
        return new NuevaSolicitud(hospital == null ? null : hospital.getId(), cmbComponente.getValue(),
                grupo == null ? null : grupo.abo(), grupo == null ? null : grupo.rh(), cantidad(txtCantidad.getText()),
                cmbPrioridad.getValue(), dpFechaSolicitud.getValue(), txtObservaciones.getText());
    }

    private static Integer cantidad(String texto) {
        try {
            return Integer.valueOf(texto.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void marcarError(CampoSolicitud campo, String texto) {
        switch (campo) {
            case HOSPITAL -> marcarError(cmbHospital, lblErrorHospital, texto);
            case COMPONENTE -> marcarError(cmbComponente, lblErrorComponente, texto);
            case GRUPO -> marcarError(cmbGrupoReceptor, lblErrorGrupoReceptor, texto);
            case CANTIDAD -> marcarError(txtCantidad, lblErrorCantidad, texto);
            case PRIORIDAD -> marcarError(cmbPrioridad, lblErrorPrioridad, texto);
            case FECHA -> marcarError(dpFechaSolicitud, lblErrorFechaSolicitud, texto);
            case OBSERVACIONES -> marcarError(txtObservaciones, lblErrorObservaciones, texto);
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
        for (Control campo : List.of(cmbHospital, cmbComponente, cmbGrupoReceptor, txtCantidad, cmbPrioridad,
                dpFechaSolicitud, txtObservaciones)) {
            campo.getStyleClass().remove("campo-error");
        }
        for (Label mensaje : List.of(lblErrorHospital, lblErrorComponente, lblErrorGrupoReceptor, lblErrorCantidad,
                lblErrorPrioridad, lblErrorFechaSolicitud, lblErrorObservaciones)) {
            mostrarNodo(mensaje, false);
        }
    }

    private void marcarOcupado(boolean valor) {
        ocupado = valor;
        actualizarAcciones();
    }

    private static Etiqueta etiquetaPrioridad(PrioridadSolicitud prioridad) {
        return new Etiqueta(prioridad.toString(),
                prioridad == PrioridadSolicitud.URGENTE ? VarianteEtiqueta.ERROR : VarianteEtiqueta.NEUTRA);
    }

    private static Etiqueta etiquetaEstado(EstadoSolicitud estado) {
        VarianteEtiqueta variante = switch (estado) {
            case COMPLETA -> VarianteEtiqueta.OK;
            case PARCIAL -> VarianteEtiqueta.AVISO;
            case PENDIENTE -> VarianteEtiqueta.NEUTRA;
        };
        return new Etiqueta(estado.toString(), variante);
    }

    // Mismos textos y colores que la columna de aptitud de Donantes.
    private static Etiqueta etiquetaAptitud(Aptitud aptitud) {
        return switch (aptitud.estado()) {
            case APTO -> new Etiqueta("Apto", VarianteEtiqueta.OK);
            case NO_APTO -> new Etiqueta("No apto", VarianteEtiqueta.ERROR);
            case PENDIENTE -> new Etiqueta("Pendiente", VarianteEtiqueta.NEUTRA);
        };
    }

    // El teléfono es opcional en el registro del donante.
    private static String textoTelefono(String telefono) {
        return telefono == null || telefono.isBlank() ? "Sin teléfono" : telefono;
    }

    private static Etiqueta etiquetaSaldo(DatosSolicitud solicitud) {
        if (solicitud.estado() == EstadoSolicitud.COMPLETA) {
            return new Etiqueta(EstadoSolicitud.COMPLETA.toString(), VarianteEtiqueta.OK);
        }
        return new Etiqueta(solicitud.saldo() == 1 ? "Falta 1" : "Faltan " + solicitud.saldo(), VarianteEtiqueta.AVISO);
    }

    private static boolean sinConexion(Throwable error) {
        return error instanceof ServicioException servicioError && servicioError.isSinConexion();
    }

    private static String mensaje(Throwable error) {
        return error instanceof ServicioException || error instanceof ValidacionException ? error.getMessage()
                : "No se pudo completar la operación. Intente de nuevo.";
    }

    private void mostrarErrorDeOperacion(Throwable error) {
        if (sinConexion(error)) {
            mostrarDesconexion(mensaje(error));
        } else {
            mostrarError(mensaje(error));
        }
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
        mostrarNodo(lblResultado, false);
    }

    private static void mostrarNodo(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

    private record Carga(List<DatosSolicitud> solicitudes, List<Hospital> hospitales) {
    }
}
