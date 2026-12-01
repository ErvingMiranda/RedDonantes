package ni.edu.uam.reddonantes.dao;

import jakarta.persistence.EntityManager;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.ResumenDonaciones;
import ni.edu.uam.reddonantes.model.Sexo;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Prueba de integración de los DAO contra la semilla S001 de Supabase. Sin BD_URL se omite.
// Las consultas no dependen de un total exacto, porque otros integrantes pueden añadir donantes.
@EnabledIfEnvironmentVariable(named = "BD_URL", matches = ".+")
class DonanteDAOIT {

    private static final String CEDULA_ANA = "001-150390-0001A";
    private static final String CEDULA_MANUEL = "161-090970-0010K";

    private final DonanteDAO donanteDAO = new DonanteDAO();
    private final DepartamentoDAO departamentoDAO = new DepartamentoDAO();

    @AfterAll
    static void cerrarFabrica() {
        JPAUtil.cerrar();
    }

    @Test
    void listaLosDepartamentosEnElOrdenDelCatalogo() {
        List<Departamento> departamentos = departamentoDAO.listar();

        assertEquals(17, departamentos.size());
        assertEquals("Boaco", departamentos.get(0).getNombre());
        assertEquals("Costa Caribe Sur", departamentos.get(16).getNombre());
    }

    @Test
    void buscaPorCedulaConSuDepartamento() {
        Donante ana = donanteDAO.buscarPorCedula(CEDULA_ANA).orElseThrow();

        // El EntityManager ya está cerrado: el departamento tuvo que llegar en la misma consulta.
        assertEquals("Managua", ana.getDepartamento().getNombre());
        assertEquals(ana.getCedula(), donanteDAO.buscarPorId(ana.getId()).orElseThrow().getCedula());
        assertTrue(donanteDAO.buscarPorCedula("000-000000-0000Z").isEmpty());
    }

    @Test
    void filtraPorNombreSinDistinguirMayusculas() {
        List<Donante> resultado = donanteDAO.filtrar(new FiltroDonantes("ANA LUCÍA prueba", null, null, null, null));

        assertTrue(contiene(resultado, CEDULA_ANA));
        assertTrue(resultado.stream().allMatch(d -> d.getNombreCompleto().equalsIgnoreCase("Ana Lucía Prueba Uno")));
        assertTrue(donanteDAO.filtrar(new FiltroDonantes("%", null, null, null, null)).isEmpty(),
                "El % del operador debe buscarse como texto, no como comodín");
    }

    @Test
    void filtraPorGrupoDepartamentoYEstado() {
        Integer managua = departamentoDAO.listar().stream()
                .filter(d -> d.getNombre().equals("Managua")).findFirst().orElseThrow().getId();

        List<Donante> oNegativoManagua = donanteDAO.filtrar(
                new FiltroDonantes(null, GrupoAbo.O, FactorRh.NEGATIVO, managua, null));
        assertTrue(contiene(oNegativoManagua, CEDULA_ANA));
        assertTrue(contiene(oNegativoManagua, "001-031203-0011L"));
        assertTrue(oNegativoManagua.stream().allMatch(d -> d.getGrupoAbo() == GrupoAbo.O
                && d.getFactorRh() == FactorRh.NEGATIVO && d.getDepartamento().getId().equals(managua)));

        List<Donante> inactivos = donanteDAO.filtrar(new FiltroDonantes(null, null, null, null, false));
        assertTrue(contiene(inactivos, CEDULA_MANUEL));
        assertTrue(inactivos.stream().noneMatch(Donante::isActivo));
    }

    @Test
    void leeLaUltimaDonacionDeLaVista() {
        Donante manuel = donanteDAO.buscarPorCedula(CEDULA_MANUEL).orElseThrow();

        ResumenDonaciones resumen = donanteDAO.ultimaDonacion(manuel.getId()).orElseThrow();

        assertTrue(resumen.getTotalDonaciones() >= 1);
        assertNotNull(resumen.getUltimaDonacion());
    }

    // La consulta por lote de la tabla debe coincidir con la que usa la ficha para cada donante.
    @Test
    void leeLasUltimasDonacionesDeVariosDonantesEnUnaConsulta() {
        List<Donante> todos = donanteDAO.filtrar(new FiltroDonantes(null, null, null, null, null));

        Map<Long, LocalDate> ultimas = donanteDAO.ultimasDonaciones(todos.stream().map(Donante::getId).toList());

        assertTrue(ultimas.containsKey(donanteDAO.buscarPorCedula(CEDULA_MANUEL).orElseThrow().getId()));
        for (Donante donante : todos) {
            LocalDate individual = donanteDAO.ultimaDonacion(donante.getId())
                    .map(ResumenDonaciones::getUltimaDonacion).orElse(null);
            assertEquals(individual, ultimas.get(donante.getId()), donante.getCedula());
        }
        assertTrue(donanteDAO.ultimasDonaciones(List.of()).isEmpty());
    }

    // Todo en una transacción externa que termina en rollback(), porque la cuenta de aplicación no puede borrar.
    @Test
    void guardaYActualizaConBloqueoDentroDeUnaTransaccionRevertida() {
        String cedula = "999-010100-0001Z";
        EntityManager em = JPAUtil.crearEntityManager();
        try {
            em.getTransaction().begin();
            DonanteDAO dao = new DonanteDAO(em);
            Departamento departamento = new DepartamentoDAO(em).listar().get(0);

            Donante nuevo = new Donante();
            nuevo.setCedula(cedula);
            nuevo.setNombres("Donante");
            nuevo.setApellidos("Prueba DAO");
            nuevo.setFechaNacimiento(LocalDate.of(2000, 1, 1));
            nuevo.setSexo(Sexo.F);
            nuevo.setGrupoAbo(GrupoAbo.B);
            nuevo.setFactorRh(FactorRh.NEGATIVO);
            nuevo.setDepartamento(departamento);
            Long id = dao.guardar(nuevo).getId();
            assertNotNull(id);

            Donante editado = dao.actualizar(id, d -> d.setTelefono("8800-9999")).orElseThrow();
            assertEquals("8800-9999", editado.getTelefono());
            assertTrue(dao.actualizar(-1L, d -> d.setTelefono("no se aplica")).isEmpty());
        } finally {
            if (em.getTransaction().isActive()) {
                em.getTransaction().rollback();
            }
            em.close();
        }

        assertFalse(donanteDAO.buscarPorCedula(cedula).isPresent(), "El rollback debía deshacer el alta");
    }

    private static boolean contiene(List<Donante> donantes, String cedula) {
        return donantes.stream().anyMatch(d -> d.getCedula().equals(cedula));
    }
}
