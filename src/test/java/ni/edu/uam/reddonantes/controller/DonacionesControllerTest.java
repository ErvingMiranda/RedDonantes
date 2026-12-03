package ni.edu.uam.reddonantes.controller;

import javafx.event.ActionEvent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import ni.edu.uam.reddonantes.model.Campania;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.Donacion;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.service.Aptitud;
import ni.edu.uam.reddonantes.service.DonacionService;
import ni.edu.uam.reddonantes.service.DonacionService.ConsultaDonante;
import ni.edu.uam.reddonantes.service.ServicioException;
import ni.edu.uam.reddonantes.service.ValidacionException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;

import static ni.edu.uam.reddonantes.controller.PruebasFx.cargarVista;
import static ni.edu.uam.reddonantes.controller.PruebasFx.departamento;
import static ni.edu.uam.reddonantes.controller.PruebasFx.enFx;
import static ni.edu.uam.reddonantes.controller.PruebasFx.esperar;
import static ni.edu.uam.reddonantes.controller.PruebasFx.resultadoDe;
import static ni.edu.uam.reddonantes.controller.PruebasFx.visible;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Las consultas de Donaciones terminan cuando la prueba lo decide, en el orden que la prueba elige:
// así se comprueba qué respuesta puede tocar la vista sin depender de tiempos de espera.
class DonacionesControllerTest {

    private static final Departamento MANAGUA = departamento(10, "Managua");
    private static final String CEDULA_ANA = "001-150390-0001A";
    private static final String CEDULA_BETO = "001-150390-0002B";
    private static final Donante ANA = donante(1L, CEDULA_ANA, "Ana");
    private static final Donante BETO = donante(2L, CEDULA_BETO, "Beto");

    private ServicioFalso servicio;
    private Map<String, Object> vista;

    @BeforeAll
    static void arrancarJavaFx() {
        PruebasFx.iniciar();
    }

    @BeforeEach
    void cargarVistaDonaciones() {
        servicio = new ServicioFalso();
        vista = cargarVista("donaciones-view.fxml", new DonacionesController(servicio));
        // Como al mostrar la ventana: tras el primer layout, el editor de la fecha muestra el valor inicial.
        enFx(() -> cedula().getScene().getRoot().layout());
        esperar("carga de campañas", () -> !visible(vista, "pgrCarga"));
    }

    // Libera los hilos de las consultas que una prueba dejó sin responder.
    @AfterEach
    void responderPendientes() {
        ValidacionException fin = new ValidacionException("Prueba terminada.");
        servicio.consultas.forEach(c -> c.respuesta().completeExceptionally(fin));
        servicio.guardado.completeExceptionally(fin);
    }

    @Test
    void clicYEnterRepetidosCompartenConsultaYDevuelvenElControlAlFallarOCancelar() {
        Button boton = (Button) vista.get("btnBuscar");
        enFx(() -> {
            cedula().setText(CEDULA_ANA);
            boton.fire();
            assertTrue(boton.isDisable());
            assertEquals("Buscando…", boton.getText());
            for (int pulsacion = 0; pulsacion < 50; pulsacion++) {
                boton.fire();
                cedula().fireEvent(new ActionEvent(cedula(), cedula()));
            }
        });
        esperar("una consulta", () -> servicio.consultas.size() == 1);
        servicio.consultas.getFirst().respuesta()
                .completeExceptionally(new ServicioException("Sin conexión", true, null));
        esperar("controles recuperados", () -> visible(vista, "boxDesconexion") && !boton.isDisable());
        assertFalse(visible(vista, "pgrCarga"));

        enFx(boton::fire);
        esperar("reintento", () -> servicio.consultas.size() == 2);
        servicio.consultas.getLast().respuesta().cancel(false);
        esperar("fin de la cancelación", () -> !boton.isDisable());
        assertFalse(visible(vista, "pgrCarga"));
        assertEquals("Buscar", enFx(boton::getText));
    }

