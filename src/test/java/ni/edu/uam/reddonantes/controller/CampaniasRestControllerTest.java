package ni.edu.uam.reddonantes.controller;

import javafx.event.ActionEvent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import ni.edu.uam.reddonantes.integration.ClienteFeriados;
import ni.edu.uam.reddonantes.integration.ClienteLocalidades;
import ni.edu.uam.reddonantes.integration.Feriado;
import ni.edu.uam.reddonantes.integration.Localidad;
import ni.edu.uam.reddonantes.integration.ServicioExternoException;
import ni.edu.uam.reddonantes.model.Campania;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.EstadoCampania;
import ni.edu.uam.reddonantes.service.CampaniaService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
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

// Búsqueda de localidades y aviso de feriados en la vista de Campañas, con clientes REST falsos: sin Internet y
// con cada respuesta dada por la prueba en el orden que elige. Mientras una consulta espera su respuesta, la
// prueba sigue usando la vista: si la consulta bloqueara el hilo de JavaFX, enFx no terminaría.
class CampaniasRestControllerTest {

    private static final Departamento MANAGUA = PruebasFx.departamento(10, "Managua");
    private static final Departamento LEON = PruebasFx.departamento(8, "León");
    private static final Departamento CARIBE_SUR = PruebasFx.departamento(17, "Costa Caribe Sur");

    private static final Localidad CIUDAD_LEON = localidad("León", "Departamento de León", "12.435270", "-86.878620");
    private static final Localidad BLUEFIELDS = localidad("Bluefields", "Costa Caribe Sur", "12.012920", "-83.764490");
    private static final Localidad SIN_DEPARTAMENTO = localidad("Lugar sin admin1", null, "12.100000", "-86.200000");
    private static final Feriado PURISIMA = new Feriado(LocalDate.of(2026, 12, 8), "Día de la Purísima Concepción",
            true, List.of());

    private ServicioFalso servicio;
    private LocalidadesFalsas localidades;
    private FeriadosFalsos feriados;
    private Map<String, Object> vista;

    @BeforeAll
    static void arrancarJavaFx() {
        PruebasFx.iniciar();
    }

    @BeforeEach
    void abrirVista() {
        servicio = new ServicioFalso();
        localidades = new LocalidadesFalsas();
        feriados = new FeriadosFalsos();
        vista = PruebasFx.cargarVista("campanias-view.fxml", new CampaniasController(servicio, localidades, feriados));
        esperar("la lista inicial", () -> filas() == 2 && !visible(vista, "#pgrCarga"));
    }

    // Las consultas que quedaron sin responder se liberan para no dejar hilos esperando.
    @AfterEach
    void liberarConsultas() {
        localidades.respuestas.forEach(respuesta -> respuesta.complete(List.of()));
        feriados.respuestas.forEach(respuesta -> respuesta.complete(List.of()));
    }

    // ------------------------------------------------------------------ búsqueda de localidades

    @Test
    void unaBusquedaVaciaNoConsulta() {
        buscar("   ");

        assertTrue(visible(vista, "#lblErrorLocalidad"));
        assertEquals("Escriba un municipio o un departamento para buscar.", etiqueta("#lblErrorLocalidad"));
        assertTrue(localidades.textos.isEmpty());
        assertFalse(visible(vista, "#pgrLocalidad"));
    }

    @Test
    void muestraLosResultadosSinElegirNingunoYLaVentanaRespondeMientrasEspera() {
        buscar("  León ");
        esperarBusquedas(1);
        assertEquals("León", localidades.textos.get(0));
        assertTrue(visible(vista, "#pgrLocalidad"));
        assertTrue(enFx(() -> nodo("#btnBuscarLocalidad", Button.class).isDisabled()));
        // La vista se sigue usando con la consulta pendiente.
        enFx(() -> nodo("#txtNombre", TextField.class).setText("Escrito mientras se busca"));

        localidades.respuestas.get(0).complete(List.of(CIUDAD_LEON, BLUEFIELDS));
        esperar("los resultados", () -> visible(vista, "#lstLocalidades"));

        assertEquals(2, enFx(() -> lista().getItems().size()));
        assertNull(enFx(() -> lista().getSelectionModel().getSelectedItem()), "No se elige ninguna sola");
        assertEquals("", texto("#txtLugar"));
        assertFalse(visible(vista, "#pgrLocalidad"));
        assertFalse(enFx(() -> nodo("#btnBuscarLocalidad", Button.class).isDisabled()));
        assertEquals("Escrito mientras se busca", texto("#txtNombre"));
    }

