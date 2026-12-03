package ni.edu.uam.reddonantes.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import jakarta.persistence.Persistence;
import ni.edu.uam.reddonantes.dao.DepartamentoDAO;
import ni.edu.uam.reddonantes.dao.DonanteDAO;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.Sexo;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Conflicto entre dos operadores que editan el mismo donante, cada uno con su propia sesión.
// Necesita confirmar transacciones (COMMIT), así que corre solo contra una base PostgreSQL local desechable
// (V001–V004 y una cuenta creada con crear_cuenta_app.sql), nunca contra Supabase. Sin BD_PRUEBA_URL se omite.
@EnabledIfEnvironmentVariable(named = "BD_PRUEBA_URL", matches = ".+")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DonantesConflictoIT {

    // Cédula ficticia reservada para esta prueba. La cuenta de aplicación no puede borrar: el donante se
    // reutiliza en cada ejecución y antes de cada prueba vuelve a sus datos base.
    private static final String CEDULA = "999-010101-0002Z";

    private EntityManagerFactory fabrica;
    private DatosDonante base;
    private Long idDonante;

    @BeforeAll
    void abrirFabrica() {
        String url = System.getenv("BD_PRUEBA_URL");
        // Misma guarda que T03: un solo host local exacto y, como parámetros, solo los de TLS (pgjdbc cambia
        // el host real con ?host=, ?PGHOST= o ?service=).
        assertTrue(BaseDesechable.esLocal(url),
                "BD_PRUEBA_URL debe apuntar sin duda a un PostgreSQL local (localhost o 127.0.0.1), no a Supabase.");
        String usuario = System.getenv("BD_PRUEBA_USER");
        assertNotNull(usuario, "Falta BD_PRUEBA_USER (la cuenta creada con crear_cuenta_app.sql).");
        Map<String, Object> propiedades = new HashMap<>();
        propiedades.put("jakarta.persistence.jdbc.url", url);
        propiedades.put("jakarta.persistence.jdbc.user", usuario);
        String clave = System.getenv("BD_PRUEBA_PASSWORD");
        if (clave != null) {
            propiedades.put("jakarta.persistence.jdbc.password", clave);
        }
        // Misma unidad que la aplicación (y la misma validación del esquema), con otra conexión.
        fabrica = Persistence.createEntityManagerFactory("RedDonantesPU", propiedades);

        Departamento departamento = enSesion(em -> new DepartamentoDAO(em).listar().get(0));
        base = new DatosDonante(CEDULA, "Prueba", "Conflicto C1", LocalDate.of(1995, 1, 1), Sexo.F, GrupoAbo.A,
                FactorRh.POSITIVO, departamento, null, null, null, null);
    }

    @AfterAll
    void cerrarFabrica() {
        if (fabrica != null) {
            fabrica.close();
        }
    }

    @BeforeEach
    void dejarDonanteBase() {
        idDonante = enSesion(em -> {
            DonanteService servicio = servicio(em);
            Optional<Donante> existente = new DonanteDAO(em).buscarPorCedula(CEDULA);
            if (existente.isEmpty()) {
                return servicio.registrar(base).getId();
            }
            Donante donante = existente.get();
            if (!DatosDonante.de(donante).equals(base)) {
                servicio.editar(donante, base);
            }
            return donante.getId();
        });
    }

    @Test
    void duplicadoConservaElDiagnosticoSinEscribirLaCedulaEnElLog() {
        var mensajes = new ArrayList<String>();
        var formato = new SimpleFormatter();
        Handler captura = new Handler() {
            @Override public void publish(LogRecord mensaje) { mensajes.add(formato.format(mensaje)); }
            @Override public void flush() { }
            @Override public void close() { }
        };
        Logger raiz = Logger.getLogger("");
        raiz.addHandler(captura);
        try {
            var error = assertThrows(DonanteInvalidoException.class,
                    () -> enSesion(em -> servicio(em).registrar(base)));
            assertEquals("Ya existe un donante con esta cédula.", error.getMessage());
        } finally {
            raiz.removeHandler(captura);
        }
        assertTrue(mensajes.stream().anyMatch(mensaje -> mensaje.contains("23505")));
        assertTrue(mensajes.stream().anyMatch(mensaje -> mensaje.contains("uq_donante_cedula")));
        assertFalse(mensajes.stream().anyMatch(mensaje -> mensaje.contains(CEDULA)));
    }

    @Test
    void guardarDesdeUnaFichaAntiguaDaConflictoSinPisarElPrimerCambio() {
        // Los dos operadores abren la ficha del mismo donante, cada uno en su sesión.
        Donante fichaA = abrirFicha();
        Donante fichaB = abrirFicha();

        // B guarda primero y confirma.
        enSesion(em -> servicio(em).editar(fichaB, conTelefono(base, "8888-0001")));

        // A guarda después desde la ficha que abrió antes del cambio de B.
        ConflictoException error = assertThrows(ConflictoException.class,
                () -> enSesion(em -> servicio(em).editar(fichaA, conApellidos(base, "Cambio de A"))));
        assertTrue(error.getMessage().startsWith("Otro operador modificó este donante"), error.getMessage());

        // En una sesión nueva: queda el cambio de B y no el de A.
        Donante enLaBase = leerDeLaBase();
        assertEquals("8888-0001", enLaBase.getTelefono());
        assertEquals(base.apellidos(), enLaBase.getApellidos());
    }

    @Test
    void fichaRecargadaYGuardadosSeguidosNoDanConflicto() {
        // Tras el aviso, la vista recarga la ficha: con datos actuales, guardar debe funcionar.
        Donante fichaRecargada = abrirFicha();
        Donante guardado = enSesion(em -> servicio(em).editar(fichaRecargada, conTelefono(base, "8888-0002")));

        // Como en la vista: se vuelve a editar desde lo que devolvió el guardado anterior, en otra sesión.
        DatosDonante segundoCambio = conApellidos(conTelefono(base, "8888-0002"), "Conflicto C1 editado");
        enSesion(em -> servicio(em).editar(guardado, segundoCambio));

        Donante enLaBase = leerDeLaBase();
        assertEquals("8888-0002", enLaBase.getTelefono());
        assertEquals("Conflicto C1 editado", enLaBase.getApellidos());
    }

    private Donante abrirFicha() {
        return enSesion(em -> servicio(em).consultarFicha(idDonante).donante());
    }

    private Donante leerDeLaBase() {
        return enSesion(em -> new DonanteDAO(em).buscarPorId(idDonante).orElseThrow());
    }

    // Una sesión = un EntityManager con su transacción, como cada operación de DAOBase en la aplicación.
    // Si la operación lanza una excepción, se revierte y se relanza.
    private <T> T enSesion(Function<EntityManager, T> operacion) {
        EntityManager em = fabrica.createEntityManager();
        EntityTransaction transaccion = em.getTransaction();
        try {
            transaccion.begin();
            T resultado = operacion.apply(em);
            transaccion.commit();
            return resultado;
        } catch (RuntimeException e) {
            if (transaccion.isActive()) {
                transaccion.rollback();
            }
            throw e;
        } finally {
            em.close();
        }
    }

    private static DonanteService servicio(EntityManager em) {
        return new DonanteService(new DonanteDAO(em), new DepartamentoDAO(em));
    }

    private static DatosDonante conTelefono(DatosDonante datos, String telefono) {
        return new DatosDonante(datos.cedula(), datos.nombres(), datos.apellidos(), datos.fechaNacimiento(),
                datos.sexo(), datos.grupoAbo(), datos.factorRh(), datos.departamento(), telefono, datos.correo(),
                datos.impedimentoHasta(), datos.impedimentoMotivo());
    }

    private static DatosDonante conApellidos(DatosDonante datos, String apellidos) {
        return new DatosDonante(datos.cedula(), datos.nombres(), apellidos, datos.fechaNacimiento(),
                datos.sexo(), datos.grupoAbo(), datos.factorRh(), datos.departamento(), datos.telefono(),
                datos.correo(), datos.impedimentoHasta(), datos.impedimentoMotivo());
    }
}