    @Test
    void unaRespuestaAntiguaNoRestauraLaFichaTrasCambiarLaCedula() {
        buscar(CEDULA_ANA);
        esperar("consulta de Ana", () -> servicio.consultas.size() == 1);
        enFx(() -> cedula().setText(CEDULA_BETO));

        servicio.consultas.get(0).respuesta().complete(consulta(ANA, Aptitud.Estado.APTO));
        esperar("fin de la consulta", () -> !visible(vista, "pgrCarga"));

        assertFalse(visible(vista, "boxDonante"));
        assertTrue(visible(vista, "lblSinDonante"));
        assertTrue(enFx(() -> registrar().isDisable()));
    }

    @Test
    void soloLaConsultaMasRecienteMuestraElDonanteYRegistraConSuId() {
        buscar(CEDULA_ANA);
        esperar("primera consulta", () -> servicio.consultas.size() == 1);
        buscar(CEDULA_BETO);
        assertEquals(1, servicio.consultas.size());
        servicio.consultas.get(0).respuesta().complete(consulta(ANA, Aptitud.Estado.APTO));
        esperar("segunda consulta", () -> servicio.consultas.size() == 2);
        assertFalse(visible(vista, "boxDonante"));

        servicio.consultas.get(1).respuesta().complete(consulta(BETO, Aptitud.Estado.APTO));
        esperar("ficha de Beto", () -> visible(vista, "boxDonante"));
        esperar("fin de las consultas", () -> !visible(vista, "pgrCarga"));

        assertEquals("Beto Prueba", texto("lblNombreDonante"));
        enFx(() -> {
            ((CheckBox) vista.get("chkPlasma")).setSelected(true);
            registrar().fire();
        });
        esperar("registro", () -> servicio.registrados.size() == 1);
        assertEquals(BETO.getId(), servicio.registrados.get(0));
        servicio.guardado.complete(new Donacion());
        esperar("recarga tras el guardado", () -> servicio.consultas.size() == 3);
        servicio.consultas.get(2).respuesta().complete(consulta(BETO, Aptitud.Estado.NO_APTO));
        esperar("recarga aplicada", () -> !visible(vista, "pgrCarga"));
        assertEquals("No apto", texto("lblAptitud"));
    }

    @Test
    void cambiarLaFechaDuranteLaConsultaDescartaLaAptitudDeLaOtraFecha() {
        LocalDate hoy = LocalDate.now();
        LocalDate ayer = hoy.minusDays(1);
        buscar(CEDULA_ANA);
        esperar("consulta para hoy", () -> servicio.consultas.size() == 1);
        enFx(() -> fecha().setValue(ayer));
        assertEquals(1, servicio.consultas.size());
        servicio.consultas.get(0).respuesta().complete(consulta(ANA, Aptitud.Estado.APTO));
        esperar("consulta para ayer", () -> servicio.consultas.size() == 2);
        assertEquals(hoy, servicio.consultas.get(0).fecha());
        assertEquals(ayer, servicio.consultas.get(1).fecha());

        servicio.consultas.get(1).respuesta().complete(consulta(ANA, Aptitud.Estado.NO_APTO));
        esperar("ficha evaluada para ayer", () -> visible(vista, "boxDonante"));
        esperar("fin de las consultas", () -> !visible(vista, "pgrCarga"));

        assertEquals("No apto", texto("lblAptitud"));
        assertTrue(enFx(() -> registrar().isDisable()));
    }

