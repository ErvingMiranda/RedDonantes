package ni.edu.uam.reddonantes.controller;

import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import ni.edu.uam.reddonantes.integration.ClienteFeriados;
import ni.edu.uam.reddonantes.integration.ClienteLocalidades;
import ni.edu.uam.reddonantes.integration.Feriado;
import ni.edu.uam.reddonantes.integration.Localidad;
import ni.edu.uam.reddonantes.model.Campania;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.EstadoCampania;
import ni.edu.uam.reddonantes.service.CampaniaService;
import ni.edu.uam.reddonantes.service.ServicioException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;

import static ni.edu.uam.reddonantes.controller.PruebasFx.enFx;
import static ni.edu.uam.reddonantes.controller.PruebasFx.esperar;
import static ni.edu.uam.reddonantes.controller.PruebasFx.visible;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Vista de Campañas con un servicio falso: sin base de datos y con las consultas respondidas en el orden que
// elige cada prueba. Cubre el borrador de la ficha al filtrar y las consultas que terminan desordenadas.
class CampaniasControllerTest {

    private static final Departamento MANAGUA = PruebasFx.departamento(10, "Managua");
    private static final Departamento LEON = PruebasFx.departamento(8, "León");
    private static final String BORRADOR = "Borrador sin guardar";

    private ServicioFalso servicio;
    private Map<String, Object> vista;

    @BeforeAll
    static void arrancarJavaFx() {
        PruebasFx.iniciar();
    }

    @BeforeEach
    void abrirVista() {
        servicio = new ServicioFalso();
        vista = PruebasFx.cargarVista("campanias-view.fxml",
                new CampaniasController(servicio, new SinLocalidades(), new SinFeriados()));
    }

    // ------------------------------------------------------------------ borrador de la ficha

    @Test
    void filtrarConservaElBorradorDeUnaCampaniaQueSigueVisible() {
        cargarCampaniasDeEjemplo();
        editarBorradorDe(1L);

        escribirFiltro("managua");

        assertEquals(1, filas());
        assertEquals(BORRADOR, texto("#txtNombre"));
        assertEquals("Editar campaña", etiqueta("#lblTituloFicha"));
        assertEquals(1L, idSeleccionado());
    }

    @Test
    void unaCampaniaOcultaPorElFiltroConservaSuBorradorYVuelveASeleccionarse() {
        cargarCampaniasDeEjemplo();
        editarBorradorDe(1L);

        escribirFiltro("zzz");
        assertEquals(0, filas());
        assertEquals(BORRADOR, texto("#txtNombre"));
        assertEquals("Editar campaña", etiqueta("#lblTituloFicha"));

        escribirFiltro("");
        assertEquals(2, filas());
        assertEquals(1L, idSeleccionado());
        assertEquals(BORRADOR, texto("#txtNombre"));
    }

    @Test
    void limpiarLosFiltrosNoConvierteLaFichaEnUnaCampaniaNueva() {
        cargarCampaniasDeEjemplo();
        editarBorradorDe(1L);
        enFx(() -> ((ComboBox<String>) nodo("#cmbFiltroEstado")).setValue("Finalizada"));
        assertEquals(1, filas());

        enFx(() -> ((Button) nodo("#btnLimpiarFiltros")).fire());

        assertEquals(2, filas());
        assertEquals("Editar campaña", etiqueta("#lblTituloFicha"));
        assertEquals(BORRADOR, texto("#txtNombre"));
        assertEquals(1L, idSeleccionado());
    }

    @Test
    void unaCampaniaNuevaSigueSiendoNuevaAlFiltrar() {
        cargarCampaniasDeEjemplo();
        seleccionar(1L);
        enFx(() -> {
            ((Button) nodo("#btnNueva")).fire();
            ((TextField) nodo("#txtNombre")).setText("Campaña todavía sin guardar");
        });

        escribirFiltro("león");
        escribirFiltro("");
        enFx(() -> ((Button) nodo("#btnLimpiarFiltros")).fire());

        assertEquals("Nueva campaña", etiqueta("#lblTituloFicha"));
        assertEquals("Campaña todavía sin guardar", texto("#txtNombre"));
        assertNull(idSeleccionado());
    }