    @Test
    void elegirUnaLocalidadLlenaLugarDepartamentoYCoordenadas() {
        buscarYResponder("León", CIUDAD_LEON, BLUEFIELDS);

        elegir(0);

        assertEquals("León", texto("#txtLugar"));
        assertEquals(LEON, departamento());
        assertTrue(enFx(() -> nodo("#txtLugar", TextField.class).isDisabled()));
        assertTrue(enFx(() -> nodo("#cmbDepartamento", ComboBox.class).isDisabled()));
        Campania guardada = completarYGuardar();
        assertEquals(new BigDecimal("12.435270"), guardada.getLatitud());
        assertEquals(new BigDecimal("-86.878620"), guardada.getLongitud());
        assertEquals("León", guardada.getLugar());
    }

    @Test
    void elegirOtraLocalidadSustituyeLasCoordenadas() {
        buscarYResponder("León", CIUDAD_LEON, BLUEFIELDS);
        elegir(0);

        elegir(1);

        assertEquals("Bluefields", texto("#txtLugar"));
        assertEquals(CARIBE_SUR, departamento(), "«Costa Caribe Sur» corresponde a la región del catálogo");
        Campania guardada = completarYGuardar();
        assertEquals(new BigDecimal("12.012920"), guardada.getLatitud());
        assertEquals(new BigDecimal("-83.764490"), guardada.getLongitud());
    }

    @Test
    void sinCorrespondenciaElDepartamentoQuedaParaElOperador() {
        buscarYResponder("Lugar", SIN_DEPARTAMENTO);

        elegir(0);

        assertNull(departamento());
        assertFalse(enFx(() -> nodo("#cmbDepartamento", ComboBox.class).isDisabled()), "El operador debe poder elegirlo");
        enFx(() -> nodo("#cmbDepartamento", ComboBox.class).setValue(MANAGUA));
        Campania guardada = completarYGuardar();
        assertEquals(MANAGUA, guardada.getDepartamento());
        assertEquals(new BigDecimal("12.100000"), guardada.getLatitud());
    }

    @Test
    void sinResultadosLoAvisa() {
        buscarYResponder("zzzqqq");

        assertTrue(visible(vista, "#lblLocalidadVacia"));
        assertFalse(visible(vista, "#lstLocalidades"));
        assertFalse(visible(vista, "#pgrLocalidad"));
    }

    @Test
    void unaBusquedaFallidaPermiteEscribirElLugarAMano() {
        buscar("León");
        esperarBusquedas(1);
        localidades.respuestas.get(0).completeExceptionally(sinInternet());
        esperar("el aviso", () -> visible(vista, "#lblErrorLocalidad"));

        assertTrue(etiqueta("#lblErrorLocalidad").startsWith("No se pudo completar la consulta"));
        assertTrue(enFx(() -> nodo("#chkEdicionManual", CheckBox.class).isSelected()));
        assertFalse(enFx(() -> nodo("#txtLugar", TextField.class).isDisabled()));
        assertFalse(enFx(() -> nodo("#cmbDepartamento", ComboBox.class).isDisabled()));
        assertFalse(visible(vista, "#pgrLocalidad"));

        enFx(() -> {
            nodo("#txtLugar", TextField.class).setText("Parque central");
            nodo("#cmbDepartamento", ComboBox.class).setValue(MANAGUA);
        });
        Campania guardada = completarYGuardar();
        assertEquals("Parque central", guardada.getLugar());
        assertNull(guardada.getLatitud());
        assertNull(guardada.getLongitud());
    }