    @Test
    void unaFechaFuturaVaciaOIncompletaNoDejaRegistrar() {
        cargarDonanteApto(BETO);

        enFx(() -> fecha().setValue(LocalDate.now().plusDays(1)));
        assertFalse(visible(vista, "boxDonante"));
        assertTrue(visible(vista, "lblErrorFecha"));
        assertEquals("La fecha no puede ser posterior a hoy.", texto("lblErrorFecha"));
        assertTrue(enFx(() -> registrar().isDisable()));

        enFx(() -> fecha().setValue(null));
        assertEquals("Elija la fecha de la donación.", texto("lblErrorFecha"));
        assertEquals(1, servicio.consultas.size(), "Sin una fecha válida no se consulta.");

        enFx(() -> fecha().setValue(LocalDate.now()));
        esperar("nueva consulta para hoy", () -> servicio.consultas.size() == 2);
        assertFalse(visible(vista, "lblErrorFecha"));
        servicio.consultas.get(1).respuesta().complete(consulta(BETO, Aptitud.Estado.APTO));
        esperar("ficha de Beto", () -> !registrar().isDisable());

        // Fecha escrita a medias y sin confirmar: el DatePicker conserva su valor, pero no se registra.
        enFx(() -> {
            ((CheckBox) vista.get("chkPlasma")).setSelected(true);
            fecha().getEditor().setText("3/12/20");
            registrar().fire();
        });
        assertEquals("Escriba una fecha válida (dd/mm/aaaa).", texto("lblErrorFecha"));

        // Fecha distinta escrita sin confirmar: se confirma y se vuelve a evaluar antes de registrar.
        LocalDate ayer = LocalDate.now().minusDays(1);
        enFx(() -> {
            fecha().getEditor().setText(ayer.getDayOfMonth() + "/" + ayer.getMonthValue() + "/" + ayer.getYear());
            registrar().fire();
        });
        esperar("consulta para ayer", () -> servicio.consultas.size() == 3);
        assertEquals(ayer, servicio.consultas.get(2).fecha());
        assertTrue(enFx(() -> registrar().isDisable()));
        assertTrue(servicio.registrados.isEmpty());
    }

    @Test
    void losErroresDeConsultasAntiguasNoReemplazanElEstadoActual() {
        buscar(CEDULA_ANA);
        esperar("primera consulta", () -> servicio.consultas.size() == 1);
        buscar("001-150390-0003C");
        buscar(CEDULA_BETO);
        assertEquals(1, servicio.consultas.size());
        servicio.consultas.get(0).respuesta()
                .completeExceptionally(new ServicioException("Desconexión anterior", true, null));
        esperar("solo la última consulta", () -> servicio.consultas.size() == 2);
        assertEquals(CEDULA_BETO, servicio.consultas.get(1).cedula());
        servicio.consultas.get(1).respuesta().complete(consulta(BETO, Aptitud.Estado.APTO));
        esperar("fin de las consultas", () -> !visible(vista, "pgrCarga"));

        assertFalse(visible(vista, "boxDesconexion"));
        assertFalse(visible(vista, "lblError"));
        assertFalse(visible(vista, "lblErrorCedula"));
        assertEquals("Beto Prueba", texto("lblNombreDonante"));
        assertFalse(enFx(() -> registrar().isDisable()));
    }

    @Test
    void unFalloAlGuardarConservaLoEscrito() {
        cargarDonanteApto(BETO);
        TextField observaciones = (TextField) vista.get("txtObservaciones");
        CheckBox plasma = (CheckBox) vista.get("chkPlasma");
        enFx(() -> {
            plasma.setSelected(true);
            observaciones.setText("Nota del operador");
            registrar().fire();
        });
        esperar("registro", () -> servicio.registrados.size() == 1);
        assertTrue(enFx(() -> registrar().isDisable()), "Mientras se guarda no se puede volver a registrar.");

        servicio.guardado.completeExceptionally(new ServicioException("No hay conexión.", true, null));
        esperar("fin del guardado", () -> !visible(vista, "pgrCarga"));

        assertTrue(visible(vista, "boxDesconexion"));
        assertTrue(enFx(() -> plasma.isSelected()));
        assertEquals("Nota del operador", enFx(() -> observaciones.getText()));
        assertEquals("Beto Prueba", texto("lblNombreDonante"));
        assertFalse(enFx(() -> registrar().isDisable()));
    }