    @Test
    void guardarDespuesDeFiltrarActualizaLaMismaCampania() {
        cargarCampaniasDeEjemplo();
        editarBorradorDe(1L);
        escribirFiltro("zzz");

        enFx(() -> ((Button) nodo("#btnGuardar")).fire());
        esperar("que se guarde la campaña", () -> !servicio.guardadas.isEmpty());

        Campania guardada = servicio.guardadas.get(0);
        assertEquals(1L, guardada.getId(), "Debe actualizar la campaña 1, no insertar otra");
        assertEquals(BORRADOR, guardada.getNombre());
        assertEquals(3, guardada.getVersion());
    }

    @Test
    void seleccionarOtraCampaniaMuestraSusDatos() {
        cargarCampaniasDeEjemplo();
        editarBorradorDe(1L);

        seleccionar(2L);

        assertEquals("Jornada en León", texto("#txtNombre"));
        assertEquals("Editar campaña", etiqueta("#lblTituloFicha"));
    }

    // ------------------------------------------------------------------ consultas concurrentes

    @Test
    void unaConsultaAntiguaNoReemplazaLaMasRecienteYElIndicadorEsperaATodas() {
        esperarConsultas(1);
        enFx(() -> ((Button) nodo("#btnReintentar")).fire());
        esperarConsultas(2);

        servicio.consultas.get(1).complete(List.of(campania(2L, "Jornada en León", LEON, EstadoCampania.FINALIZADA)));
        esperar("que se muestre la consulta reciente", () -> filas() == 1);
        assertTrue(visible(vista, "#pgrCarga"), "Queda una consulta pendiente: el indicador debe seguir visible");

        servicio.consultas.get(0).complete(campaniasDeEjemplo());
        esperar("que termine la consulta antigua", () -> !visible(vista, "#pgrCarga"));
        assertEquals(1, filas(), "La respuesta antigua no debe reemplazar a la reciente");
        assertEquals(2L, enFx(() -> ((Campania) tabla().getItems().get(0)).getId()));
    }

    @Test
    void elErrorDeUnaConsultaAntiguaNoContradiceLaActual() {
        esperarConsultas(1);
        enFx(() -> ((Button) nodo("#btnReintentar")).fire());
        esperarConsultas(2);

        servicio.consultas.get(1).complete(campaniasDeEjemplo());
        esperar("que se muestre la consulta reciente", () -> filas() == 2);
        servicio.consultas.get(0).completeExceptionally(sinConexion());
        esperar("que termine la consulta antigua", () -> !visible(vista, "#pgrCarga"));

        assertFalse(visible(vista, "#boxDesconexion"), "El fallo antiguo no debe avisar de una desconexión");
        assertFalse(visible(vista, "#lblError"));
        assertEquals(2, filas());
    }

    @Test
    void seRecuperaDespuesDeUnFallo() {
        esperarConsultas(1);
        servicio.consultas.get(0).completeExceptionally(sinConexion());
        esperar("el aviso de desconexión", () -> visible(vista, "#boxDesconexion"));
        assertFalse(visible(vista, "#pgrCarga"));

        enFx(() -> ((Button) nodo("#btnReintentar")).fire());
        esperarConsultas(2);
        assertFalse(visible(vista, "#boxDesconexion"));
        assertTrue(visible(vista, "#pgrCarga"));

        servicio.consultas.get(1).complete(campaniasDeEjemplo());
        esperar("la lista recuperada", () -> filas() == 2 && !visible(vista, "#pgrCarga"));
        assertFalse(visible(vista, "#boxDesconexion"));
    }

    // ------------------------------------------------------------------ ayudas

