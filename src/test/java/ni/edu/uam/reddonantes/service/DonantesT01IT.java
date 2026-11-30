package ni.edu.uam.reddonantes.service;

import jakarta.persistence.EntityManager;
import ni.edu.uam.reddonantes.dao.DepartamentoDAO;
import ni.edu.uam.reddonantes.dao.DonanteDAO;
import ni.edu.uam.reddonantes.dao.FiltroDonantes;
import ni.edu.uam.reddonantes.dao.JPAUtil;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.Sexo;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// T01 · Gestión de donantes (R1) contra Supabase. Sin BD_URL se omite.
// La cuenta de aplicación no puede borrar: todos los pasos comparten una transacción que termina en rollback().
@EnabledIfEnvironmentVariable(named = "BD_URL", matches = ".+")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DonantesT01IT {

    // Cédula ficticia con formato válido; no está en la semilla.
    private static final String CEDULA_NUEVA = "999-150300-0001Z";
    // Donante activo de la semilla S001 con donaciones registradas.
    private static final String CEDULA_ANA = "001-150390-0001A";

    private EntityManager em;
    private DonanteService servicio;
    private Departamento rivas;
    private Donante nuevo;

    @BeforeAll
    void abrirTransaccion() {
        em = JPAUtil.crearEntityManager();
        em.getTransaction().begin();
        servicio = new DonanteService(new DonanteDAO(em), new DepartamentoDAO(em));
        rivas = servicio.listarDepartamentos().stream()
                .filter(d -> d.getNombre().equals("Rivas")).findFirst().orElseThrow();
    }

    @AfterAll
    void revertirYComprobar() {
        try {
            if (em.getTransaction().isActive()) {
                em.getTransaction().rollback();
            }
        } finally {
            em.close();
        }
        // Con conexiones nuevas: el rollback deshizo el alta y la baja.
        DonanteDAO dao = new DonanteDAO();
        try {
            assertTrue(dao.buscarPorCedula(CEDULA_NUEVA).isEmpty(), "El alta de T01 debía revertirse");
            Donante ana = dao.buscarPorCedula(CEDULA_ANA).orElseThrow();
            assertTrue(ana.isActivo(), "La baja de T01 debía revertirse");
        } finally {
            JPAUtil.cerrar();
        }
    }

    @Test
    @Order(1)
    void altaDeUnDonante() {
        nuevo = servicio.registrar(new DatosDonante("999-150300-0001z", "  Prueba   T01 ", "Donante Ficticio",
                LocalDate.of(2000, 3, 15), Sexo.M, GrupoAbo.B, FactorRh.NEGATIVO, rivas, null, null, null, null));

        assertNotNull(nuevo.getId());
        assertEquals(CEDULA_NUEVA, nuevo.getCedula());
        assertEquals("Prueba T01", nuevo.getNombres());
        assertTrue(nuevo.isActivo());
        assertEquals(CEDULA_NUEVA, leerCampo("cedula", nuevo.getId()));
    }

    @Test
    @Order(2)
    void edicionDelDonante() {
        Donante editado = servicio.editar(nuevo, new DatosDonante(CEDULA_NUEVA, "Prueba T01", "Donante Editado",
                LocalDate.of(2000, 3, 15), Sexo.M, GrupoAbo.B, FactorRh.NEGATIVO, rivas, "8800-0101",
                "t01@example.org", null, null));

        assertEquals("Donante Editado", editado.getApellidos());
        assertEquals("Donante Editado", leerCampo("apellidos", nuevo.getId()));
        assertEquals("8800-0101", leerCampo("telefono", nuevo.getId()));
        assertEquals("t01@example.org", leerCampo("correo", nuevo.getId()));
    }

    @Test
    @Order(3)
    void filtrosPorNombreGrupoYDepartamento() {
        List<Donante> porNombre = servicio.filtrar(new FiltroDonantes("t01 donante EDITADO", null, null, null, null));
        assertEquals(List.of(CEDULA_NUEVA), cedulas(porNombre));

        List<Donante> porGrupoYDepartamento = servicio.filtrar(
                new FiltroDonantes(null, GrupoAbo.B, FactorRh.NEGATIVO, rivas.getId(), null));
        assertTrue(cedulas(porGrupoYDepartamento).contains(CEDULA_NUEVA));
        assertTrue(porGrupoYDepartamento.stream().allMatch(d -> d.getGrupoAbo() == GrupoAbo.B
                && d.getFactorRh() == FactorRh.NEGATIVO && d.getDepartamento().getId().equals(rivas.getId())));

        List<Donante> otroGrupo = servicio.filtrar(new FiltroDonantes(null, GrupoAbo.B, FactorRh.POSITIVO,
                rivas.getId(), null));
        assertFalse(cedulas(otroGrupo).contains(CEDULA_NUEVA));
    }

    @Test
    @Order(4)
    void bajaLogicaConservaElHistorial() {
        Donante ana = servicio.filtrar(new FiltroDonantes("Ana Lucía Prueba Uno", null, null, null, true)).stream()
                .filter(d -> d.getCedula().equals(CEDULA_ANA)).findFirst()
                .orElseThrow(() -> new AssertionError("Ana debe estar activa en la semilla"));
        long donacionesAntes = contarDonaciones(ana.getId());
        Object[] vistaAntes = leerVista(ana.getId());
        assertTrue(donacionesAntes > 0, "Ana debe tener donaciones en la semilla");

        Donante deBaja = servicio.darDeBaja(ana.getId(), LocalDate.now(), "Prueba T01");

        assertFalse(deBaja.isActivo());
        assertEquals(LocalDate.now(), deBaja.getFechaBaja());
        assertEquals("Prueba T01", deBaja.getMotivoBaja());
        assertEquals(Boolean.FALSE, leerCampo("activo", ana.getId()));
        assertEquals(donacionesAntes, contarDonaciones(ana.getId()), "La baja no debe tocar las donaciones");
        assertEquals(Arrays.asList(vistaAntes), Arrays.asList(leerVista(ana.getId())),
                "La vista debe dar la misma última donación y el mismo total");
        assertTrue(cedulas(servicio.filtrar(new FiltroDonantes(null, null, null, null, false))).contains(CEDULA_ANA));

        // Revalidación con la fila bloqueada: una segunda baja se rechaza.
        assertThrows(ConflictoException.class, () -> servicio.darDeBaja(ana.getId(), LocalDate.now(), "Otra"));
    }

    // Va al final: tras un error de la base, PostgreSQL ya no acepta más sentencias en la transacción.
    @Test
    @Order(5)
    void cedulaDuplicadaRechazadaPorLaBase() {
        DonanteInvalidoException error = assertThrows(DonanteInvalidoException.class, () -> servicio.registrar(
                new DatosDonante(CEDULA_ANA, "Copia", "Duplicada", LocalDate.of(1990, 3, 15), Sexo.F, GrupoAbo.O,
                        FactorRh.NEGATIVO, rivas, null, null, null, null)));

        assertEquals(Map.of(CampoDonante.CEDULA, "Ya existe un donante con esta cédula."), error.getErrores());
        assertEquals("23505", ErrorBaseDatos.sqlState(error.getCause()));
    }

    private Object leerCampo(String columna, Long id) {
        // Columna fija del propio test; el id va como parámetro.
        return em.createNativeQuery("SELECT " + columna + " FROM banco_sangre.donante WHERE id = :id")
                .setParameter("id", id)
                .getSingleResult();
    }

    private long contarDonaciones(Long donanteId) {
        return ((Number) em.createNativeQuery("SELECT count(*) FROM banco_sangre.donacion WHERE donante_id = :id")
                .setParameter("id", donanteId)
                .getSingleResult()).longValue();
    }

    private Object[] leerVista(Long donanteId) {
        return (Object[]) em.createNativeQuery("""
                        SELECT ultima_donacion, total_donaciones
                        FROM banco_sangre.v_donante_ultima_donacion
                        WHERE donante_id = :id""")
                .setParameter("id", donanteId)
                .getSingleResult();
    }

    private static List<String> cedulas(List<Donante> donantes) {
        return donantes.stream().map(Donante::getCedula).toList();
    }
}
