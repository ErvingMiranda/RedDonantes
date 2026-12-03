package ni.edu.uam.reddonantes.controller;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import ni.edu.uam.reddonantes.dao.InicioDAO.DatosInicio;
import ni.edu.uam.reddonantes.dao.InicioDAO.Existencia;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.service.InicioService;
import ni.edu.uam.reddonantes.service.ServicioException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import static ni.edu.uam.reddonantes.controller.PruebasFx.cargarVista;
import static ni.edu.uam.reddonantes.controller.PruebasFx.enFx;
import static ni.edu.uam.reddonantes.controller.PruebasFx.esperar;
import static ni.edu.uam.reddonantes.controller.PruebasFx.visible;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InicioControllerTest {

    @BeforeAll
    static void iniciarJavaFx() {
        PruebasFx.iniciar();
    }

    @Test
    void invalidaUnaRespuestaEnVueloYRecuperaLosTotalesAlReintentar() {
        List<CompletableFuture<DatosInicio>> lecturas = new CopyOnWriteArrayList<>();
        InicioService servicio = new InicioService() {
            @Override
            public DatosInicio consultar(LocalDate hoy) {
                var respuesta = new CompletableFuture<DatosInicio>();
                lecturas.add(respuesta);
                return PruebasFx.resultadoDe(respuesta);
            }
        };
        var lateral = new AtomicReference<DatosInicio>();
        var reloj = Clock.fixed(Instant.parse("2026-12-02T18:00:00Z"), ZoneId.of("America/Managua"));
        var controlador = new InicioController(servicio, reloj, lateral::set);
        var vista = cargarVista("inicio-view.fxml", controlador);
        Button actualizar = (Button) vista.get("btnActualizar");
        esperar("primera lectura", () -> lecturas.size() == 1);
        assertTrue(visible(vista, "pgrCarga"));
        assertEquals("—", texto(vista, "lblDonantesActivos"));

        enFx(() -> {
            actualizar.fire();
            controlador.datosModificados();
            controlador.datosModificados();
        });
        assertEquals(1, lecturas.size());
        lecturas.getFirst().complete(resumen(42));
        esperar("lectura posterior al cambio", () -> lecturas.size() == 2);
        assertNull(lateral.get());
        assertEquals("—", texto(vista, "lblDonantesActivos"));

        lecturas.getLast().completeExceptionally(new ServicioException("Sin conexión", true, null));
        esperar("desconexión", () -> visible(vista, "boxDesconexion"));
        assertFalse(visible(vista, "pgrCarga"));
        assertEquals("—", texto(vista, "lblSolicitudesUrgentes"));
        assertNull(lateral.get());

        enFx(actualizar::fire);
        esperar("reintento", () -> lecturas.size() == 3);
        lecturas.getLast().complete(resumen(0));
        esperar("resumen vacío", () -> lateral.get() != null);

        assertEquals("0", texto(vista, "lblDonantesActivos"));
        assertEquals("0", texto(vista, "lblSolicitudesUrgentes"));
        assertEquals("0", texto(vista, "lblGrupoOMenos"));
        assertTrue(enFx(() -> ((TableView<?>) vista.get("tblProximasVencer")).getItems().isEmpty()));
        assertFalse(visible(vista, "boxDesconexion"));
        assertTrue(agotado(vista, "lblGrupoOMenos"));

        enFx(() -> {
            controlador.actualizarSiCorresponde();
            controlador.actualizarSiCorresponde();
            assertFalse(actualizar.isDisable());
        });
        assertEquals(3, lecturas.size());
    }

    @Test
    void muestraElAvisoDeBaseOcupadaYPermiteActualizar() {
        var lecturas = new CopyOnWriteArrayList<CompletableFuture<DatosInicio>>();
        var servicio = new InicioService() {
            @Override
            public DatosInicio consultar(LocalDate hoy) {
                var respuesta = new CompletableFuture<DatosInicio>();
                lecturas.add(respuesta);
                return PruebasFx.resultadoDe(respuesta);
            }
        };
        var vista = cargarVista("inicio-view.fxml", new InicioController(servicio,
                Clock.system(ZoneId.of("America/Managua")), datos -> { }));
        var actualizar = (Button) vista.get("btnActualizar");
        esperar("primera lectura", () -> lecturas.size() == 1);
        String aviso = "La base de datos está ocupada. Espere unos segundos e intente de nuevo.";
        lecturas.getFirst().completeExceptionally(new ServicioException(aviso));
        esperar("mensaje de base ocupada", () -> visible(vista, "lblError"));
        assertEquals(aviso, texto(vista, "lblError"));
        assertFalse(visible(vista, "boxDesconexion"));
        assertFalse(enFx(actualizar::isDisabled));

        enFx(actualizar::fire);
        esperar("segunda lectura", () -> lecturas.size() == 2);
        lecturas.getLast().complete(resumen(0));
        esperar("resumen recuperado", () -> texto(vista, "lblDonantesActivos").equals("0"));
        assertFalse(visible(vista, "lblError"));
    }

    @Test
    void laCuadriculaMuestraSoloGlobulosRojosElegiblesYResaltaLosGruposAgotados() {
        var datos = new DatosInicio(5, List.of(
                new Existencia(GrupoAbo.O, FactorRh.NEGATIVO, 6, 4, 3, 1),
                new Existencia(GrupoAbo.A, FactorRh.POSITIVO, 2, 0, 0, 0)), 0, 0, List.of(), List.of());
        InicioService servicio = new InicioService() {
            @Override
            public DatosInicio consultar(LocalDate hoy) {
                return datos;
            }
        };
        var lateral = new AtomicReference<DatosInicio>();
        var reloj = Clock.fixed(Instant.parse("2026-12-02T18:00:00Z"), ZoneId.of("America/Managua"));
        var vista = cargarVista("inicio-view.fxml", new InicioController(servicio, reloj, lateral::set));
        esperar("resumen", () -> lateral.get() != null);

        assertEquals("4", texto(vista, "lblUnidadesElegibles"));
        assertEquals("Vencidas sin descartar: 4", texto(vista, "lblVencidasSinDescartar"));
        assertEquals("3", texto(vista, "lblGrupoOMenos"));
        assertFalse(agotado(vista, "lblGrupoOMenos"));
        assertEquals("0", texto(vista, "lblGrupoAMas"));
        assertTrue(agotado(vista, "lblGrupoAMas"));
        assertTrue(agotado(vista, "lblGrupoABMas"));
    }

    private static boolean agotado(Map<String, Object> vista, String id) {
        return enFx(() -> ((Label) vista.get(id)).getParent().getStyleClass().contains("grupo-agotado"));
    }

    private static DatosInicio resumen(long donantes) {
        return new DatosInicio(donantes, List.of(), 0, 0, List.of(), List.of());
    }

    private static String texto(Map<String, Object> vista, String id) {
        return enFx(() -> ((Label) vista.get(id)).getText());
    }
}