    private void cargarCampaniasDeEjemplo() {
        esperarConsultas(1);
        servicio.consultas.get(0).complete(campaniasDeEjemplo());
        esperar("la lista inicial", () -> filas() == 2 && !visible(vista, "#pgrCarga"));
    }

    private void editarBorradorDe(Long id) {
        seleccionar(id);
        enFx(() -> ((TextField) nodo("#txtNombre")).setText(BORRADOR));
    }

    // Como un clic en la fila: cambia la selección y el controlador carga la ficha.
    private void seleccionar(Long id) {
        enFx(() -> tabla().getItems().stream()
                .filter(campania -> campania.getId().equals(id))
                .findFirst()
                .ifPresent(campania -> tabla().getSelectionModel().select(campania)));
    }

    private void escribirFiltro(String texto) {
        enFx(() -> ((TextField) nodo("#txtFiltroCampania")).setText(texto));
    }

    private void esperarConsultas(int cantidad) {
        esperar(cantidad + " consultas", () -> servicio.consultas.size() >= cantidad);
    }

    private int filas() {
        return enFx(() -> tabla().getItems().size());
    }

    private Long idSeleccionado() {
        return enFx(() -> {
            Campania seleccionada = tabla().getSelectionModel().getSelectedItem();
            return seleccionada == null ? null : seleccionada.getId();
        });
    }

    private String texto(String id) {
        return enFx(() -> ((TextField) nodo(id)).getText());
    }

    private String etiqueta(String id) {
        return enFx(() -> ((Label) nodo(id)).getText());
    }

    @SuppressWarnings("unchecked")
    private TableView<Campania> tabla() {
        return (TableView<Campania>) nodo("#tblCampanias");
    }

    private Object nodo(String id) {
        return vista.get(id.substring(1));
    }

    private static List<Campania> campaniasDeEjemplo() {
        return List.of(campania(1L, "Jornada en Managua", MANAGUA, EstadoCampania.PLANIFICADA),
                campania(2L, "Jornada en León", LEON, EstadoCampania.FINALIZADA));
    }

    private static Campania campania(Long id, String nombre, Departamento departamento, EstadoCampania estado) {
        Campania campania = new Campania();
        campania.setId(id);
        campania.setVersion(3);
        campania.setNombre(nombre);
        campania.setLugar("Parque central");
        campania.setDepartamento(departamento);
        campania.setFechaInicio(LocalDate.of(2026, 12, 5));
        campania.setFechaFin(LocalDate.of(2026, 12, 6));
        campania.setMetaUnidades(40);
        campania.setEstado(estado);
        return campania;
    }

    private static ServicioException sinConexion() {
        return new ServicioException("No hay conexión con la base de datos. Revise la red e intente de nuevo.", true, null);
    }

    // Las pruebas de este archivo no usan los servicios REST: responden al momento y sin Internet.
    private static final class SinLocalidades extends ClienteLocalidades {
        @Override
        public List<Localidad> buscar(String texto) {
            return List.of();
        }
    }

    private static final class SinFeriados extends ClienteFeriados {
        @Override
        public List<Feriado> feriadosEntre(LocalDate inicio, LocalDate fin) {
            return List.of();
        }
    }

    // Cada consulta espera la respuesta que le dé la prueba; guardar responde al momento y anota lo recibido.
    private static final class ServicioFalso extends CampaniaService {
        final List<CompletableFuture<List<Campania>>> consultas = new CopyOnWriteArrayList<>();
        final List<Campania> guardadas = new CopyOnWriteArrayList<>();

        @Override
        public List<Departamento> listarDepartamentos() {
            return List.of(MANAGUA, LEON);
        }

        @Override
        public List<Campania> listar() {
            CompletableFuture<List<Campania>> respuesta = new CompletableFuture<>();
            consultas.add(respuesta);
            return PruebasFx.resultadoDe(respuesta);
        }

        @Override
        public Campania guardar(Campania campania) {
            guardadas.add(campania);
            return campania;
        }
    }
}
