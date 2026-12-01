package ni.edu.uam.reddonantes.service;

import jakarta.persistence.EntityManager;
import ni.edu.uam.reddonantes.dao.DepartamentoDAO;
import ni.edu.uam.reddonantes.dao.DonacionDAO;
import ni.edu.uam.reddonantes.dao.DonanteDAO;
import ni.edu.uam.reddonantes.dao.JPAUtil;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.DestinoUnidad;
import ni.edu.uam.reddonantes.model.Donacion;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.Sexo;
import ni.edu.uam.reddonantes.model.UnidadSanguinea;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// T03 y S1 confirman escrituras (la cuenta de aplicación no puede borrar), así que solo corren contra un
// PostgreSQL local desechable: BD_URL (la conexión que usa JPAUtil) debe apuntar a localhost o 127.0.0.1 y
// BD_PRUEBA_URL debe declarar esa misma base. Nunca contra Supabase.
class DonacionesT03IT {

    @BeforeAll
    static void verificarEntornoLocalDesechable() {
        Assumptions.assumeTrue(BaseDesechable.permiteEscrituras(System.getenv("BD_URL"), System.getenv("BD_PRUEBA_URL")),
                "Pruebas de escritura T03/S1 omitidas: BD_URL no apunta sin duda a un PostgreSQL local "
                        + "o BD_PRUEBA_URL no declara esa misma base como desechable.");
    }

    @AfterAll
    static void cerrarFabrica() {
        JPAUtil.cerrar();
    }

    private static final java.util.concurrent.atomic.AtomicInteger CONTADOR =
            new java.util.concurrent.atomic.AtomicInteger((int) (System.currentTimeMillis() % 8000) + 1000);

    private Donante crearDonanteAptoDePrueba() {
        Departamento depto = new DepartamentoDAO().listar().getFirst();
        String sufijo = String.format("%04dA", CONTADOR.incrementAndGet() % 10000);
        Donante d = new Donante();
        d.setCedula("999-010195-" + sufijo);
        d.setNombres("Donante Prueba");
        d.setApellidos("Entrega E");
        d.setFechaNacimiento(LocalDate.of(1995, 1, 1));
        d.setSexo(Sexo.M);
        d.setGrupoAbo(GrupoAbo.O);
        d.setFactorRh(FactorRh.NEGATIVO);
        d.setDepartamento(depto);
        return new DonanteDAO().guardar(d);
    }

    @Test
    void t03RegistroAtomicoDeDonacionYUnidades() {
        Donante donante = crearDonanteAptoDePrueba();
        DonacionService servicio = new DonacionService();
        LocalDate hoy = LocalDate.now();

        Donacion guardada = servicio.registrar(
                donante.getId(),
                null,
                hoy,
                Set.of(Componente.GLOBULOS_ROJOS, Componente.PLAQUETAS),
                "Prueba T03 atómica");

        assertNotNull(guardada.getId());
        assertEquals(2, guardada.getUnidades().size());

        List<Donacion> historial = new DonacionDAO().listarPorDonante(donante.getId());
        assertEquals(1, historial.size());
        List<UnidadSanguinea> unidades = historial.getFirst().getUnidades();
        assertEquals(2, unidades.size());

        for (UnidadSanguinea u : unidades) {
            if (u.getComponente() == Componente.GLOBULOS_ROJOS) {
                assertEquals(hoy.plusDays(42), u.getFechaVencimiento());
            } else if (u.getComponente() == Componente.PLAQUETAS) {
                assertEquals(hoy.plusDays(5), u.getFechaVencimiento());
            }
        }
    }

