package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.Sexo;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DonacionServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 1);

    private Donante donanteBase(Sexo sexo, LocalDate nacimiento) {
        Donante d = new Donante();
        d.setCedula("001-010190-0001A");
        d.setNombres("Prueba");
        d.setApellidos("Unitaria");
        d.setSexo(sexo);
        d.setFechaNacimiento(nacimiento);
        d.setGrupoAbo(GrupoAbo.O);
        d.setFactorRh(FactorRh.POSITIVO);
        return d;
    }

    @Test
    void donanteActivoSinHistorialEsApto() {
        Donante d = donanteBase(Sexo.F, LocalDate.of(1995, 5, 10));
        Aptitud aptitud = DonacionService.evaluarAptitud(d, null, HOY);
        assertEquals(Aptitud.Estado.APTO, aptitud.estado());
    }

    @Test
    void donanteInactivoNoEsApto() {
        Donante d = donanteBase(Sexo.M, LocalDate.of(1990, 1, 1));
        d.darDeBaja(HOY.minusDays(5), "Baja de prueba");
        Aptitud aptitud = DonacionService.evaluarAptitud(d, null, HOY);
        assertEquals(Aptitud.Estado.NO_APTO, aptitud.estado());
        assertTrue(aptitud.detalle().contains("inactivo"));
    }

    @Test
    void impedimentoTemporalVigenteBloqueaHastaDiaSiguiente() {
        Donante d = donanteBase(Sexo.M, LocalDate.of(1990, 1, 1));
        d.setImpedimentoHasta(HOY);
        d.setImpedimentoMotivo("Viaje reciente");

        assertEquals(Aptitud.Estado.NO_APTO, DonacionService.evaluarAptitud(d, null, HOY).estado());
        assertEquals(Aptitud.Estado.APTO, DonacionService.evaluarAptitud(d, null, HOY.plusDays(1)).estado());
    }

    @Test
    void rangoDeEdadSimuladoEntre18Y65() {
        Donante menor = donanteBase(Sexo.F, HOY.minusYears(17));
        Donante justo18 = donanteBase(Sexo.F, HOY.minusYears(18));
        Donante justo65 = donanteBase(Sexo.M, HOY.minusYears(65));
        Donante mayor66 = donanteBase(Sexo.M, HOY.minusYears(66));

        assertEquals(Aptitud.Estado.NO_APTO, DonacionService.evaluarAptitud(menor, null, HOY).estado());
        assertEquals(Aptitud.Estado.APTO, DonacionService.evaluarAptitud(justo18, null, HOY).estado());
        assertEquals(Aptitud.Estado.APTO, DonacionService.evaluarAptitud(justo65, null, HOY).estado());
        assertEquals(Aptitud.Estado.NO_APTO, DonacionService.evaluarAptitud(mayor66, null, HOY).estado());
    }

    @Test
    void intervaloDeTresMesesParaHombresYCuatroParaMujeres() {
        Donante hombre = donanteBase(Sexo.M, LocalDate.of(1992, 3, 15));
        Donante mujer = donanteBase(Sexo.F, LocalDate.of(1992, 3, 15));
        LocalDate haceTresMeses = HOY.minusMonths(3);

        assertEquals(Aptitud.Estado.APTO, DonacionService.evaluarAptitud(hombre, haceTresMeses, HOY).estado());
        assertEquals(Aptitud.Estado.NO_APTO, DonacionService.evaluarAptitud(mujer, haceTresMeses, HOY).estado());
        assertEquals(Aptitud.Estado.APTO, DonacionService.evaluarAptitud(mujer, HOY.minusMonths(4), HOY).estado());
    }

    @Test
    void calculoDeVencimientoPorComponente() {
        assertEquals(HOY.plusDays(42), DonacionService.calcularVencimiento(HOY, Componente.GLOBULOS_ROJOS));
        assertEquals(HOY.plusDays(365), DonacionService.calcularVencimiento(HOY, Componente.PLASMA));
        assertEquals(HOY.plusDays(5), DonacionService.calcularVencimiento(HOY, Componente.PLAQUETAS));
    }

    @Test
    void rechazaEntradasInvalidasAntesDeTocarBaseDeDatos() {
        DonacionService servicio = new DonacionService();

        assertThrows(ValidacionException.class,
                () -> servicio.registrar(null, null, HOY, Set.of(Componente.PLASMA), null));
        assertThrows(ValidacionException.class,
                () -> servicio.registrar(1L, null, LocalDate.now().plusDays(1), Set.of(Componente.PLASMA), null));
        assertThrows(ValidacionException.class,
                () -> servicio.registrar(1L, null, HOY, Set.of(), null));
    }
}