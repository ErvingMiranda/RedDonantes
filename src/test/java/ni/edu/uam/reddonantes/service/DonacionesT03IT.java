package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.DepartamentoDAO;
import ni.edu.uam.reddonantes.dao.DonacionDAO;
import ni.edu.uam.reddonantes.dao.DonanteDAO;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.Donacion;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.Sexo;
import ni.edu.uam.reddonantes.model.UnidadSanguinea;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DonacionesT03IT {

    @BeforeAll
    static void verificarEntornoLocalDesechable() {
        String url = System.getenv("BD_URL");
        Assumptions.assumeTrue(url != null && (url.contains("localhost") || url.contains("127.0.0.1")),
                "Pruebas de escritura T03/S1 omitidas: BD_URL no apunta a una base local desechable.");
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
}