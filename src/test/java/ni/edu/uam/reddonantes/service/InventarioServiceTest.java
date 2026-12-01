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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventarioServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 1);

    @Test
    void clasificaLaCaducidadEnLosLimitesYConservaLosDiasConSigno() {
        List<Unidad> unidades = List.of(-3, -1, 0, 1, 7, 8).stream()
                .map(dias -> unidad(dias, DestinoUnidad.DISPONIBLE))
                .toList();

        assertEquals(List.of(-3L, -1L, 0L, 1L, 7L, 8L), unidades.stream().map(Unidad::diasRestantes).toList());
        assertEquals(List.of(Caducidad.VENCIDA, Caducidad.VENCIDA, Caducidad.POR_VENCER,
                        Caducidad.POR_VENCER, Caducidad.POR_VENCER, Caducidad.VIGENTE),
                unidades.stream().map(Unidad::caducidad).toList());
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
        return Unidad.paraFecha(new DatosUnidad(1L, Componente.PLASMA, GrupoAbo.O, FactorRh.POSITIVO,
                HOY.plusDays(dias), destino, null), HOY);
    }
}
