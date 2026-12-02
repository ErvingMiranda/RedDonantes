package ni.edu.uam.reddonantes.service;

import jakarta.persistence.EntityManager;
import ni.edu.uam.reddonantes.dao.DepartamentoDAO;
import ni.edu.uam.reddonantes.dao.HospitalDAO;
import ni.edu.uam.reddonantes.dao.JPAUtil;
import ni.edu.uam.reddonantes.model.Campania;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.EstadoCampania;
import ni.edu.uam.reddonantes.model.Hospital;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Integración de la entrega C2. Sin BD_URL se omite entera.
// Las pruebas de lectura sirven contra Supabase. Las de escritura dejan filas que la cuenta de aplicación
// no puede borrar (no tiene DELETE), así que solo corren contra un PostgreSQL local desechable, con la guarda
// de T03 (BaseDesechable): BD_URL apunta sin duda a localhost o 127.0.0.1 y BD_PRUEBA_URL declara esa misma
// base. Nunca contra Supabase.
@EnabledIfEnvironmentVariable(named = "BD_URL", matches = ".+")
class CampaniasHospitalesIT {

    private final CampaniaService campaniaService = new CampaniaService();
    private final HospitalService hospitalService = new HospitalService();

    @AfterAll
    static void cerrarFabrica() {
        JPAUtil.cerrar();
    }

    private static void soloEnBaseDesechable() {
        Assumptions.assumeTrue(BaseDesechable.permiteEscrituras(System.getenv("BD_URL"), System.getenv("BD_PRUEBA_URL")),
                "Prueba de escritura omitida: BD_URL no apunta sin duda a un PostgreSQL local "
                        + "o BD_PRUEBA_URL no declara esa misma base como desechable.");
    }

    // Crear la fábrica ya valida Campania y Hospital contra el esquema (hbm2ddl.auto=validate).
    @Test
    void listaCampaniasYHospitalesConSuDepartamento() {
        List<Campania> campanias = campaniaService.listar();
        List<Hospital> hospitales = hospitalService.listar();

        // S001 carga 3 campañas y 4 hospitales; el departamento debe poder leerse con el EntityManager cerrado.
        assertTrue(campanias.size() >= 3, "Se esperaban al menos las 3 campañas de S001");
        assertTrue(hospitales.size() >= 4, "Se esperaban al menos los 4 hospitales de S001");
        campanias.forEach(campania -> assertNotNull(campania.getDepartamento().getNombre()));
        hospitales.forEach(hospital -> assertNotNull(hospital.getDepartamento().getNombre()));
    }

    @Test
    void creaYEditaUnaCampaniaConservandoSuId() {
        soloEnBaseDesechable();
        Campania nueva = campania("Campaña IT " + System.nanoTime(), 10, 11);
        Long id = campaniaService.guardar(nueva).getId();
        assertNotNull(id);

        Campania editada = buscarCampania(id);
        editada.setMetaUnidades(45);
        editada.setEstado(EstadoCampania.EN_CURSO);
        assertEquals(id, campaniaService.guardar(editada).getId());

        // Se vuelve a leer desde la base, como al reabrir la vista.
        Campania releida = buscarCampania(id);
        assertEquals(45, releida.getMetaUnidades());
        assertEquals(EstadoCampania.EN_CURSO, releida.getEstado());
        assertNull(releida.getLatitud());
    }

    @Test
    void rechazaUnaCampaniaConFechasInvertidasSinGuardarla() {
        soloEnBaseDesechable();
        int antes = campaniaService.listar().size();
        Campania campania = campania("Campaña invertida " + System.nanoTime(), 5, 4);

        assertThrows(ValidacionException.class, () -> campaniaService.guardar(campania));
        assertEquals(antes, campaniaService.listar().size());
    }

    @Test
    void guardaLasCoordenadasDeUnaLocalidadElegida() {
        soloEnBaseDesechable();
        Campania campania = campania("Campaña con coordenadas " + System.nanoTime(), 3, 3);
        campania.setLatitud(new BigDecimal("12.136389"));
        campania.setLongitud(new BigDecimal("-86.251389"));
        Long id = campaniaService.guardar(campania).getId();

        Campania releida = buscarCampania(id);
        assertEquals(0, new BigDecimal("12.136389").compareTo(releida.getLatitud()));
        assertEquals(0, new BigDecimal("-86.251389").compareTo(releida.getLongitud()));
    }

    // Un departamento que no existe lo rechaza PostgreSQL con fk_campania_departamento (o fk_hospital_departamento),
    // y el servicio traduce esa violación al mensaje para el operador sin guardar nada.
    @Test
    void rechazaUnDepartamentoQueNoExiste() throws ReflectiveOperationException {
        soloEnBaseDesechable();
        Departamento inexistente = new Departamento() {
        };
        Field id = Departamento.class.getDeclaredField("id");
        id.setAccessible(true);
        id.set(inexistente, 999_999);
        int antes = campaniaService.listar().size();

        Campania campania = campania("Campaña sin departamento " + System.nanoTime(), 1, 2);
        campania.setDepartamento(inexistente);
        ValidacionException error = assertThrows(ValidacionException.class, () -> campaniaService.guardar(campania));
        assertEquals("El departamento elegido no existe en el catálogo.", error.getMessage());
        assertEquals(antes, campaniaService.listar().size());

        Hospital hospital = hospital("Hospital sin departamento " + System.nanoTime());
        hospital.setDepartamento(inexistente);
        assertThrows(ValidacionException.class, () -> hospitalService.guardar(hospital));
    }