    @Test
    void unaBusquedaFallidaNoBorraLaLocalidadYaElegida() {
        buscarYResponder("León", CIUDAD_LEON);
        elegir(0);

        buscar("Bluefields");
        esperarBusquedas(2);
        localidades.respuestas.get(1).completeExceptionally(sinInternet());
        esperar("el aviso", () -> visible(vista, "#lblErrorLocalidad"));

        assertFalse(enFx(() -> nodo("#chkEdicionManual", CheckBox.class).isSelected()));
        assertEquals("León", texto("#txtLugar"));
        assertEquals(LEON, departamento());
        Campania guardada = completarYGuardar();
        assertEquals(new BigDecimal("12.435270"), guardada.getLatitud());
        assertEquals(new BigDecimal("-86.878620"), guardada.getLongitud());
    }

    @Test
    void laEdicionManualBorraLasCoordenadas() {
        buscarYResponder("León", CIUDAD_LEON);
        elegir(0);

        enFx(() -> nodo("#chkEdicionManual", CheckBox.class).fire());

        assertFalse(enFx(() -> nodo("#txtLugar", TextField.class).isDisabled()));
        assertNull(enFx(() -> lista().getSelectionModel().getSelectedItem()));
        Campania guardada = completarYGuardar();
        assertEquals("León", guardada.getLugar());
        assertNull(guardada.getLatitud());
        assertNull(guardada.getLongitud());
    }

    @Test
    void unaBusquedaAntiguaNoReemplazaALaPosterior() {
        buscar("León");
        buscar("Bluefields");
        esperarBusquedas(1);
        localidades.respuestas.get(0).complete(List.of(CIUDAD_LEON));
        esperarBusquedas(2);
        esperarProcesado();
        assertFalse(visible(vista, "#lstLocalidades"), "La respuesta antigua no debe mostrarse");
        assertTrue(visible(vista, "#pgrLocalidad"), "La búsqueda reciente sigue pendiente");

        localidades.respuestas.get(1).complete(List.of(BLUEFIELDS));
        esperar("los resultados recientes", () -> visible(vista, "#lstLocalidades"));
        assertEquals(List.of(BLUEFIELDS), enFx(() -> List.copyOf(lista().getItems())));
        assertFalse(visible(vista, "#pgrLocalidad"));
    }

    @Test
    void descartaUnFalloAntiguoAntesDeMostrarLaUltimaBusqueda() {
        buscar("León");
        esperarBusquedas(1);
        buscar("Managua");
        buscar("Bluefields");
        assertEquals(1, localidades.respuestas.size());
        localidades.respuestas.getFirst().completeExceptionally(sinInternet());
        esperarBusquedas(2);

        localidades.respuestas.get(1).complete(List.of(BLUEFIELDS));
        esperar("los resultados recientes", () -> visible(vista, "#lstLocalidades"));
        assertEquals(List.of(BLUEFIELDS), enFx(() -> List.copyOf(lista().getItems())));
        assertFalse(visible(vista, "#lblErrorLocalidad"));
        assertFalse(enFx(() -> nodo("#chkEdicionManual", CheckBox.class).isSelected()));
    }

    @Test
    void cambiarDeCampaniaDescartaLaBusquedaPendiente() {
        buscar("León");
        esperarBusquedas(1);

        seleccionar(1L);
        localidades.respuestas.get(0).complete(List.of(CIUDAD_LEON));
        esperar("fin de la búsqueda descartada", () -> !visible(vista, "#pgrLocalidad"));

        assertFalse(visible(vista, "#lstLocalidades"));
        assertEquals("Hospital Escuela", texto("#txtLugar"));
        assertEquals(MANAGUA, departamento());
    }

    @Test
    void unaFichaNuevaDescartaLaBusquedaPendiente() {
        seleccionar(1L);
        buscar("León");
        esperarBusquedas(1);

        enFx(() -> nodo("#btnNueva", Button.class).fire());
        localidades.respuestas.get(0).completeExceptionally(sinInternet());
        esperarProcesado();

        assertFalse(visible(vista, "#lblErrorLocalidad"));
        assertFalse(enFx(() -> nodo("#chkEdicionManual", CheckBox.class).isSelected()));
        assertEquals("Nueva campaña", etiqueta("#lblTituloFicha"));
    }

