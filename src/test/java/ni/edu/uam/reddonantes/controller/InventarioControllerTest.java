package ni.edu.uam.reddonantes.controller;

import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import ni.edu.uam.reddonantes.dao.UnidadSanguineaDAO.DatosUnidad;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.DestinoUnidad;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.service.ConflictoException;
import ni.edu.uam.reddonantes.service.InventarioService;
import ni.edu.uam.reddonantes.service.InventarioService.Caducidad;
import ni.edu.uam.reddonantes.service.InventarioService.Unidad;
import ni.edu.uam.reddonantes.service.ServicioException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static ni.edu.uam.reddonantes.controller.PruebasFx.enFx;
import static ni.edu.uam.reddonantes.controller.PruebasFx.esperar;
import static ni.edu.uam.reddonantes.controller.PruebasFx.visible;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventarioControllerTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 1);
    private final InventarioFalso servicio = new InventarioFalso();

    @BeforeAll
    static void iniciarJavaFx() {
        PruebasFx.iniciar();
    }

    @Test
    void cargaElFxmlIndividualYMuestraInventarioVacio() {
        CompletableFuture<List<Unidad>> carga = servicio.prepararCarga();
        Map<String, Object> vista = cargar();
        assertTrue(visible(vista, "pgrCarga"));
        assertEquals("Cargando unidades…", texto(vista, "lblSinUnidades"));

        carga.complete(List.of());
        esperar("inventario vacío", () -> visible(vista, "lblExistencias"));
        assertEquals(List.of(), ids(vista));
        assertEquals("No hay unidades para mostrar.", texto(vista, "lblSinUnidades"));
        assertEquals("Disponibles por destino: 0 · Elegibles: 0", texto(vista, "lblExistencias"));
        assertFalse(visible(vista, "boxDesconexion"));
        assertFalse(visible(vista, "pgrCarga"));
        assertTrue(deshabilitado(vista, "btnDescartar"));
        assertFalse(deshabilitado(vista, "btnInformePdf"), "El informe consulta la base por su cuenta");
    }

    @Test
    void filtraPorCadaCampoCombinaLosCuatroYConservaElOrdenDeTabla() {
        Map<String, Object> vista = cargarConUnidades();
        assertEquals(List.of(2L, 3L, 4L, 10L, 1001L), ids(vista));

        elegir(vista, "cmbFiltroComponente", "Plasma");
        assertEquals(List.of(2L, 3L, 10L, 1001L), ids(vista));
        limpiar(vista);
        elegir(vista, "cmbFiltroGrupo", "O−");
        assertEquals(List.of(2L, 3L, 4L, 1001L), ids(vista));
        limpiar(vista);
        elegir(vista, "cmbFiltroDestino", "Disponible");
        assertEquals(List.of(2L, 4L, 10L, 1001L), ids(vista));
        limpiar(vista);
        elegir(vista, "cmbFiltroCaducidad", "Por vencer");
        assertEquals(List.of(2L, 3L, 4L, 10L), ids(vista));

        elegir(vista, "cmbFiltroComponente", "Plasma");
        elegir(vista, "cmbFiltroGrupo", "O−");
        elegir(vista, "cmbFiltroDestino", "Disponible");
        assertEquals(List.of(2L), ids(vista));
        assertEquals("Disponibles por destino: 1 · Elegibles: 1", texto(vista, "lblExistencias"));
        limpiar(vista);

        enFx(() -> ordenarDescendente(vista));
        assertEquals(List.of(1001L, 10L, 4L, 3L, 2L), ids(vista));
        assertEquals("Disponibles por destino: 4 · Elegibles: 3", texto(vista, "lblExistencias"));
    }

    @Test
    void soloPermiteDescartarDisponiblesYExplicaLaValidacionDelMotivo() {
        Map<String, Object> vista = cargarConUnidades();
        assertTrue(deshabilitado(vista, "btnDescartar"));
        seleccionar(vista, 3);
        assertTrue(deshabilitado(vista, "btnDescartar"));
        seleccionar(vista, 1001);
        assertFalse(deshabilitado(vista, "btnDescartar"));
        assertTrue(texto(vista, "lblUnidadSeleccionada").contains("Vencida (-1)"));
        seleccionar(vista, 2);
        assertTrue(texto(vista, "lblUnidadSeleccionada").contains("Vence hoy"));

        descartar(vista, "   ");
        assertTrue(visible(vista, "lblErrorMotivo"));
        assertEquals("Escriba el motivo del descarte.", texto(vista, "lblErrorMotivo"));
        descartar(vista, "x".repeat(201));
        assertTrue(visible(vista, "lblErrorMotivo"));
        assertTrue(texto(vista, "lblErrorMotivo").contains("200 caracteres"));
        assertEquals(0, servicio.descartes.get());
    }

    @Test
    void bloqueaElSegundoClicYLaRecargaHastaConfirmarElDescarte() {
        Map<String, Object> vista = cargarConUnidades();
        seleccionar(vista, 2);
        CompletableFuture<List<Unidad>> recarga = servicio.prepararCarga();
        descartar(vista, "Bolsa dañada");
        esperar("escritura iniciada", () -> servicio.descartes.get() == 1);
        assertTrue(deshabilitado(vista, "btnDescartar"));
        assertTrue(deshabilitado(vista, "btnReintentar"));
        enFx(() -> {
            boton(vista, "btnDescartar").fire();
            boton(vista, "btnReintentar").fire();
        });
        assertEquals(1, servicio.cargas.get());
        assertEquals(2, servicio.idDescartado.get());

        servicio.escritura.complete(null);
        esperar("recarga posterior a escritura", () -> servicio.cargas.get() == 2);
        assertTrue(visible(vista, "pgrCarga"));
        assertTrue(deshabilitado(vista, "btnDescartar"));
        recarga.complete(List.of(fila(2, Componente.PLASMA, GrupoAbo.O, DestinoUnidad.DESCARTADA, 0)));
        esperar("destino actualizado", () -> texto(vista, "lblUnidadSeleccionada").contains("Motivo: Bolsa dañada"));
        assertTrue(deshabilitado(vista, "btnDescartar"));
        assertTrue(visible(vista, "lblResultado"));
        assertEquals("U-002 descartada.", texto(vista, "lblResultado"));
        assertEquals(1, servicio.descartes.get());
    }

    @Test
    void muestraConflictoYActualizaLaUnidadAAsignadaSinMostrarExito() {
        Map<String, Object> vista = cargarConUnidades();
        seleccionar(vista, 2);
        servicio.prepararCarga().complete(List.of(fila(2, Componente.PLASMA, GrupoAbo.O, DestinoUnidad.ASIGNADA, 0)));
        descartar(vista, "Motivo");
        servicio.escritura.completeExceptionally(new ConflictoException("La unidad ya está asignada."));

        esperar("unidad asignada tras el conflicto", () -> texto(vista, "lblUnidadSeleccionada").contains("asignada"));
        assertTrue(visible(vista, "lblError"));
        assertEquals("La unidad ya está asignada.", texto(vista, "lblError"));
        assertTrue(deshabilitado(vista, "btnDescartar"));
        assertFalse(visible(vista, "lblResultado"));
    }

    @Test
    void reintentaUnaLecturaFallidaSinMostrarMuestras() {
        servicio.prepararCarga().completeExceptionally(new ServicioException("Sin conexión de prueba", true, null));
        Map<String, Object> vista = cargar();
        esperar("aviso de conexión", () -> visible(vista, "boxDesconexion"));
        assertEquals(List.of(), ids(vista));
        assertFalse(visible(vista, "lblExistencias"));
        assertEquals("Inventario sin cargar.", texto(vista, "lblSinUnidades"));

        CompletableFuture<List<Unidad>> recarga = servicio.prepararCarga();
        enFx(() -> boton(vista, "btnReintentar").fire());
        assertTrue(visible(vista, "pgrCarga"));
        recarga.complete(List.of(fila(2, Componente.PLASMA, GrupoAbo.O, DestinoUnidad.DISPONIBLE, 0)));
        esperar("conexión recuperada", () -> ids(vista).equals(List.of(2L)));
        assertFalse(visible(vista, "boxDesconexion"));
        assertFalse(visible(vista, "pgrCarga"));
    }

    @Test
    void unCorteDuranteElDescartePideConsultarElDestinoAntesDeVolverAOperar() {
        Map<String, Object> vista = cargarConUnidades();
        seleccionar(vista, 2);
        descartar(vista, "Mi motivo sin confirmar");
        servicio.escritura.completeExceptionally(new ServicioException("Conexión perdida", true, null));

        esperar("se perdió la conexión al descartar", () -> visible(vista, "boxDesconexion"));
        assertTrue(texto(vista, "lblError").contains("comprobar su destino"));
        assertEquals(List.of(), ids(vista));
        assertEquals("Mi motivo sin confirmar", motivo(vista));
        assertTrue(deshabilitado(vista, "btnDescartar"));
        assertFalse(visible(vista, "lblResultado"));

        servicio.prepararCarga().complete(List.of(fila(2, Componente.PLASMA, GrupoAbo.O, DestinoUnidad.DESCARTADA, 0)));
        reintentar(vista);
        esperar("destino persistido después de reconectar",
                () -> texto(vista, "lblUnidadSeleccionada").contains("está descartada. Motivo: Bolsa dañada"));
        assertEquals("", motivo(vista));
        assertTrue(deshabilitado(vista, "btnDescartar"));
        assertEquals(1, servicio.descartes.get());
        assertFalse(visible(vista, "lblResultado"));
    }

    @Test
    void recuperaElMotivoSiLaBaseConfirmaQueSigueDisponible() {
        Map<String, Object> vista = cargarConUnidades();
        seleccionar(vista, 2);
        descartar(vista, "  Bolsa rota  ");
        servicio.escritura.completeExceptionally(new ServicioException("Conexión perdida", true, null));
        esperar("descarte incierto", () -> visible(vista, "boxDesconexion"));

        CompletableFuture<List<Unidad>> recarga = servicio.prepararCarga();
        reintentar(vista);
        esperar("consulta de recuperación iniciada", () -> servicio.cargas.get() == 2);
        assertEquals("  Bolsa rota  ", motivo(vista));
        assertTrue(deshabilitado(vista, "btnDescartar"));
        recarga.complete(List.of(fila(2, Componente.PLASMA, GrupoAbo.O, DestinoUnidad.DISPONIBLE, 0)));

        esperar("disponibilidad confirmada", () -> !deshabilitado(vista, "btnDescartar"));
        assertTrue(texto(vista, "lblUnidadSeleccionada").startsWith("U-002"));
        assertEquals("  Bolsa rota  ", motivo(vista));
        assertEquals(1, servicio.descartes.get());
    }

    @Test
    void conservaElBorradorSiFallaLaRecargaYPierdeElMotivoAlElegirOtraUnidad() {
        Map<String, Object> vista = cargarConUnidades();
        seleccionar(vista, 2);
        escribirMotivo(vista, "Revisar empaque");
        servicio.prepararCarga().completeExceptionally(new ServicioException("Conexión perdida", true, null));
        reintentar(vista);
        esperar("recarga fallida", () -> visible(vista, "boxDesconexion"));
        assertEquals("Revisar empaque", motivo(vista));
        assertEquals(List.of(), ids(vista));
        assertTrue(deshabilitado(vista, "btnDescartar"));

        elegir(vista, "cmbFiltroComponente", "Plaquetas");
        servicio.prepararCarga().complete(List.of(
                fila(2, Componente.PLASMA, GrupoAbo.O, DestinoUnidad.DISPONIBLE, 0),
                fila(4, Componente.PLAQUETAS, GrupoAbo.O, DestinoUnidad.DISPONIBLE, 1)));
        reintentar(vista);
        esperar("unidad disponible aunque la fila esté filtrada",
                () -> texto(vista, "lblUnidadSeleccionada").contains("sigue disponible"));
        assertEquals(List.of(4L), ids(vista));
        assertTrue(deshabilitado(vista, "btnDescartar"));
        assertEquals("Revisar empaque", motivo(vista));

        limpiar(vista);
        seleccionar(vista, 2);
        assertFalse(deshabilitado(vista, "btnDescartar"));
        assertEquals("Revisar empaque", motivo(vista));

        seleccionar(vista, 4);
        assertEquals("", motivo(vista));
        seleccionar(vista, 2);
        assertEquals("", motivo(vista));
        assertEquals(0, servicio.descartes.get());
    }

    @Test
    void unaRecargaAtrasadaNoHabilitaLaFilaAnteriorSiAhoraEstaAsignadaYOculta() {
        Map<String, Object> vista = cargarConUnidades();
        elegir(vista, "cmbFiltroDestino", "Disponible");
        seleccionar(vista, 2);
        descartar(vista, "Bolsa dañada");
        servicio.escritura.completeExceptionally(new ServicioException("Conexión perdida", true, null));
        esperar("descarte incierto", () -> visible(vista, "boxDesconexion"));

        CompletableFuture<List<Unidad>> recarga = servicio.prepararCarga();
        reintentar(vista);
        esperar("consulta de recuperación pendiente", () -> servicio.cargas.get() == 2);
        enFx(() -> {
            var escena = tabla(vista).getScene();
            var raiz = escena.getRoot();
            escena.setRoot(new StackPane());
            escena.setRoot(raiz);
            boton(vista, "btnReintentar").fire();
            boton(vista, "btnDescartar").fire();
        });
        assertEquals(List.of(), ids(vista));
        assertTrue(deshabilitado(vista, "btnDescartar"));
        assertEquals(2, servicio.cargas.get());
        assertEquals(1, servicio.descartes.get());

        recarga.complete(List.of(fila(2, Componente.PLASMA, GrupoAbo.O, DestinoUnidad.ASIGNADA, 0)));
        esperar("destino asignado aunque la fila esté filtrada",
                () -> texto(vista, "lblUnidadSeleccionada").contains("está asignada"));
        assertEquals(List.of(), ids(vista));
        assertEquals("", motivo(vista));
        assertTrue(deshabilitado(vista, "btnDescartar"));
        assertEquals(2, servicio.cargas.get());
        assertEquals(1, servicio.descartes.get());
    }

    private Map<String, Object> cargar() {
        return PruebasFx.cargarVista("inventario-view.fxml", new InventarioController(servicio));
    }

    private Map<String, Object> cargarConUnidades() {
        servicio.prepararCarga().complete(List.of(
                fila(2, Componente.PLASMA, GrupoAbo.O, DestinoUnidad.DISPONIBLE, 0),
                fila(3, Componente.PLASMA, GrupoAbo.O, DestinoUnidad.ASIGNADA, 1),
                fila(4, Componente.PLAQUETAS, GrupoAbo.O, DestinoUnidad.DISPONIBLE, 1),
                fila(10, Componente.PLASMA, GrupoAbo.A, DestinoUnidad.DISPONIBLE, 1),
                fila(1001, Componente.PLASMA, GrupoAbo.O, DestinoUnidad.DISPONIBLE, -1)));
        Map<String, Object> vista = cargar();
        esperar("lista cargada", () -> visible(vista, "lblExistencias"));
        return vista;
    }

    private static Unidad fila(long id, Componente componente, GrupoAbo abo, DestinoUnidad destino, long dias) {
        DatosUnidad datos = new DatosUnidad(id, componente, abo, FactorRh.NEGATIVO, HOY.plusDays(dias), destino,
                destino == DestinoUnidad.DESCARTADA ? "Bolsa dañada" : null);
        return new Unidad(datos, dias, dias < 0 ? Caducidad.VENCIDA : Caducidad.POR_VENCER);
    }

    @SuppressWarnings("unchecked")
    private static TableView<Unidad> tabla(Map<String, Object> vista) {
        return (TableView<Unidad>) vista.get("tblUnidades");
    }

    private static List<Long> ids(Map<String, Object> vista) {
        return enFx(() -> tabla(vista).getItems().stream().map(fila -> fila.datos().id()).toList());
    }

    private static void seleccionar(Map<String, Object> vista, long id) {
        enFx(() -> tabla(vista).getItems().stream().filter(fila -> fila.datos().id() == id)
                .findFirst().ifPresent(tabla(vista).getSelectionModel()::select));
    }

    @SuppressWarnings("unchecked")
    private static void elegir(Map<String, Object> vista, String id, String opcion) {
        enFx(() -> ((ComboBox<String>) vista.get(id)).getSelectionModel().select(opcion));
    }

    private static void ordenarDescendente(Map<String, Object> vista) {
        TableColumn<Unidad, ?> columna = tabla(vista).getColumns().getFirst();
        columna.setSortType(TableColumn.SortType.DESCENDING);
        tabla(vista).getSortOrder().setAll(List.of(columna));
    }

    private static void limpiar(Map<String, Object> vista) {
        enFx(() -> boton(vista, "btnLimpiarFiltros").fire());
    }

    private static void descartar(Map<String, Object> vista, String motivo) {
        enFx(() -> {
            escribirMotivo(vista, motivo);
            boton(vista, "btnDescartar").fire();
        });
    }

    private static void escribirMotivo(Map<String, Object> vista, String motivo) {
        enFx(() -> ((TextField) vista.get("txtMotivo")).setText(motivo));
    }

    private static String motivo(Map<String, Object> vista) {
        return enFx(() -> ((TextField) vista.get("txtMotivo")).getText());
    }

    private static void reintentar(Map<String, Object> vista) {
        enFx(() -> boton(vista, "btnReintentar").fire());
    }

    private static String texto(Map<String, Object> vista, String id) {
        return enFx(() -> ((Label) vista.get(id)).getText());
    }

    private static Button boton(Map<String, Object> vista, String id) {
        return (Button) vista.get(id);
    }

    private static boolean deshabilitado(Map<String, Object> vista, String id) {
        return enFx(() -> boton(vista, id).isDisabled());
    }

    private static class InventarioFalso extends InventarioService {
        private final LinkedBlockingQueue<CompletableFuture<List<Unidad>>> lecturas = new LinkedBlockingQueue<>();
        private final AtomicInteger cargas = new AtomicInteger();
        private final AtomicInteger descartes = new AtomicInteger();
        private final AtomicLong idDescartado = new AtomicLong();
        private final CompletableFuture<Void> escritura = new CompletableFuture<>();

        CompletableFuture<List<Unidad>> prepararCarga() {
            CompletableFuture<List<Unidad>> carga = new CompletableFuture<>();
            lecturas.add(carga);
            return carga;
        }

        @Override
        public List<Unidad> listar() {
            cargas.incrementAndGet();
            return PruebasFx.resultadoDe(lecturas.remove());
        }

        @Override
        public void descartar(long id, String motivo) {
            idDescartado.set(id);
            descartes.incrementAndGet();
            PruebasFx.resultadoDe(escritura);
        }
    }
}