    @Test
    void unFalloAlGuardarTrasCambiarLaFechaRecuperaElDonanteYConservaElFormulario() {
        cargarDonanteApto(BETO);
        LocalDate fechaActual = enFx(fecha()::getValue).minusDays(2);
        TextField observaciones = (TextField) vista.get("txtObservaciones");
        CheckBox plasma = (CheckBox) vista.get("chkPlasma");
        enFx(() -> {
            plasma.setSelected(true);
            observaciones.setText("Nota del operador");
            registrar().fire();
        });
        esperar("registro pendiente", () -> servicio.registrados.size() == 1);
        enFx(() -> {
            fecha().setValue(fechaActual.plusDays(1));
            fecha().setValue(fechaActual);
        });
        assertFalse(visible(vista, "boxDonante"));
        assertEquals(1, servicio.consultas.size());

        String mensaje = "No se pudo guardar la donación.";
        servicio.guardado.completeExceptionally(new ValidacionException(mensaje));
        esperar("recuperación del donante", () -> servicio.consultas.size() == 2);
        Consulta recuperacion = servicio.consultas.getLast();
        assertEquals(CEDULA_BETO, recuperacion.cedula());
        assertEquals(fechaActual, recuperacion.fecha());
        assertTrue(visible(vista, "lblError"));
        assertFalse(visible(vista, "boxDonante"));

        recuperacion.respuesta().complete(consulta(BETO, Aptitud.Estado.NO_APTO));
        esperar("panel con la evaluación actual", () -> visible(vista, "boxDonante"));
        assertEquals("Beto Prueba", texto("lblNombreDonante"));
        assertEquals("No apto", texto("lblAptitud"));
        assertTrue(visible(vista, "lblError"));
        assertEquals(mensaje, texto("lblError"));
        assertEquals(fechaActual, enFx(fecha()::getValue));
        assertEquals("Nota del operador", enFx(() -> observaciones.getText()));
        assertTrue(enFx(() -> plasma.isSelected()));
        assertTrue(enFx(registrar()::isDisable));
        assertFalse(visible(vista, "pgrCarga"));
        assertEquals(2, servicio.consultas.size());
        assertEquals(List.of(BETO.getId()), servicio.registrados);
    }

    private void cargarDonanteApto(Donante donante) {
        int anteriores = servicio.consultas.size();
        buscar(donante.getCedula());
        esperar("consulta", () -> servicio.consultas.size() == anteriores + 1);
        servicio.consultas.get(anteriores).respuesta().complete(consulta(donante, Aptitud.Estado.APTO));
        esperar("ficha cargada", () -> !visible(vista, "pgrCarga") && visible(vista, "boxDonante"));
    }

    private void buscar(String cedula) {
        enFx(() -> {
            cedula().setText(cedula);
            cedula().fireEvent(new ActionEvent(cedula(), cedula()));
        });
    }

    private TextField cedula() {
        return (TextField) vista.get("txtCedula");
    }

    private DatePicker fecha() {
        return (DatePicker) vista.get("dpFecha");
    }

    private Button registrar() {
        return (Button) vista.get("btnRegistrar");
    }

    private String texto(String id) {
        return enFx(() -> ((Label) vista.get(id)).getText());
    }

    private static ConsultaDonante consulta(Donante donante, Aptitud.Estado estado) {
        return new ConsultaDonante(donante, new Aptitud(estado, "detalle de prueba."), List.of());
    }

    private static Donante donante(long id, String cedula, String nombres) {
        Donante donante = new Donante() {
            @Override
            public Long getId() {
                return id;
            }
        };
        donante.setCedula(cedula);
        donante.setNombres(nombres);
        donante.setApellidos("Prueba");
        donante.setDepartamento(MANAGUA);
        donante.setGrupoAbo(GrupoAbo.O);
        donante.setFactorRh(FactorRh.POSITIVO);
        return donante;
    }

    private record Consulta(String cedula, LocalDate fecha, CompletableFuture<ConsultaDonante> respuesta) {
    }

    private static final class ServicioFalso extends DonacionService {
        final List<Consulta> consultas = new CopyOnWriteArrayList<>();
        final List<Long> registrados = new CopyOnWriteArrayList<>();
        final CompletableFuture<Donacion> guardado = new CompletableFuture<>();

        ServicioFalso() {
            super(null, null);
        }

        @Override
        public List<Campania> listarCampaniasElegibles() {
            return List.of();
        }

        @Override
        public ConsultaDonante consultarPorCedula(String cedula, LocalDate fecha) {
            Consulta consulta = new Consulta(cedula, fecha, new CompletableFuture<>());
            consultas.add(consulta);
            return resultadoDe(consulta.respuesta());
        }

        @Override
        public Donacion registrar(Long donanteId, Long campaniaId, LocalDate fecha, Set<Componente> componentes,
                                  String observaciones) {
            registrados.add(donanteId);
            return resultadoDe(guardado);
        }
    }
}