    @Test
    void cambiarElTextoBuscadoDescartaLaBusquedaPendiente() {
        buscar("León");
        esperarBusquedas(1);

        enFx(() -> nodo("#txtBuscarLocalidad", TextField.class).setText("Leó"));
        localidades.respuestas.get(0).complete(List.of(CIUDAD_LEON));
        esperar("fin de la búsqueda descartada", () -> !visible(vista, "#pgrLocalidad"));

        assertFalse(visible(vista, "#lstLocalidades"));
    }

    @Test
    void unaCampaniaGuardadaSeMuestraConOSinCoordenadas() {
        seleccionar(1L);
        assertEquals("Hospital Escuela", texto("#txtLugar"));
        assertFalse(enFx(() -> nodo("#chkEdicionManual", CheckBox.class).isSelected()));
        enFx(() -> nodo("#btnGuardar", Button.class).fire());
        esperar("el guardado", () -> servicio.guardadas.size() == 1);
        assertEquals(new BigDecimal("12.136400"), servicio.guardadas.get(0).getLatitud());
        assertEquals(new BigDecimal("-86.251400"), servicio.guardadas.get(0).getLongitud());

        seleccionar(2L);
        assertEquals("Parque central", texto("#txtLugar"));
        assertEquals(LEON, departamento());
        enFx(() -> nodo("#btnGuardar", Button.class).fire());
        esperar("el guardado", () -> servicio.guardadas.size() == 2);
        assertNull(servicio.guardadas.get(1).getLatitud());
        assertNull(servicio.guardadas.get(1).getLongitud());
    }

    // ------------------------------------------------------------------ feriados

    @Test
    void avisaDeUnFeriadoConSuFechaYSuNombre() {
        fechas(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 9));
        esperarRevisiones(1);
        assertTrue(visible(vista, "#pgrFeriado"));
        assertEquals("Consultando feriados…", etiqueta("#lblFeriado"));

        feriados.respuestas.get(0).complete(List.of(PURISIMA));
        esperar("el aviso", () -> etiqueta("#lblFeriado").startsWith("⚠"));

