package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.UnidadSanguineaDAO.DatosUnidad;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.DestinoUnidad;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.service.InventarioService.Caducidad;
import ni.edu.uam.reddonantes.service.InventarioService.Unidad;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventarioServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 1);

    @Test
    void clasificaLaCaducidadEnLosLimitesYConservaLosDiasConSigno() {
        List<Unidad> unidades = List.of(-3, -1, 0, 1, 7, 8).stream()
                .map(dias -> unidad(Componente.GLOBULOS_ROJOS, dias, DestinoUnidad.DISPONIBLE))
                .toList();

        assertEquals(List.of(-3L, -1L, 0L, 1L, 7L, 8L), unidades.stream().map(Unidad::diasRestantes).toList());
        assertEquals(List.of(Caducidad.VENCIDA, Caducidad.VENCIDA, Caducidad.POR_VENCER,
                        Caducidad.POR_VENCER, Caducidad.POR_VENCER, Caducidad.VIGENTE),
                unidades.stream().map(Unidad::caducidad).toList());
    }

    @Test
    void elAvisoPorVencerEsDeDosDiasEnPlaquetasSieteEnGlobulosRojosYTreintaEnPlasma() {
        assertEquals(Caducidad.POR_VENCER, unidad(Componente.PLAQUETAS, 2, DestinoUnidad.DISPONIBLE).caducidad());
        assertEquals(Caducidad.VIGENTE, unidad(Componente.PLAQUETAS, 3, DestinoUnidad.DISPONIBLE).caducidad());
        assertEquals(Caducidad.POR_VENCER, unidad(Componente.GLOBULOS_ROJOS, 7, DestinoUnidad.DISPONIBLE).caducidad());
        assertEquals(Caducidad.VIGENTE, unidad(Componente.GLOBULOS_ROJOS, 8, DestinoUnidad.DISPONIBLE).caducidad());
        assertEquals(Caducidad.POR_VENCER, unidad(Componente.PLASMA, 30, DestinoUnidad.DISPONIBLE).caducidad());
        assertEquals(Caducidad.VIGENTE, unidad(Componente.PLASMA, 31, DestinoUnidad.DISPONIBLE).caducidad());
    }

    @Test
    void losFinesDeAvisoSalenDeLaMismaReglaYElGeneralEsElMasAmplio() {
        assertEquals(HOY.plusDays(2), InventarioService.finAvisoVencimiento(Componente.PLAQUETAS, HOY));
        assertEquals(HOY.plusDays(7), InventarioService.finAvisoVencimiento(Componente.GLOBULOS_ROJOS, HOY));
        assertEquals(HOY.plusDays(30), InventarioService.finAvisoVencimiento(Componente.PLASMA, HOY));
        assertEquals(HOY.plusDays(30), InventarioService.finAvisoVencimiento(HOY));
        assertEquals(Map.of(Componente.PLAQUETAS, HOY.plusDays(2), Componente.GLOBULOS_ROJOS, HOY.plusDays(7),
                Componente.PLASMA, HOY.plusDays(30)), InventarioService.finesAvisoVencimiento(HOY));
    }

    @Test
    void soloEsElegibleUnaDisponibleQueVenceHoyODespues() {
        assertFalse(unidad(-1, DestinoUnidad.DISPONIBLE).elegible());
        assertTrue(unidad(0, DestinoUnidad.DISPONIBLE).elegible());
        assertTrue(unidad(8, DestinoUnidad.DISPONIBLE).elegible());
        assertFalse(unidad(2, DestinoUnidad.ASIGNADA).elegible());
        assertFalse(unidad(2, DestinoUnidad.DESCARTADA).elegible());
    }

    @Test
    void validaYRecortaElMotivoSegunElLimiteDePostgresql() {
        assertThrows(ValidacionException.class, () -> InventarioService.validarMotivo(null));
        assertThrows(ValidacionException.class, () -> InventarioService.validarMotivo(""));
        assertThrows(ValidacionException.class, () -> InventarioService.validarMotivo(" \t\u00a0 "));
        assertEquals("Bolsa dañada", InventarioService.validarMotivo("  Bolsa dañada  "));
        assertEquals("ñ".repeat(200), InventarioService.validarMotivo("ñ".repeat(200)));
        assertEquals("📦".repeat(200), InventarioService.validarMotivo("📦".repeat(200)));
        assertThrows(ValidacionException.class, () -> InventarioService.validarMotivo("a".repeat(201)));
    }

    private static Unidad unidad(long dias, DestinoUnidad destino) {
        return unidad(Componente.PLASMA, dias, destino);
    }

    private static Unidad unidad(Componente componente, long dias, DestinoUnidad destino) {
        return Unidad.paraFecha(new DatosUnidad(1L, componente, GrupoAbo.O, FactorRh.POSITIVO,
                HOY.plusDays(dias), destino, null), HOY);
    }
}
