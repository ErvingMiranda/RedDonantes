package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.model.Campania;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.EstadoCampania;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

// Reglas puras: no necesitan base de datos.
class CampaniaServiceTest {

    // El constructor de Departamento es protegido; una subclase anónima basta para las reglas.
    private static final Departamento DEPARTAMENTO = new Departamento() {
    };

    @Test
    void aceptaUnaCampaniaCompletaEscritaAMano() {
        assertDoesNotThrow(() -> CampaniaService.validar(campaniaValida()));
    }

    @Test
    void aceptaUnaCampaniaDeUnSoloDia() {
        Campania campania = campaniaValida();
        campania.setFechaFin(campania.getFechaInicio());
        assertDoesNotThrow(() -> CampaniaService.validar(campania));
    }

    @Test
    void rechazaFechasInvertidas() {
        Campania campania = campaniaValida();
        campania.setFechaFin(campania.getFechaInicio().minusDays(1));
        assertEquals("La fecha de fin no puede ser anterior a la de inicio.", mensajeDeError(campania));
    }

    @Test
    void rechazaMetaCeroNegativaOVacia() {
        for (Integer meta : new Integer[]{0, -5, null}) {
            Campania campania = campaniaValida();
            campania.setMetaUnidades(meta);
            assertEquals("La meta debe ser un número entero mayor que cero.", mensajeDeError(campania));
        }
    }

    @Test
    void rechazaNombreYLugarEnBlanco() {
        Campania sinNombre = campaniaValida();
        sinNombre.setNombre("   ");
        CampaniaService.normalizar(sinNombre);
        assertEquals("Escriba el nombre de la campaña.", mensajeDeError(sinNombre));

        Campania sinLugar = campaniaValida();
        sinLugar.setLugar("");
        CampaniaService.normalizar(sinLugar);
        assertEquals("Escriba el lugar de la campaña.", mensajeDeError(sinLugar));
    }

    @Test
    void rechazaTextosMasLargosQueSuColumna() {
        Campania nombreLargo = campaniaValida();
        nombreLargo.setNombre("x".repeat(121));
        assertEquals("El nombre no puede pasar de 120 caracteres.", mensajeDeError(nombreLargo));

        Campania lugarLargo = campaniaValida();
        lugarLargo.setLugar("x".repeat(161));
        assertEquals("El lugar no puede pasar de 160 caracteres.", mensajeDeError(lugarLargo));
    }

    @Test
    void exigeDepartamentoFechasYEstado() {
        Campania sinDepartamento = campaniaValida();
        sinDepartamento.setDepartamento(null);
        assertEquals("Elija el departamento.", mensajeDeError(sinDepartamento));

        Campania sinInicio = campaniaValida();
        sinInicio.setFechaInicio(null);
        assertEquals("Elija la fecha de inicio.", mensajeDeError(sinInicio));

        Campania sinFin = campaniaValida();
        sinFin.setFechaFin(null);
        assertEquals("Elija la fecha de fin.", mensajeDeError(sinFin));

        Campania sinEstado = campaniaValida();
        sinEstado.setEstado(null);
        assertEquals("Elija el estado de la campaña.", mensajeDeError(sinEstado));
    }

    @Test
    void aceptaLosCuatroEstadosDelEsquema() {
        for (EstadoCampania estado : EstadoCampania.values()) {
            Campania campania = campaniaValida();
            campania.setEstado(estado);
            assertDoesNotThrow(() -> CampaniaService.validar(campania));
        }
    }

    @Test
    void aceptaAmbasCoordenadasDentroDeRango() {
        Campania campania = campaniaValida();
        campania.setLatitud(new BigDecimal("12.136389"));
        campania.setLongitud(new BigDecimal("-86.251389"));
        assertDoesNotThrow(() -> CampaniaService.validar(campania));
    }

    @Test
    void rechazaUnaSolaCoordenada() {
        Campania soloLatitud = campaniaValida();
        soloLatitud.setLatitud(new BigDecimal("12.136389"));
        assertEquals("La ubicación debe tener latitud y longitud, o ninguna de las dos.", mensajeDeError(soloLatitud));

        Campania soloLongitud = campaniaValida();
        soloLongitud.setLongitud(new BigDecimal("-86.251389"));
        assertEquals("La ubicación debe tener latitud y longitud, o ninguna de las dos.", mensajeDeError(soloLongitud));
    }

    @Test
    void rechazaCoordenadasFueraDeRango() {
        Campania campania = campaniaValida();
        campania.setLatitud(new BigDecimal("90.000001"));
        campania.setLongitud(new BigDecimal("-86.251389"));
        assertEquals("Las coordenadas de la ubicación están fuera de rango.", mensajeDeError(campania));

        campania.setLatitud(new BigDecimal("-90"));
        campania.setLongitud(new BigDecimal("180.5"));
        assertEquals("Las coordenadas de la ubicación están fuera de rango.", mensajeDeError(campania));
    }

    @Test
    void normalizarQuitaLosEspaciosDeLosExtremos() {
        Campania campania = campaniaValida();
        campania.setNombre("  Jornada de prueba  ");
        campania.setLugar(" Parque central ");
        CampaniaService.normalizar(campania);
        assertEquals("Jornada de prueba", campania.getNombre());
        assertEquals("Parque central", campania.getLugar());
    }

    // Si la validación no fuera primero, el error sería de conexión (sin BD_URL) y no de validación.
    @Test
    void guardarValidaAntesDeTocarLaBase() {
        Campania campania = campaniaValida();
        campania.setFechaFin(campania.getFechaInicio().minusDays(3));
        assertThrows(ValidacionException.class, () -> new CampaniaService().guardar(campania));
    }

    private static Campania campaniaValida() {
        Campania campania = new Campania();
        campania.setNombre("Campaña de prueba");
        campania.setLugar("Parque central");
        campania.setDepartamento(DEPARTAMENTO);
        campania.setFechaInicio(LocalDate.of(2026, 12, 5));
        campania.setFechaFin(LocalDate.of(2026, 12, 6));
        campania.setMetaUnidades(40);
        campania.setEstado(EstadoCampania.PLANIFICADA);
        return campania;
    }

    private static String mensajeDeError(Campania campania) {
        return assertThrows(ValidacionException.class, () -> CampaniaService.validar(campania)).getMessage();
    }
}