        assertEquals("⚠ El 08/12/2026 es feriado: Día de la Purísima Concepción.", etiqueta("#lblFeriado"));
        assertTrue(visible(vista, "#boxFeriado"));
        assertFalse(visible(vista, "#pgrFeriado"));
        assertTrue(enFx(() -> nodo("#lblFeriado", Label.class).getStyleClass().contains("aviso")));
        assertEquals(LocalDate.of(2026, 12, 7), feriados.intervalos.get(0)[0]);
        assertEquals(LocalDate.of(2026, 12, 9), feriados.intervalos.get(0)[1]);
    }

    @Test
    void sinFeriadosSeRetiraElAviso() {
        fechas(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 9));
        esperarRevisiones(1);
        feriados.respuestas.get(0).complete(List.of(PURISIMA));
        esperar("el aviso", () -> visible(vista, "#boxFeriado") && etiqueta("#lblFeriado").startsWith("⚠"));

        enFx(() -> nodo("#dpFin", DatePicker.class).setValue(LocalDate.of(2026, 12, 7)));
        esperarRevisiones(2);
        feriados.respuestas.get(1).complete(List.of());

        esperar("que se retire el aviso", () -> !visible(vista, "#boxFeriado"));
    }

    @Test
    void siFallaLaConsultaAvisaQueNoSePudoVerificar() {
        fechas(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 9));
        esperarRevisiones(1);

        feriados.respuestas.get(0).completeExceptionally(
                new ServicioExternoException("El servicio de feriados tardó demasiado en responder.", null));
        esperar("el aviso de error", () -> etiqueta("#lblFeriado").startsWith("No fue posible"));

        assertEquals("No fue posible verificar los feriados. El servicio de feriados tardó demasiado en responder.",
                etiqueta("#lblFeriado"));
        assertTrue(visible(vista, "#boxFeriado"));
        assertTrue(enFx(() -> nodo("#lblFeriado", Label.class).getStyleClass().contains("mensaje-error")));
    }

    @Test
    void conFechasIncompletasOInvertidasNoSeConsulta() {
        enFx(() -> nodo("#dpInicio", DatePicker.class).setValue(LocalDate.of(2026, 12, 7)));
        fechas(LocalDate.of(2026, 12, 9), LocalDate.of(2026, 12, 7));
        esperarProcesado();

        assertTrue(feriados.respuestas.isEmpty());
        assertFalse(visible(vista, "#boxFeriado"));
    }

    @Test
    void unIntervaloDemasiadoLargoNoConsultaYLoExplica() {
        fechas(LocalDate.of(2026, 1, 1), LocalDate.of(2030, 1, 1));
        esperarProcesado();

        assertTrue(feriados.respuestas.isEmpty());
        assertTrue(visible(vista, "#boxFeriado"));
        assertTrue(etiqueta("#lblFeriado").startsWith("No se revisaron los feriados"));
    }

    @Test
    void unaRevisionAntiguaNoReemplazaALaDeLasFechasActuales() {
        fechas(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 9));
        esperarRevisiones(1);
        enFx(() -> nodo("#dpFin", DatePicker.class).setValue(LocalDate.of(2026, 12, 7)));
        esperarRevisiones(2);

        feriados.respuestas.get(1).complete(List.of());
        esperar("que se retire el aviso de carga", () -> !visible(vista, "#boxFeriado"));
        feriados.respuestas.get(0).complete(List.of(PURISIMA));
        esperarProcesado();

        assertFalse(visible(vista, "#boxFeriado"), "El feriado de las fechas anteriores no debe aparecer");
    }

    @Test
    void unaRevisionAntiguaQueFallaNoContradiceALaActual() {
        fechas(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 9));
        esperarRevisiones(1);
        enFx(() -> nodo("#dpInicio", DatePicker.class).setValue(LocalDate.of(2026, 12, 8)));
        esperarRevisiones(2);

        feriados.respuestas.get(1).complete(List.of(PURISIMA));
        esperar("el aviso", () -> etiqueta("#lblFeriado").startsWith("⚠"));
        feriados.respuestas.get(0).completeExceptionally(sinInternet());
        esperarProcesado();

        assertEquals("⚠ El 08/12/2026 es feriado: Día de la Purísima Concepción.", etiqueta("#lblFeriado"));
    }

    @Test
    void cambiarDeCampaniaDescartaLaRevisionPendienteYRevisaUnaSolaVez() {
        fechas(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 9));
        esperarRevisiones(1);

        seleccionar(2L);
        esperarRevisiones(2);
        feriados.respuestas.get(0).complete(List.of(PURISIMA));
        esperarProcesado();
        assertFalse(etiqueta("#lblFeriado").startsWith("⚠"), "El feriado de la ficha anterior no debe aparecer");

        // Al llenar la ficha, cambiar los dos DatePicker no lanza revisiones intermedias.
        seleccionar(1L);
        esperarRevisiones(3);
        esperarProcesado();
        assertEquals(3, feriados.respuestas.size());
        assertEquals(LocalDate.of(2026, 12, 5), feriados.intervalos.get(2)[0]);
        assertEquals(LocalDate.of(2026, 12, 6), feriados.intervalos.get(2)[1]);
    }

    @Test
    void unaFichaNuevaRetiraElAvisoYDescartaLaRevisionPendiente() {
        fechas(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 9));
        esperarRevisiones(1);

        enFx(() -> nodo("#btnNueva", Button.class).fire());
        feriados.respuestas.get(0).complete(List.of(PURISIMA));
        esperarProcesado();

        assertFalse(visible(vista, "#boxFeriado"));
        assertEquals(1, feriados.respuestas.size());
    }

    @Test
    void unFeriadoNoImpideGuardar() {
        buscarYResponder("León", CIUDAD_LEON);
        elegir(0);
        enFx(() -> {
            nodo("#txtNombre", TextField.class).setText("Jornada del 8 de diciembre");
            nodo("#txtMeta", TextField.class).setText("30");
            nodo("#cmbEstado", ComboBox.class).setValue(EstadoCampania.PLANIFICADA);
        });
        fechas(LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 8));
        esperarRevisiones(1);
        feriados.respuestas.get(0).complete(List.of(PURISIMA));
        esperar("el aviso", () -> etiqueta("#lblFeriado").startsWith("⚠"));

        enFx(() -> nodo("#btnGuardar", Button.class).fire());

        esperar("el guardado", () -> servicio.guardadas.size() == 1);
        assertEquals(LocalDate.of(2026, 12, 8), servicio.guardadas.get(0).getFechaInicio());
    }

    @Test
    void elAvisoDistingueVariosFeriadosYLosRegionales() {
        Feriado regional = new Feriado(LocalDate.of(2026, 12, 10), "Feriado regional", false, List.of("NI-AN"));
        Feriado sinRegiones = new Feriado(LocalDate.of(2026, 12, 11), "Otro regional", false, List.of());
        Feriado navidad = new Feriado(LocalDate.of(2026, 12, 25), "Navidad", true, List.of());

        assertEquals("⚠ El 10/12/2026 es feriado: Feriado regional (feriado regional: NI-AN).",
                CampaniasController.textoFeriados(List.of(regional)));
        assertEquals("⚠ Hay 2 feriados en las fechas elegidas: 08/12/2026, Día de la Purísima Concepción; "
                        + "25/12/2026, Navidad.",
                CampaniasController.textoFeriados(List.of(PURISIMA, navidad)));
        assertEquals("⚠ Hay 4 feriados en las fechas elegidas: 08/12/2026, Día de la Purísima Concepción; "
                        + "10/12/2026, Feriado regional (feriado regional: NI-AN); "
                        + "11/12/2026, Otro regional (feriado regional); y 1 más.",
                CampaniasController.textoFeriados(List.of(PURISIMA, regional, sinRegiones, navidad)));
    }

    // ------------------------------------------------------------------ ayudas

    private void buscar(String texto) {
        enFx(() -> {
            nodo("#txtBuscarLocalidad", TextField.class).setText(texto);
            TextField campo = nodo("#txtBuscarLocalidad", TextField.class);
            campo.fireEvent(new ActionEvent(campo, campo));
        });
    }

    private void buscarYResponder(String texto, Localidad... resultado) {
        int anteriores = localidades.respuestas.size();
        buscar(texto);
        esperarBusquedas(anteriores + 1);
        localidades.respuestas.get(anteriores).complete(List.of(resultado));
        esperar("la respuesta", () -> !visible(vista, "#pgrLocalidad"));
    }

    private void elegir(int indice) {
        enFx(() -> lista().getSelectionModel().select(indice));
    }

    private void fechas(LocalDate inicio, LocalDate fin) {
        enFx(() -> {
            nodo("#dpInicio", DatePicker.class).setValue(inicio);
            nodo("#dpFin", DatePicker.class).setValue(fin);
        });
    }

    // Llena lo que falte para un guardado válido, guarda y devuelve lo que recibió el servicio.
    private Campania completarYGuardar() {
        enFx(() -> {
            if (nodo("#txtNombre", TextField.class).getText().isBlank()) {
                nodo("#txtNombre", TextField.class).setText("Jornada de prueba");
            }
            if (nodo("#dpInicio", DatePicker.class).getValue() == null) {
                nodo("#dpInicio", DatePicker.class).setValue(LocalDate.of(2026, 12, 14));
                nodo("#dpFin", DatePicker.class).setValue(LocalDate.of(2026, 12, 15));
            }
            nodo("#txtMeta", TextField.class).setText("25");
            nodo("#cmbEstado", ComboBox.class).setValue(EstadoCampania.PLANIFICADA);
        });
        int anteriores = servicio.guardadas.size();
        enFx(() -> nodo("#btnGuardar", Button.class).fire());
        esperar("el guardado", () -> servicio.guardadas.size() == anteriores + 1);
        return servicio.guardadas.get(anteriores);
    }

    private void seleccionar(Long id) {
        enFx(() -> tabla().getItems().stream()
                .filter(campania -> campania.getId().equals(id))
                .findFirst()
                .ifPresent(campania -> tabla().getSelectionModel().select(campania)));
    }

    private void esperarBusquedas(int cantidad) {
        esperar(cantidad + " búsquedas", () -> localidades.respuestas.size() >= cantidad);
    }

    private void esperarRevisiones(int cantidad) {
        esperar(cantidad + " revisiones de feriados", () -> feriados.respuestas.size() >= cantidad);
    }

    // Da tiempo a que una respuesta descartada llegue al hilo de JavaFX y a que aparezca una consulta de más,
    // si el controlador la lanzara. Las respuestas válidas se esperan por su estado, no por tiempo.
    private static void esperarProcesado() {
        try {
            Thread.sleep(300);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        enFx(() -> null);
    }

    private int filas() {
        return enFx(() -> tabla().getItems().size());
    }

    private Departamento departamento() {
        return enFx(() -> (Departamento) nodo("#cmbDepartamento", ComboBox.class).getValue());
    }

    private String texto(String id) {
        return enFx(() -> nodo(id, TextField.class).getText());
    }

    private String etiqueta(String id) {
        return enFx(() -> nodo(id, Label.class).getText());
    }

    @SuppressWarnings("unchecked")
    private ListView<Localidad> lista() {
        return (ListView<Localidad>) vista.get("lstLocalidades");
    }

    @SuppressWarnings("unchecked")
    private TableView<Campania> tabla() {
        return (TableView<Campania>) vista.get("tblCampanias");
    }

    @SuppressWarnings("unchecked")
    private <T> T nodo(String id, Class<T> tipo) {
        return (T) vista.get(id.substring(1));
    }

    private static Localidad localidad(String nombre, String admin1, String latitud, String longitud) {
        return new Localidad(nombre, null, admin1, new BigDecimal(latitud), new BigDecimal(longitud));
    }

    private static ServicioExternoException sinInternet() {
        return new ServicioExternoException(
                "No se pudo completar la consulta al servicio de localidades. Revise la conexión a Internet.", null);
    }

    private static Campania campania(Long id, String lugar, Departamento departamento, String latitud,
                                     String longitud) {
        Campania campania = new Campania();
        campania.setId(id);
        campania.setNombre("Jornada " + id);
        campania.setLugar(lugar);
        campania.setDepartamento(departamento);
        campania.setFechaInicio(LocalDate.of(2026, 12, 5).plusDays(id - 1));
        campania.setFechaFin(LocalDate.of(2026, 12, 6).plusDays(id - 1));
        campania.setMetaUnidades(40);
        campania.setEstado(EstadoCampania.PLANIFICADA);
        campania.setLatitud(latitud == null ? null : new BigDecimal(latitud));
        campania.setLongitud(longitud == null ? null : new BigDecimal(longitud));
        return campania;
    }

    // La lista responde al momento; guardar anota lo recibido.
    private static final class ServicioFalso extends CampaniaService {
        final List<Campania> guardadas = new CopyOnWriteArrayList<>();

        @Override
        public List<Departamento> listarDepartamentos() {
            return List.of(MANAGUA, LEON, CARIBE_SUR);
        }

        @Override
        public List<Campania> listar() {
            return List.of(campania(1L, "Hospital Escuela", MANAGUA, "12.136400", "-86.251400"),
                    campania(2L, "Parque central", LEON, null, null));
        }

        @Override
        public Campania guardar(Campania campania) {
            guardadas.add(campania);
            return campania;
        }
    }

    // Cada búsqueda espera la respuesta que le dé la prueba.
    private static final class LocalidadesFalsas extends ClienteLocalidades {
        final List<String> textos = new CopyOnWriteArrayList<>();
        final List<CompletableFuture<List<Localidad>>> respuestas = new CopyOnWriteArrayList<>();

        @Override
        public List<Localidad> buscar(String texto) {
            CompletableFuture<List<Localidad>> respuesta = new CompletableFuture<>();
            textos.add(texto);
            respuestas.add(respuesta);
            return PruebasFx.resultadoDe(respuesta);
        }
    }

    // Cada revisión anota su intervalo y espera la respuesta que le dé la prueba.
    private static final class FeriadosFalsos extends ClienteFeriados {
        final List<LocalDate[]> intervalos = new CopyOnWriteArrayList<>();
        final List<CompletableFuture<List<Feriado>>> respuestas = new CopyOnWriteArrayList<>();

        @Override
        public List<Feriado> feriadosEntre(LocalDate inicio, LocalDate fin) {
            CompletableFuture<List<Feriado>> respuesta = new CompletableFuture<>();
            intervalos.add(new LocalDate[]{inicio, fin});
            respuestas.add(respuesta);
            return PruebasFx.resultadoDe(respuesta);
        }
    }
}
