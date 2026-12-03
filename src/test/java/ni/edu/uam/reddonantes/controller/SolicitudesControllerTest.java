package ni.edu.uam.reddonantes.controller;

import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import ni.edu.uam.reddonantes.dao.SolicitudDAO.DatosSolicitud;
import ni.edu.uam.reddonantes.dao.SolicitudDAO.UnidadAsignada;
import ni.edu.uam.reddonantes.dao.UnidadSanguineaDAO.DatosUnidad;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.DestinoUnidad;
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
import ni.edu.uam.reddonantes.service.SolicitudService.Candidato;
import ni.edu.uam.reddonantes.service.SolicitudService.DetalleSolicitud;
import ni.edu.uam.reddonantes.service.SolicitudService.NuevaSolicitud;
import ni.edu.uam.reddonantes.service.SolicitudService.ResultadoAsignacion;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static ni.edu.uam.reddonantes.controller.PruebasFx.enFx;
import static ni.edu.uam.reddonantes.controller.PruebasFx.esperar;
import static ni.edu.uam.reddonantes.controller.PruebasFx.visible;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SolicitudesControllerTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 1);
    private final SolicitudesFalsas servicio = new SolicitudesFalsas();

    @BeforeAll
    static void iniciarJavaFx() {
        PruebasFx.iniciar();
    }

    @Test
    void cargaElFxmlIndividualYMuestraElEstadoVacio() {
        CompletableFuture<List<DatosSolicitud>> carga = servicio.prepararLista();
        Map<String, Object> vista = cargar();
        assertTrue(visible(vista, "pgrCarga"));
        assertEquals("Cargando solicitudes…", texto(vista, "lblSinSolicitudes"));
        assertTrue(deshabilitado(vista, "btnNuevaSolicitud"));

        carga.complete(List.of());
        esperar("lista vacía", () -> !visible(vista, "pgrCarga"));
        assertEquals("No hay solicitudes registradas. Use «+ Nueva solicitud» para crear la primera.",
                texto(vista, "lblSinSolicitudes"));
        assertFalse(visible(vista, "boxDetalle"));
        assertFalse(visible(vista, "boxDesconexion"));
        assertFalse(deshabilitado(vista, "btnNuevaSolicitud"));
    }

    @Test
    void muestraElDetalleConElHistorialYPreseleccionaLasQueCubrenElSaldo() {
        servicio.detalles.put(14L, detalle(fila(14, PrioridadSolicitud.URGENTE, 3, 1),
                List.of(asignada(29)), List.of(unidad(31, 0), unidad(32, 2), unidad(40, 9))));
        Map<String, Object> vista = cargarCon(fila(14, PrioridadSolicitud.URGENTE, 3, 1), fila(15, PrioridadSolicitud.NORMAL, 1, 0));
        esperar("detalle de SOL-014", () -> texto(vista, "btnConfirmar").equals("Confirmar 2 unidades"));

        assertEquals("SOL-014 · Urgente", texto(vista, "lblTituloDetalle"));
        assertEquals("Hospital de demostración A · Managua", texto(vista, "lblHospitalDetalle"));
        assertEquals("Glóbulos rojos O− · 3 solicitadas el 30/11/2026", texto(vista, "lblPedidoDetalle"));
        assertEquals("Faltan 2", texto(vista, "lblSaldoDetalle"));
        assertEquals("U-029 · O− · asignada 30/11/2026 18:00 · vence 08/12/2026", texto(vista, "lblUnidadesAsignadas"));
        assertEquals(List.of(31L, 32L), seleccionadas(vista));
        assertFalse(deshabilitado(vista, "btnConfirmar"));
        assertTrue(deshabilitado(vista, "btnVerCandidatos"));
        assertEquals("El inventario elegible cubre el saldo; no hace falta consultar candidatos.",
                texto(vista, "lblSinCandidatos"));

        enFx(() -> propuestas(vista).getSelectionModel().selectAll());
        assertTrue(deshabilitado(vista, "btnConfirmar"));
        assertEquals("Seleccionó 3 unidades y solo faltan 2.", texto(vista, "lblAyudaPropuestas"));
        enFx(() -> propuestas(vista).getSelectionModel().clearSelection());
        assertEquals("Confirmar", texto(vista, "btnConfirmar"));
        assertTrue(deshabilitado(vista, "btnConfirmar"));
    }

    @Test
    void bloqueaElSegundoClicHastaConfirmarYLuegoRecargaConElResultado() {
        DatosSolicitud antes = fila(14, PrioridadSolicitud.URGENTE, 3, 1);
        servicio.detalles.put(14L, detalle(antes, List.of(), List.of(unidad(31, 0), unidad(32, 2))));
        Map<String, Object> vista = cargarCon(antes);
        esperar("propuesta lista", () -> !deshabilitado(vista, "btnConfirmar"));

        CompletableFuture<List<DatosSolicitud>> recarga = servicio.prepararLista();
        enFx(() -> boton(vista, "btnConfirmar").fire());
        esperar("asignación enviada", () -> servicio.asignaciones.get() == 1);
        assertTrue(deshabilitado(vista, "btnConfirmar"));
        assertTrue(deshabilitado(vista, "btnReintentar"));
        enFx(() -> {
            boton(vista, "btnConfirmar").fire();
            boton(vista, "btnReintentar").fire();
            boton(vista, "btnNuevaSolicitud").fire();
        });
        assertEquals(1, servicio.asignaciones.get());
        assertEquals(1, servicio.cargas.get());
        assertEquals(List.of(31L, 32L), servicio.unidadesAsignadas);

        servicio.detalles.put(14L, detalle(fila(14, PrioridadSolicitud.URGENTE, 3, 3), List.of(asignada(31), asignada(32)), List.of()));
        servicio.asignacion.complete(new ResultadoAsignacion(14, 2, 0));
        esperar("recarga tras asignar", () -> servicio.cargas.get() == 2);
        recarga.complete(List.of(fila(14, PrioridadSolicitud.URGENTE, 3, 3)));
        esperar("resultado visible", () -> visible(vista, "lblResultado"));
        assertEquals("SOL-014: 2 unidades asignadas. Solicitud completa.", texto(vista, "lblResultado"));
        esperar("detalle actualizado", () -> texto(vista, "lblSaldoDetalle").equals("Completa"));
        esperar("propuesta vacía", () -> texto(vista, "lblSinPropuestas").equals("La solicitud está completa."));
        assertTrue(deshabilitado(vista, "btnConfirmar"));
    }

    @Test
    void unConflictoExplicaElMotivoYRefrescaLaPropuestaParaConfirmarDeNuevo() {
        DatosSolicitud solicitud = fila(14, PrioridadSolicitud.URGENTE, 3, 1);
        servicio.detalles.put(14L, detalle(solicitud, List.of(), List.of(unidad(31, 0), unidad(32, 2))));
        Map<String, Object> vista = cargarCon(solicitud);
        esperar("propuesta lista", () -> !deshabilitado(vista, "btnConfirmar"));

        CompletableFuture<List<DatosSolicitud>> recarga = servicio.prepararLista();
        servicio.detalles.put(14L, detalle(fila(14, PrioridadSolicitud.URGENTE, 3, 1), List.of(), List.of(unidad(32, 2))));
        servicio.asignacion.completeExceptionally(new ConflictoException(
                "U-031 ya fue asignada a otra solicitud. No se asignó ninguna unidad."));
        enFx(() -> boton(vista, "btnConfirmar").fire());
        esperar("aviso de conflicto", () -> visible(vista, "lblError"));
        assertEquals("U-031 ya fue asignada a otra solicitud. No se asignó ninguna unidad.", texto(vista, "lblError"));
        esperar("recarga tras el conflicto", () -> servicio.cargas.get() == 2);
        recarga.complete(List.of(solicitud));
        esperar("propuesta refrescada", () -> ids(propuestas(vista)).equals(List.of(32L)));
        assertEquals(List.of(32L), seleccionadas(vista));
        assertEquals("Confirmar 1 unidad", texto(vista, "btnConfirmar"));
        assertTrue(visible(vista, "lblError"));
        assertFalse(visible(vista, "lblResultado"));
    }

    @Test
    void siSePierdeLaConexionAlConfirmarExigeReintentarAntesDeOtraConfirmacion() {
        DatosSolicitud solicitud = fila(14, PrioridadSolicitud.URGENTE, 3, 1);
        servicio.detalles.put(14L, detalle(solicitud, List.of(), List.of(unidad(31, 0))));
        Map<String, Object> vista = cargarCon(solicitud, fila(15, PrioridadSolicitud.NORMAL, 1, 0));
        esperar("propuesta lista", () -> !deshabilitado(vista, "btnConfirmar"));

        servicio.asignacion.completeExceptionally(new ServicioException("No hay conexión.", true, null));
        enFx(() -> boton(vista, "btnConfirmar").fire());
        esperar("aviso de desconexión", () -> visible(vista, "boxDesconexion"));
        assertTrue(texto(vista, "lblDesconexion").contains("comprobar si quedó registrada antes de volver a confirmar"));
        assertEquals(0, tabla(vista).getItems().size());
        assertFalse(visible(vista, "boxDetalle"));
        assertTrue(deshabilitado(vista, "btnConfirmar"));

        servicio.listaFija = List.of(fila(15, PrioridadSolicitud.NORMAL, 1, 0), solicitud);
        enFx(() -> boton(vista, "btnReintentar").fire());
        esperar("vuelve a la misma solicitud", () -> visible(vista, "boxDetalle")
                && texto(vista, "lblTituloDetalle").startsWith("SOL-014"));
        assertFalse(visible(vista, "boxDesconexion"));
    }

    @Test
    void unaCaidaAlCargarOfreceReintentar() {
        servicio.errorLista = new ServicioException("No hay conexión con la base de datos. Revise la red e intente de nuevo.",
                true, null);
        Map<String, Object> vista = cargar();
        esperar("aviso", () -> visible(vista, "boxDesconexion"));
        assertEquals("Solicitudes sin cargar.", texto(vista, "lblSinSolicitudes"));
        assertFalse(deshabilitado(vista, "btnReintentar"));

        servicio.errorLista = null;
        servicio.listaFija = List.of(fila(15, PrioridadSolicitud.NORMAL, 1, 0));
        servicio.detalles.put(15L, detalle(fila(15, PrioridadSolicitud.NORMAL, 1, 0), List.of(), List.of()));
        enFx(() -> boton(vista, "btnReintentar").fire());
        esperar("lista recuperada", () -> tabla(vista).getItems().size() == 1);
        assertFalse(visible(vista, "boxDesconexion"));
        esperar("sin propuestas", () -> texto(vista, "lblSinPropuestas")
                .equals("No hay unidades compatibles y elegibles en el inventario."));
        assertEquals("Los candidatos se consultan solo para solicitudes urgentes.", texto(vista, "lblSinCandidatos"));
    }

    @Test
    void consultaCandidatosSoloAnteUnFaltanteUrgente() {
        DatosSolicitud solicitud = fila(14, PrioridadSolicitud.URGENTE, 3, 1);
        servicio.detalles.put(14L, detalle(solicitud, List.of(), List.of(unidad(31, 0))));
        servicio.candidatos = List.of(
                new Candidato(7, "Ricardo Prueba Trece", "8800-0013", GrupoAbo.O, FactorRh.NEGATIVO, "Managua", true,
                        apto()),
                new Candidato(5, "José Luis Prueba Cuatro", null, GrupoAbo.O, FactorRh.NEGATIVO, "León", false, apto()));
        Map<String, Object> vista = cargarCon(solicitud);
        esperar("candidatos habilitados", () -> !deshabilitado(vista, "btnVerCandidatos"));
        assertEquals("Falta 1 unidad que el inventario elegible no cubre. Pulse «Ver candidatos».",
                texto(vista, "lblSinCandidatos"));

        enFx(() -> boton(vista, "btnVerCandidatos").fire());
        esperar("candidatos cargados", () -> candidatos(vista).getItems().size() == 2);
        assertEquals("Teléfono", enFx(() -> candidatos(vista).getColumns().get(1).getText()));
        assertEquals("8800-0013", enFx(() -> candidatos(vista).getColumns().get(1).getCellData(0)));
        assertEquals("Sin teléfono", enFx(() -> candidatos(vista).getColumns().get(1).getCellData(1)));
        assertEquals("Managua (del hospital)", enFx(() -> candidatos(vista).getColumns().get(3).getCellData(0)));
        assertEquals("León", enFx(() -> candidatos(vista).getColumns().get(3).getCellData(1)));
        assertEquals(List.of(14L), servicio.consultasCandidatos);
    }

    @Test
    void cambiarSeleccionDuranteLaConsultaDeCandidatosNoPermiteDuplicarla() {
        var primera = fila(14, PrioridadSolicitud.URGENTE, 2, 0);
        var segunda = fila(15, PrioridadSolicitud.URGENTE, 3, 0);
        var pendiente = new CompletableFuture<List<Candidato>>();
        SolicitudesFalsas conConsultaLenta = new SolicitudesFalsas() {
            @Override
            public List<Candidato> consultarCandidatos(long solicitudId) {
                super.consultarCandidatos(solicitudId);
                return PruebasFx.resultadoDe(pendiente);
            }
        };
        conConsultaLenta.listaFija = List.of(primera, segunda);
        conConsultaLenta.detalles.put(14L, detalle(primera, List.of(), List.of(unidad(31, 0))));
        conConsultaLenta.detalles.put(15L, detalle(segunda, List.of(), List.of(unidad(32, 0))));
        var vista = PruebasFx.cargarVista("solicitudes-view.fxml", new SolicitudesController(conConsultaLenta));
        var boton = boton(vista, "btnVerCandidatos");
        esperar("candidatos habilitados", () -> !deshabilitado(vista, "btnVerCandidatos"));
        try {
            enFx(boton::fire);
            esperar("primera consulta", () -> conConsultaLenta.consultasCandidatos.equals(List.of(14L)));
            enFx(() -> propuestas(vista).getSelectionModel().clearSelection());
            assertTrue(deshabilitado(vista, "btnVerCandidatos"));
            enFx(() -> tabla(vista).getSelectionModel().select(1));
            esperar("detalle de la segunda solicitud", () -> ids(propuestas(vista)).equals(List.of(32L)));
            assertTrue(deshabilitado(vista, "btnVerCandidatos"));
            enFx(boton::fire);
        } finally {
            pendiente.complete(List.of(new Candidato(7, "Donante de prueba", null, GrupoAbo.O, FactorRh.NEGATIVO,
                    "Managua", true, apto())));
        }
        esperar("candidatos de la segunda solicitud habilitados", () -> !deshabilitado(vista, "btnVerCandidatos"));
        assertEquals(List.of(14L), conConsultaLenta.consultasCandidatos);
        assertTrue(enFx(() -> candidatos(vista).getItems().isEmpty()));
        enFx(boton::fire);
        esperar("consulta nueva para la segunda solicitud", () -> conConsultaLenta.consultasCandidatos.equals(List.of(14L, 15L)));
        esperar("termina la segunda consulta", () -> candidatos(vista).getItems().size() == 1);
    }

    @Test
    void nuevaSolicitudMarcaLosErroresYRegistraConLosDatosElegidos() {
        Map<String, Object> vista = cargarCon(fila(15, PrioridadSolicitud.NORMAL, 1, 0));
        esperar("lista cargada", () -> !deshabilitado(vista, "btnNuevaSolicitud"));
        enFx(() -> boton(vista, "btnNuevaSolicitud").fire());
        assertTrue(visible(vista, "boxNuevaSolicitud"));
        assertFalse(visible(vista, "boxDetalle"));
        assertEquals(HOY, enFx(() -> ((DatePicker) vista.get("dpFechaSolicitud")).getValue()));
        assertEquals(PrioridadSolicitud.NORMAL, enFx(() -> combo(vista, "cmbPrioridad").getValue()));

        enFx(() -> boton(vista, "btnGuardarSolicitud").fire());
        for (String error : List.of("lblErrorHospital", "lblErrorComponente", "lblErrorGrupoReceptor", "lblErrorCantidad")) {
            assertTrue(visible(vista, error), error);
        }
        assertFalse(visible(vista, "lblErrorFechaSolicitud"));
        assertEquals(0, servicio.registros.size());

        CompletableFuture<List<DatosSolicitud>> recarga = servicio.prepararLista();
        enFx(() -> {
            combo(vista, "cmbHospital").getSelectionModel().selectFirst();
            combo(vista, "cmbComponente").getSelectionModel().select(Componente.PLAQUETAS);
            combo(vista, "cmbGrupoReceptor").getSelectionModel().select(1);
            ((TextField) vista.get("txtCantidad")).setText(" 2 ");
            combo(vista, "cmbPrioridad").getSelectionModel().select(PrioridadSolicitud.URGENTE);
            ((TextField) vista.get("txtObservaciones")).setText("Cirugía programada");
            boton(vista, "btnGuardarSolicitud").fire();
        });
        esperar("registro enviado", () -> servicio.registros.size() == 1);
        assertEquals(new NuevaSolicitud(3L, Componente.PLAQUETAS, GrupoAbo.O, FactorRh.POSITIVO, 2,
                PrioridadSolicitud.URGENTE, HOY, "Cirugía programada"), servicio.registros.getFirst());
        esperar("recarga tras registrar", () -> servicio.cargas.get() == 2);
        servicio.detalles.put(21L, detalle(fila(21, PrioridadSolicitud.URGENTE, 2, 0), List.of(), List.of()));
        recarga.complete(List.of(fila(15, PrioridadSolicitud.NORMAL, 1, 0), fila(21, PrioridadSolicitud.URGENTE, 2, 0)));
        esperar("nueva seleccionada", () -> visible(vista, "boxDetalle") && texto(vista, "lblTituloDetalle").startsWith("SOL-021"));
        assertFalse(visible(vista, "boxNuevaSolicitud"));
        assertEquals("SOL-021 registrada.", texto(vista, "lblResultado"));
    }

    @Test
    void elDetalleQueLlegaTardeNoReemplazaAlDeOtraSolicitud() {
        CompletableFuture<DetalleSolicitud> lento = new CompletableFuture<>();
        SolicitudesFalsas conDetalleLento = new SolicitudesFalsas() {
            @Override
            public DetalleSolicitud consultarDetalle(long solicitudId) {
                return solicitudId == 14 ? PruebasFx.resultadoDe(lento) : super.consultarDetalle(solicitudId);
            }
        };
        conDetalleLento.listaFija = List.of(fila(14, PrioridadSolicitud.URGENTE, 3, 1), fila(15, PrioridadSolicitud.NORMAL, 1, 0));
        conDetalleLento.detalles.put(15L, detalle(fila(15, PrioridadSolicitud.NORMAL, 1, 0), List.of(), List.of(unidad(50, 1))));
        Map<String, Object> vista = PruebasFx.cargarVista("solicitudes-view.fxml", new SolicitudesController(conDetalleLento));
        esperar("lista cargada", () -> tabla(vista).getItems().size() == 2);
        enFx(() -> tabla(vista).getSelectionModel().select(1));
        esperar("detalle de SOL-015", () -> ids(propuestas(vista)).equals(List.of(50L)));

        assertTrue(visible(vista, "pgrCarga"));
        lento.complete(detalle(fila(14, PrioridadSolicitud.URGENTE, 3, 1), List.of(), List.of(unidad(31, 0))));
        // El indicador se oculta cuando termina la última tarea: para entonces la respuesta tardía ya se procesó.
        esperar("respuesta tardía procesada", () -> !visible(vista, "pgrCarga"));
        assertEquals(List.of(50L), ids(propuestas(vista)));
        assertTrue(texto(vista, "lblTituloDetalle").startsWith("SOL-015"));
        assertEquals(15L, enFx(() -> tabla(vista).getSelectionModel().getSelectedItem().id()));
    }

    private Map<String, Object> cargar() {
        return PruebasFx.cargarVista("solicitudes-view.fxml", new SolicitudesController(servicio));
    }

    private Map<String, Object> cargarCon(DatosSolicitud... filas) {
        servicio.listaFija = List.of(filas);
        for (DatosSolicitud fila : filas) {
            servicio.detalles.putIfAbsent(fila.id(), detalle(fila, List.of(), List.of()));
        }
        Map<String, Object> vista = cargar();
        esperar("lista cargada", () -> tabla(vista).getItems().size() == filas.length);
        return vista;
    }

    private static DatosSolicitud fila(long id, PrioridadSolicitud prioridad, int cantidad, int asignadas) {
        int saldo = cantidad - asignadas;
        EstadoSolicitud estado = saldo == 0 ? EstadoSolicitud.COMPLETA
                : asignadas == 0 ? EstadoSolicitud.PENDIENTE : EstadoSolicitud.PARCIAL;
        return new DatosSolicitud(id, HOY.minusDays(1), "Hospital de demostración A", 10, "Managua",
                Componente.GLOBULOS_ROJOS, GrupoAbo.O, FactorRh.NEGATIVO, cantidad, prioridad, null, asignadas, saldo, estado);
    }

    private static DetalleSolicitud detalle(DatosSolicitud solicitud, List<UnidadAsignada> asignadas, List<Unidad> propuestas) {
        return new DetalleSolicitud(solicitud, asignadas, propuestas);
    }

    private static Unidad unidad(long id, int dias) {
        return new Unidad(new DatosUnidad(id, Componente.GLOBULOS_ROJOS, GrupoAbo.O, FactorRh.NEGATIVO,
                HOY.plusDays(dias), DestinoUnidad.DISPONIBLE, null), dias, null);
    }

    private static UnidadAsignada asignada(long id) {
        return new UnidadAsignada(id, GrupoAbo.O, FactorRh.NEGATIVO, HOY.plusDays(7),
                OffsetDateTime.of(2026, 12, 1, 0, 0, 0, 0, ZoneOffset.UTC));
    }

    private static Aptitud apto() {
        return new Aptitud(Aptitud.Estado.APTO, "cumple los criterios simulados.");
    }

    @SuppressWarnings("unchecked")
    private static TableView<DatosSolicitud> tabla(Map<String, Object> vista) {
        return (TableView<DatosSolicitud>) vista.get("tblSolicitudes");
    }

    @SuppressWarnings("unchecked")
    private static TableView<Unidad> propuestas(Map<String, Object> vista) {
        return (TableView<Unidad>) vista.get("tblPropuestas");
    }

    @SuppressWarnings("unchecked")
    private static TableView<Candidato> candidatos(Map<String, Object> vista) {
        return (TableView<Candidato>) vista.get("tblCandidatos");
    }

    @SuppressWarnings("unchecked")
    private static <T> ComboBox<T> combo(Map<String, Object> vista, String id) {
        return (ComboBox<T>) vista.get(id);
    }

    private static List<Long> ids(TableView<Unidad> tabla) {
        return enFx(() -> tabla.getItems().stream().map(unidad -> unidad.datos().id()).toList());
    }

    private static List<Long> seleccionadas(Map<String, Object> vista) {
        return enFx(() -> propuestas(vista).getSelectionModel().getSelectedItems().stream()
                .map(unidad -> unidad.datos().id()).toList());
    }

    private static String texto(Map<String, Object> vista, String id) {
        return enFx(() -> vista.get(id) instanceof Button boton ? boton.getText() : ((Label) vista.get(id)).getText());
    }

    private static Button boton(Map<String, Object> vista, String id) {
        return (Button) vista.get(id);
    }

    private static boolean deshabilitado(Map<String, Object> vista, String id) {
        return enFx(() -> boton(vista, id).isDisabled());
    }

    // Responde al instante salvo que la prueba prepare una lectura pendiente para controlar el momento.
    private static class SolicitudesFalsas extends SolicitudService {
        private final LinkedBlockingQueue<CompletableFuture<List<DatosSolicitud>>> lecturas = new LinkedBlockingQueue<>();
        private final Map<Long, DetalleSolicitud> detalles = new ConcurrentHashMap<>();
        private final AtomicInteger cargas = new AtomicInteger();
        private final AtomicInteger asignaciones = new AtomicInteger();
        private final CompletableFuture<ResultadoAsignacion> asignacion = new CompletableFuture<>();
        private final List<NuevaSolicitud> registros = new CopyOnWriteArrayList<>();
        private final List<Long> consultasCandidatos = new CopyOnWriteArrayList<>();
        private volatile List<DatosSolicitud> listaFija = List.of();
        private volatile RuntimeException errorLista;
        private volatile List<Candidato> candidatos = List.of();
        private volatile List<Long> unidadesAsignadas;

        CompletableFuture<List<DatosSolicitud>> prepararLista() {
            CompletableFuture<List<DatosSolicitud>> lectura = new CompletableFuture<>();
            lecturas.add(lectura);
            return lectura;
        }

        @Override
        public LocalDate hoy() {
            return HOY;
        }

        @Override
        public List<DatosSolicitud> listar() {
            cargas.incrementAndGet();
            CompletableFuture<List<DatosSolicitud>> pendiente = lecturas.poll();
            if (pendiente != null) {
                return PruebasFx.resultadoDe(pendiente);
            }
            return responder(() -> listaFija);
        }

        private <T> T responder(Supplier<T> respuesta) {
            if (errorLista != null) {
                throw errorLista;
            }
            return respuesta.get();
        }

        @Override
        public List<Hospital> listarHospitalesActivos() {
            Hospital hospital = new Hospital();
            hospital.setId(3L);
            hospital.setNombre("Hospital de demostración A");
            return List.of(hospital);
        }

        @Override
        public DetalleSolicitud consultarDetalle(long solicitudId) {
            return detalles.get(solicitudId);
        }

        @Override
        public ResultadoAsignacion asignar(long solicitudId, Collection<Long> idsUnidades) {
            unidadesAsignadas = List.copyOf(idsUnidades);
            asignaciones.incrementAndGet();
            return PruebasFx.resultadoDe(asignacion);
        }

        @Override
        public long registrar(NuevaSolicitud datos) {
            registros.add(datos);
            return 21;
        }

        @Override
        public List<Candidato> consultarCandidatos(long solicitudId) {
            consultasCandidatos.add(solicitudId);
            return candidatos;
        }
    }
}
