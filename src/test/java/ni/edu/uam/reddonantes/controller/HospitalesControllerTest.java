package ni.edu.uam.reddonantes.controller;

import javafx.scene.control.Button;
import javafx.scene.control.TableView;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.Hospital;
import ni.edu.uam.reddonantes.service.HospitalService;
import ni.edu.uam.reddonantes.service.ServicioException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;

import static ni.edu.uam.reddonantes.controller.PruebasFx.enFx;
import static ni.edu.uam.reddonantes.controller.PruebasFx.esperar;
import static ni.edu.uam.reddonantes.controller.PruebasFx.visible;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Vista de Hospitales con un servicio falso cuyas consultas responde cada prueba en el orden que elige.
class HospitalesControllerTest {

    private static final Departamento MANAGUA = PruebasFx.departamento(10, "Managua");

    private ServicioFalso servicio;
    private Map<String, Object> vista;

    @BeforeAll
    static void arrancarJavaFx() {
        PruebasFx.iniciar();
    }

    @BeforeEach
    void abrirVista() {
        servicio = new ServicioFalso();
        vista = PruebasFx.cargarVista("hospitales-view.fxml", new HospitalesController(servicio));
    }

    @Test
    void unaConsultaAntiguaNoReemplazaLaMasRecienteYElIndicadorEsperaATodas() {
        esperarConsultas(1);
        enFx(() -> ((Button) vista.get("btnReintentar")).fire());
        esperarConsultas(2);

        servicio.consultas.get(1).complete(List.of(hospital(2L, "Hospital reciente")));
        esperar("que se muestre la consulta reciente", () -> filas() == 1);
        assertTrue(visible(vista, "#pgrCarga"), "Queda una consulta pendiente: el indicador debe seguir visible");

        servicio.consultas.get(0).complete(List.of(hospital(1L, "Hospital antiguo"), hospital(3L, "Otro antiguo")));
        esperar("que termine la consulta antigua", () -> !visible(vista, "#pgrCarga"));
        assertEquals(1, filas(), "La respuesta antigua no debe reemplazar a la reciente");
        assertEquals("Hospital reciente", enFx(() -> tabla().getItems().get(0).getNombre()));
    }

    @Test
    void elErrorDeUnaConsultaAntiguaNoContradiceLaActual() {
        esperarConsultas(1);
        enFx(() -> ((Button) vista.get("btnReintentar")).fire());
        esperarConsultas(2);

        servicio.consultas.get(1).complete(List.of(hospital(2L, "Hospital reciente")));
        esperar("que se muestre la consulta reciente", () -> filas() == 1);
        servicio.consultas.get(0).completeExceptionally(sinConexion());
        esperar("que termine la consulta antigua", () -> !visible(vista, "#pgrCarga"));

        assertFalse(visible(vista, "#boxDesconexion"), "El fallo antiguo no debe avisar de una desconexión");
        assertFalse(visible(vista, "#lblError"));
        assertEquals(1, filas());
    }

    @Test
    void seRecuperaDespuesDeUnFallo() {
        esperarConsultas(1);
        servicio.consultas.get(0).completeExceptionally(sinConexion());
        esperar("el aviso de desconexión", () -> visible(vista, "#boxDesconexion"));
        assertFalse(visible(vista, "#pgrCarga"));

        enFx(() -> ((Button) vista.get("btnReintentar")).fire());
        esperarConsultas(2);
        assertTrue(visible(vista, "#pgrCarga"));

        servicio.consultas.get(1).complete(List.of(hospital(1L, "Hospital recuperado")));
        esperar("la lista recuperada", () -> filas() == 1 && !visible(vista, "#pgrCarga"));
        assertFalse(visible(vista, "#boxDesconexion"));
    }

    private void esperarConsultas(int cantidad) {
        esperar(cantidad + " consultas", () -> servicio.consultas.size() >= cantidad);
    }

    private int filas() {
        return enFx(() -> tabla().getItems().size());
    }

    @SuppressWarnings("unchecked")
    private TableView<Hospital> tabla() {
        return (TableView<Hospital>) vista.get("tblHospitales");
    }

    private static Hospital hospital(Long id, String nombre) {
        Hospital hospital = new Hospital();
        hospital.setId(id);
        hospital.setNombre(nombre);
        hospital.setDepartamento(MANAGUA);
        return hospital;
    }

    private static ServicioException sinConexion() {
        return new ServicioException("No hay conexión con la base de datos. Revise la red e intente de nuevo.", true, null);
    }

    private static final class ServicioFalso extends HospitalService {
        final List<CompletableFuture<List<Hospital>>> consultas = new CopyOnWriteArrayList<>();

        @Override
        public List<Departamento> listarDepartamentos() {
            return List.of(MANAGUA);
        }

        @Override
        public List<Hospital> listar() {
            CompletableFuture<List<Hospital>> respuesta = new CompletableFuture<>();
            consultas.add(respuesta);
            return PruebasFx.resultadoDe(respuesta);
        }
    }
}
