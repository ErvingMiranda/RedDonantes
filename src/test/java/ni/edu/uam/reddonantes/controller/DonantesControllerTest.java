package ni.edu.uam.reddonantes.controller;

import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import ni.edu.uam.reddonantes.dao.FiltroDonantes;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.service.Aptitud;
import ni.edu.uam.reddonantes.service.DonanteService;
import ni.edu.uam.reddonantes.service.FichaDonante;
import ni.edu.uam.reddonantes.service.ServicioException;
import ni.edu.uam.reddonantes.ui.FormatoFecha;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static ni.edu.uam.reddonantes.controller.PruebasFx.cargarVista;
import static ni.edu.uam.reddonantes.controller.PruebasFx.departamento;
import static ni.edu.uam.reddonantes.controller.PruebasFx.enFx;
import static ni.edu.uam.reddonantes.controller.PruebasFx.esperar;
import static ni.edu.uam.reddonantes.controller.PruebasFx.resultadoDe;
import static ni.edu.uam.reddonantes.controller.PruebasFx.visible;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DonantesControllerTest {
    @BeforeAll
    static void arrancarJavaFx() {
        PruebasFx.iniciar();
    }

    @Test
    void losFallosAntiguosNoBorranElBorradorNiAnuncianUnaDesconexion() {
        var pendiente = new CompletableFuture<FichaDonante>();
        var listas = new CopyOnWriteArrayList<CompletableFuture<List<Donante>>>();
        Departamento departamento = departamento(10, "Managua");
        DonanteService servicio = new DonanteService() {
            @Override
            public List<Departamento> listarDepartamentos() {
                return List.of(departamento);
            }

            @Override
            public List<Donante> filtrar(FiltroDonantes filtro) {
                var respuesta = new CompletableFuture<List<Donante>>();
                listas.add(respuesta);
                return resultadoDe(respuesta);
            }

            @Override
            public FichaDonante consultarFicha(Long id) {
                return resultadoDe(pendiente);
            }

            // Desde E la tabla pide la aptitud de todas las filas en un lote; aquí no se consulta la base.
            @Override
            public Map<Long, Aptitud> evaluarAptitudes(List<Donante> donantes, LocalDate fecha) {
                Map<Long, Aptitud> aptitudes = new HashMap<>();
                for (Donante donante : donantes) {
                    aptitudes.put(donante.getId(), new Aptitud(Aptitud.Estado.PENDIENTE, ""));
                }
                return aptitudes;
            }
        };
        var vista = cargarVista("donantes-view.fxml", new DonantesController(servicio));
        var tabla = (TableView<?>) vista.get("tblDonantes");
        var nombres = (TextField) vista.get("txtNombres");
        esperar("carga inicial", () -> listas.size() == 1);
        enFx(() -> ((TextField) vista.get("txtFiltroNombre")).setText("Ejemplo"));
        listas.getFirst().completeExceptionally(new ServicioException("Desconexión anterior", true, null));
        esperar("segunda consulta", () -> listas.size() == 2);
        Donante donante = new Donante() {
            @Override
            public Long getId() {
                return 1L;
            }
        };
        donante.setNombres("Ejemplo");
        donante.setApellidos("Prueba");
        donante.setDepartamento(departamento);
        donante.setGrupoAbo(GrupoAbo.O);
        donante.setFactorRh(FactorRh.POSITIVO);
        listas.get(1).complete(List.of(donante));
        esperar("una fila", () -> tabla.getItems().size() == 1);
        enFx(() -> {
            tabla.getSelectionModel().select(0);
            ((Button) vista.get("btnNuevo")).fire();
            nombres.setText("Borrador");
        });
        ServicioException desconexion = new ServicioException("Desconexión anterior", true, null);
        pendiente.completeExceptionally(desconexion);
        esperar("fin de las consultas", () -> !visible(vista, "pgrCarga"));
        assertFalse(visible(vista, "boxDesconexion"));
        assertEquals("Borrador", enFx(() -> nombres.getText()));
        assertTrue(enFx(() -> tabla.getSelectionModel().isEmpty()));
    }

    @Test
    void unaFechaImposibleSeAvisaComoNoValidaYNuevoLaBorra() {
        DonanteService servicio = new DonanteService() {
            @Override
            public List<Departamento> listarDepartamentos() {
                return List.of(departamento(10, "Managua"));
            }

            @Override
            public List<Donante> filtrar(FiltroDonantes filtro) {
                return List.of();
            }

            @Override
            public Map<Long, Aptitud> evaluarAptitudes(List<Donante> donantes, LocalDate fecha) {
                return Map.of();
            }
        };
        var vista = cargarVista("donantes-view.fxml", new DonantesController(servicio));
        var nacimiento = (DatePicker) vista.get("dpFechaNacimiento");
        enFx(() -> {
            nacimiento.getEditor().setText("31/02/1990");
            nacimiento.commitValue();
            ((Button) vista.get("btnGuardar")).fire();
        });
        assertNull(enFx(nacimiento::getValue));
        assertEquals("31/02/1990", enFx(() -> nacimiento.getEditor().getText()));
        assertEquals(FormatoFecha.MENSAJE_INVALIDA, enFx(() -> ((Label) vista.get("lblErrorFechaNacimiento")).getText()));

        enFx(() -> ((Button) vista.get("btnNuevo")).fire());
        assertEquals("", enFx(() -> nacimiento.getEditor().getText()));
    }

    // Caso de la revisión de la PR #16: el fin de impedimento ya tenía fecha y se escribe una imposible.
    @Test
    void unaFechaImposibleSobreElFinDeImpedimentoNoSePierdeNiSePideOtraVez() {
        DonanteService servicio = new DonanteService() {
            @Override
            public List<Departamento> listarDepartamentos() {
                return List.of(departamento(10, "Managua"));
            }

            @Override
            public List<Donante> filtrar(FiltroDonantes filtro) {
                return List.of();
            }

            @Override
            public Map<Long, Aptitud> evaluarAptitudes(List<Donante> donantes, LocalDate fecha) {
                return Map.of();
            }
        };
        var vista = cargarVista("donantes-view.fxml", new DonantesController(servicio));
        var finImpedimento = (DatePicker) vista.get("dpFinImpedimento");
        enFx(() -> {
            ((TextField) vista.get("txtMotivoImpedimento")).setText("Tatuaje reciente");
            FormatoFecha.mostrar(finImpedimento, LocalDate.of(2027, 1, 17));
            finImpedimento.getEditor().setText("31/02/2027");
            finImpedimento.commitValue();
        });
        enFx(() -> ((Button) vista.get("btnGuardar")).fire());
        assertNull(enFx(finImpedimento::getValue));
        assertEquals("31/02/2027", enFx(() -> finImpedimento.getEditor().getText()));
        assertEquals(FormatoFecha.MENSAJE_INVALIDA, enFx(() -> ((Label) vista.get("lblErrorFinImpedimento")).getText()));
    }

    // Antes, cada fila seleccionada pedía su resumen aunque la anterior siguiera en curso, y las consultas
    // acumuladas ocupaban todas las conexiones del pool.
    @Test
    void alRecorrerLaTablaRapidoSoloHayUnResumenEnCurso() {
        Departamento departamento = departamento(10, "Managua");
        List<Donante> donantes = new ArrayList<>();
        for (long id = 1; id <= 5; id++) {
            donantes.add(donante(id, departamento));
        }
        Map<Long, CompletableFuture<FichaDonante>> respuestas = new ConcurrentHashMap<>();
        List<Long> pedidos = new CopyOnWriteArrayList<>();
        AtomicInteger enCurso = new AtomicInteger();
        AtomicInteger maximo = new AtomicInteger();
        DonanteService servicio = new DonanteService() {
            @Override
            public List<Departamento> listarDepartamentos() {
                return List.of(departamento);
            }

            @Override
            public List<Donante> filtrar(FiltroDonantes filtro) {
                return donantes;
            }

            @Override
            public Map<Long, Aptitud> evaluarAptitudes(List<Donante> lista, LocalDate fecha) {
                Map<Long, Aptitud> aptitudes = new HashMap<>();
                lista.forEach(d -> aptitudes.put(d.getId(), new Aptitud(Aptitud.Estado.PENDIENTE, "")));
                return aptitudes;
            }

            @Override
            public FichaDonante consultarFicha(Long id) {
                CompletableFuture<FichaDonante> respuesta = respuestas.computeIfAbsent(id, clave -> new CompletableFuture<>());
                maximo.accumulateAndGet(enCurso.incrementAndGet(), Math::max);
                pedidos.add(id);
                try {
                    return resultadoDe(respuesta);
                } finally {
                    enCurso.decrementAndGet();
                }
            }
        };
        var vista = cargarVista("donantes-view.fxml", new DonantesController(servicio));
        var tabla = (TableView<?>) vista.get("tblDonantes");
        esperar("cinco filas", () -> tabla.getItems().size() == 5);
        for (int fila = 0; fila < 5; fila++) {
            int seleccionada = fila;
            enFx(() -> tabla.getSelectionModel().select(seleccionada));
        }
        esperar("resumen de la primera fila", () -> pedidos.contains(1L));
        responder(respuestas, donantes.get(0), "Primera");
        esperar("resumen de la última fila", () -> pedidos.contains(5L));
        for (Donante donante : donantes.subList(1, 5)) {
            responder(respuestas, donante, donante.getId() == 5L ? "Última" : "Intermedia");
        }
        esperar("resumen mostrado", () -> enFx(() -> ((Label) vista.get("lblAptitud")).getText()).equals("Aptitud: Última"));

        // Las filas intermedias se saltan: cuando termina el primer resumen, solo queda pendiente el de la última.
        assertEquals(List.of(1L, 5L), pedidos);
        assertEquals(1, maximo.get());
    }

    private static void responder(Map<Long, CompletableFuture<FichaDonante>> respuestas, Donante donante, String aptitud) {
        respuestas.computeIfAbsent(donante.getId(), clave -> new CompletableFuture<>())
                .complete(new FichaDonante(donante, null, 0, new Aptitud(Aptitud.Estado.APTO, aptitud)));
    }

    private static Donante donante(long id, Departamento departamento) {
        Donante donante = new Donante() {
            @Override
            public Long getId() {
                return id;
            }
        };
        donante.setCedula(String.format("001-010190-%04dA", id));
        donante.setNombres("Ejemplo " + id);
        donante.setApellidos("Prueba");
        donante.setDepartamento(departamento);
        donante.setGrupoAbo(GrupoAbo.O);
        donante.setFactorRh(FactorRh.POSITIVO);
        return donante;
    }
}