    @Test
    void rechazaNombresDeHospitalDuplicados() {
        soloEnBaseDesechable();
        String nombre = "Hospital IT " + System.nanoTime();
        hospitalService.guardar(hospital(nombre));

        assertThrows(NombreDuplicadoException.class, () -> hospitalService.guardar(hospital(nombre)));
        assertThrows(NombreDuplicadoException.class,
                () -> hospitalService.guardar(hospital(nombre.toUpperCase())));
    }

    // Hospital de demostración A tiene solicitudes en S001: desactivarlo no debe tocarlas.
    @Test
    void desactivarUnHospitalConservaSuIdYSusSolicitudes() {
        soloEnBaseDesechable();
        Hospital hospital = hospitalService.listar().stream()
                .filter(h -> h.getNombre().equals("Hospital de demostración A"))
                .findFirst()
                .orElseThrow();
        long solicitudesAntes = contarSolicitudes(hospital.getId());
        assertTrue(solicitudesAntes > 0);

        hospital.setActivo(false);
        Hospital desactivado = hospitalService.guardar(hospital);
        assertEquals(hospital.getId(), desactivado.getId());
        assertFalse(buscarHospital(hospital.getId()).isActivo());
        assertEquals(solicitudesAntes, contarSolicitudes(hospital.getId()));

        desactivado.setActivo(true);
        hospitalService.guardar(desactivado);
    }

    @Test
    void unaFichaAntiguaNoSobrescribeLaMetaDeCampania() {
        soloEnBaseDesechable();
        Campania primera = campaniaService.guardar(campania("Campaña compartida " + System.nanoTime(), 1, 2));
        Campania segunda = buscarCampania(primera.getId());
        primera.setMetaUnidades(45);
        campaniaService.guardar(primera);
        segunda.setLugar("Otro lugar");

        assertThrows(ConflictoException.class, () -> campaniaService.guardar(segunda));
        assertEquals(45, buscarCampania(primera.getId()).getMetaUnidades());
    }

    @Test
    void unaFichaAntiguaNoReactivaUnHospital() {
        soloEnBaseDesechable();
        Hospital primero = hospitalService.guardar(hospital("Hospital compartido " + System.nanoTime()));
        Hospital segundo = buscarHospital(primero.getId());
        primero.setActivo(false);
        hospitalService.guardar(primero);
        segundo.setTelefono("88888888");

        assertThrows(ConflictoException.class, () -> hospitalService.guardar(segundo));
        assertFalse(buscarHospital(primero.getId()).isActivo());
    }

    @Test
    void laBaseRechazaDosAltasQueYaHabianComprobadoElNombre() {
        soloEnBaseDesechable();
        HospitalDAO dao = new HospitalDAO();
        String nombre = "Hospital simultáneo " + System.nanoTime();
        String variante = nombre.toUpperCase(java.util.Locale.ROOT);
        assertFalse(dao.existeNombre(nombre, null));
        assertFalse(dao.existeNombre(variante, null));
        dao.guardar(hospital(nombre));
        RuntimeException rechazo = assertThrows(RuntimeException.class, () -> dao.guardar(hospital(variante)));
        assertTrue(HospitalService.traducir(rechazo) instanceof NombreDuplicadoException);
    }

    @Test
    void unaEdicionDesdeSqlTambienInvalidaLaFichaAbierta() {
        soloEnBaseDesechable();
        Hospital abierto = hospitalService.guardar(hospital("Hospital SQL " + System.nanoTime()));
        try (EntityManager em = JPAUtil.crearEntityManager()) {
            em.getTransaction().begin();
            em.createNativeQuery("UPDATE banco_sangre.hospital SET activo = false WHERE id = ?1")
                    .setParameter(1, abierto.getId()).executeUpdate();
            em.getTransaction().commit();
        }
        abierto.setTelefono("88888888");
        assertThrows(ConflictoException.class, () -> hospitalService.guardar(abierto));
        assertFalse(buscarHospital(abierto.getId()).isActivo());
    }

    private static Departamento primerDepartamento() {
        return new DepartamentoDAO().listar().get(0);
    }

    private static Campania campania(String nombre, int diasHastaInicio, int diasHastaFin) {
        Campania campania = new Campania();
        campania.setNombre(nombre);
        campania.setLugar("Lugar escrito a mano");
        campania.setDepartamento(primerDepartamento());
        campania.setFechaInicio(LocalDate.now().plusDays(diasHastaInicio));
        campania.setFechaFin(LocalDate.now().plusDays(diasHastaFin));
        campania.setMetaUnidades(30);
        campania.setEstado(EstadoCampania.PLANIFICADA);
        return campania;
    }

    private static Hospital hospital(String nombre) {
        Hospital hospital = new Hospital();
        hospital.setNombre(nombre);
        hospital.setDepartamento(primerDepartamento());
        return hospital;
    }

    private Campania buscarCampania(Long id) {
        return campaniaService.listar().stream().filter(c -> c.getId().equals(id)).findFirst().orElseThrow();
    }

    private Hospital buscarHospital(Long id) {
        return hospitalService.listar().stream().filter(h -> h.getId().equals(id)).findFirst().orElseThrow();
    }

    private static long contarSolicitudes(Long idHospital) {
        EntityManager em = JPAUtil.crearEntityManager();
        try {
            Number total = (Number) em.createNativeQuery("SELECT count(*) FROM banco_sangre.solicitud WHERE hospital_id = ?1")
                    .setParameter(1, idHospital)
                    .getSingleResult();
            return total.longValue();
        } finally {
            em.close();
        }
    }
}