    // La segunda unidad de plasma viola uq_unidad_donacion_componente en PostgreSQL cuando la donación y la
    // unidad de glóbulos rojos ya se insertaron en la misma transacción (IDENTITY inserta en persist()).
    // El servicio no puede llegar a este caso porque usa un EnumSet; por eso se arma la operación en el DAO.
    @Test
    void t03SiLaBaseRechazaUnaUnidadNoQuedaNiLaDonacionNiSusUnidades() {
        Donante donante = crearDonanteAptoDePrueba();
        long donacionesAntes = contar("SELECT COUNT(d) FROM Donacion d");
        long unidadesAntes = contar("SELECT COUNT(u) FROM UnidadSanguinea u");
        Donacion donacion = new Donacion();
        donacion.setFechaDonacion(LocalDate.now());
        donacion.setObservaciones("Prueba T03 reversión");

        RuntimeException error = assertThrows(RuntimeException.class, () -> new DonacionDAO().registrarConBloqueo(
                donante.getId(), null, donacion, (bloqueado, ultimaDonacion) -> {
                    for (Componente componente : List.of(Componente.GLOBULOS_ROJOS, Componente.PLASMA, Componente.PLASMA)) {
                        donacion.agregarUnidad(unidad(bloqueado, componente));
                    }
                }));

        assertEquals("23505", ErrorBaseDatos.sqlState(error));
        assertEquals("uq_unidad_donacion_componente", ErrorBaseDatos.restriccion(error));
        assertInstanceOf(ValidacionException.class, DonacionService.traducir(error));
        Long idDonacion = donacion.getId();
        assertNotNull(idDonacion, "La donación debía llegar a insertarse antes del rechazo.");

        // Con conexiones nuevas: la transacción completa se revirtió.
        assertNull(buscar(Donacion.class, idDonacion));
        assertTrue(new DonacionDAO().listarPorDonante(donante.getId()).isEmpty());
        for (UnidadSanguinea unidad : donacion.getUnidades()) {
            if (unidad.getId() != null) {
                assertNull(buscar(UnidadSanguinea.class, unidad.getId()), "Unidad " + unidad.getComponente());
            }
        }
        assertEquals(donacionesAntes, contar("SELECT COUNT(d) FROM Donacion d"));
        assertEquals(unidadesAntes, contar("SELECT COUNT(u) FROM UnidadSanguinea u"));
    }

    @Test
    void s1RegistrosSimultaneosDelMismoDonanteSoloUnoSeConfirma() throws Exception {
        Donante donante = crearDonanteAptoDePrueba();
        DonacionService servicio = new DonacionService();
        LocalDate hoy = LocalDate.now();

        CountDownLatch listo = new CountDownLatch(2);
        CountDownLatch disparar = new CountDownLatch(1);
        List<Donacion> exitos = Collections.synchronizedList(new ArrayList<>());
        List<Throwable> fallos = Collections.synchronizedList(new ArrayList<>());

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Runnable tarea = () -> {
                listo.countDown();
                try {
                    disparar.await();
                    Donacion d = servicio.registrar(donante.getId(), null, hoy, Set.of(Componente.PLASMA), "S1");
                    exitos.add(d);
                } catch (Throwable t) {
                    fallos.add(t);
                }
            };

            Future<?> f1 = pool.submit(tarea);
            Future<?> f2 = pool.submit(tarea);
            listo.await();
            disparar.countDown();
            f1.get();
            f2.get();
        }

        assertEquals(1, exitos.size(), "Exactamente una transacción debe confirmarse.");
        assertEquals(1, fallos.size(), "La segunda transacción debe rechazarse.");
        assertTrue(fallos.getFirst() instanceof ConflictoException,
                "Se esperaba ConflictoException y llegó: " + fallos.getFirst());

        // Verificar en BD que solo quedó 1 donación y 1 unidad (sin unidades sueltas).
        List<Donacion> historial = new DonacionDAO().listarPorDonante(donante.getId());
        assertEquals(1, historial.size());
        assertEquals(1, historial.getFirst().getUnidades().size());
    }

    private static UnidadSanguinea unidad(Donante donante, Componente componente) {
        UnidadSanguinea unidad = new UnidadSanguinea();
        unidad.setComponente(componente);
        unidad.setGrupoAbo(donante.getGrupoAbo());
        unidad.setFactorRh(donante.getFactorRh());
        unidad.setFechaVencimiento(DonacionService.calcularVencimiento(LocalDate.now(), componente));
        unidad.setDestino(DestinoUnidad.DISPONIBLE);
        return unidad;
    }

    private static long contar(String jpql) {
        EntityManager em = JPAUtil.crearEntityManager();
        try {
            return em.createQuery(jpql, Long.class).getSingleResult();
        } finally {
            em.close();
        }
    }

    private static <T> T buscar(Class<T> tipo, Long id) {
        EntityManager em = JPAUtil.crearEntityManager();
        try {
            return em.find(tipo, id);
        } finally {
            em.close();
        }
    }
}