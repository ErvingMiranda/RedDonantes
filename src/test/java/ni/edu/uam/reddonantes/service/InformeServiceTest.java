package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.DonacionDAO;
import ni.edu.uam.reddonantes.dao.DonanteDAO;
import ni.edu.uam.reddonantes.dao.UnidadSanguineaDAO;
import ni.edu.uam.reddonantes.dao.UnidadSanguineaDAO.DatosUnidad;
import ni.edu.uam.reddonantes.informes.FilaUnidadInforme;
import ni.edu.uam.reddonantes.informes.InformeException;
import ni.edu.uam.reddonantes.informes.MarcaInformes;
import ni.edu.uam.reddonantes.informes.MotorInformes;
import ni.edu.uam.reddonantes.informes.TextoInforme;
import ni.edu.uam.reddonantes.model.Campania;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.DestinoUnidad;
import ni.edu.uam.reddonantes.model.Donacion;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.UnidadSanguinea;
import ni.edu.uam.reddonantes.service.InformeService.FiltroInventario;
import ni.edu.uam.reddonantes.service.InformeService.InformePreparado;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InformeServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 1);
    private static final Clock RELOJ = Clock.fixed(
            ZonedDateTime.of(2026, 12, 1, 15, 30, 45, 0, ZoneId.of("America/Managua")).toInstant(),
            ZoneId.of("America/Managua"));
    // Una sola instancia: cada plantilla se compila una vez para toda la clase.
    private static final MotorQueAnota MOTOR = new MotorQueAnota();

    private final DonantesFalsos donantes = new DonantesFalsos();
    private final DonacionesFalsas donaciones = new DonacionesFalsas();
    private final UnidadesFalsas unidades = new UnidadesFalsas();
    private final InformeService servicio = new InformeService(donantes, donaciones, unidades, MOTOR, RELOJ);

    @Test
    void losTresInformesUsanLaFechaCivilDeManaguaAunqueElRelojLlegueEnUtc() {
        var relojUtc = Clock.fixed(Instant.parse("2026-12-02T02:00:00Z"), ZoneOffset.UTC);
        var informes = new InformeService(donantes, donaciones, unidades, MOTOR, relojUtc);
        var donante = donante(7L, "María", "Prueba", GrupoAbo.O, FactorRh.NEGATIVO, true);
        donantes.agregar(donante);
        donaciones.agregar(donacion(20L, donante, HOY.minusDays(1), null, null,
                unidad(30L, Componente.GLOBULOS_ROJOS)));
        unidades.respuesta = List.of(new DatosUnidad(30L, Componente.GLOBULOS_ROJOS, GrupoAbo.O, FactorRh.NEGATIVO,
                HOY, DestinoUnidad.DISPONIBLE, null));

        informes.prepararCarnet(7L);
        assertEquals(HOY, MOTOR.parametros.get("P_FECHA_EMISION"));
        informes.prepararConstancia(20L);
        assertEquals(HOY, MOTOR.parametros.get("P_FECHA_EMISION"));
        informes.prepararInventario(new FiltroInventario(HOY, HOY, null, null, null));
        assertEquals(HOY, MOTOR.parametros.get("P_FECHA_CORTE"));
        assertEquals(HOY.atTime(20, 0), MOTOR.parametros.get("P_GENERADO_EN"));
        assertEquals("Por vencer", MOTOR.filasInventario().getFirst().getCaducidad());
    }

    @Test
    void elCarnetSaleDelDonanteSeleccionadoConLaFechaDeEmisionDelReloj() {
        donantes.agregar(donante(7L, "María José", "Pérez Ñurinda", GrupoAbo.O, FactorRh.NEGATIVO, true));
        donantes.agregar(donante(8L, "Ana", "Prueba", GrupoAbo.A, FactorRh.POSITIVO, true));

        InformePreparado carnet = servicio.prepararCarnet(7L);
        assertEquals("carnet-donante-7.pdf", carnet.nombreSugerido());
        assertEquals(1, carnet.registros());
        assertTrue(TextoInforme.esPdfConDejaVu(carnet.pdf()));
        assertEquals(7L, MOTOR.parametros.get("P_ID_DONANTE"));
        assertEquals(HOY, MOTOR.parametros.get("P_FECHA_EMISION"));
        assertTrue(MOTOR.texto.contains("María José Pérez Ñurinda"));
        assertTrue(MOTOR.texto.contains("O−"));
        assertTrue(MOTOR.texto.contains("Managua"));
        assertFalse(MOTOR.texto.contains("Ana Prueba"));
    }

    @Test
    void elCarnetRechazaIdsInvalidosInexistentesYDonantesDeBaja() {
        donantes.agregar(donante(9L, "Luis", "De Baja", GrupoAbo.B, FactorRh.POSITIVO, false));
        assertEquals("Seleccione un donante guardado para generar su carnet.",
                assertThrows(ValidacionException.class, () -> servicio.prepararCarnet(null)).getMessage());
        assertThrows(ValidacionException.class, () -> servicio.prepararCarnet(0L));
        assertTrue(assertThrows(ValidacionException.class, () -> servicio.prepararCarnet(404L))
                .getMessage().contains("N.º 404 ya no existe"));
        assertTrue(assertThrows(ValidacionException.class, () -> servicio.prepararCarnet(9L))
                .getMessage().contains("dado de baja"));
    }

    @Test
    void laConstanciaDistingueDosDonacionesDelMismoDonanteYUsaLaFechaDelRegistro() {
        Donante maria = donante(7L, "María José", "Pérez Ñurinda", GrupoAbo.O, FactorRh.NEGATIVO, true);
        Campania campania = new Campania();
        campania.setNombre("Jornada de donación en León");
        donaciones.agregar(donacion(20L, maria, LocalDate.of(2026, 7, 15), null, "Primera donación",
                unidad(30L, Componente.PLASMA)));
        donaciones.agregar(donacion(21L, maria, LocalDate.of(2026, 11, 28), campania, null,
                unidad(33L, Componente.PLASMA), unidad(32L, Componente.GLOBULOS_ROJOS)));

        InformePreparado segunda = servicio.prepararConstancia(21L);
        assertEquals("constancia-donacion-21.pdf", segunda.nombreSugerido());
        assertEquals(21L, MOTOR.parametros.get("P_ID_DONACION"));
        assertTrue(MOTOR.texto.contains("realizó una donación de sangre el 28/11/2026"));
        assertTrue(MOTOR.texto.contains("2 · Glóbulos rojos (U-032), Plasma (U-033)"));
        assertTrue(MOTOR.texto.contains("Jornada de donación en León"));
        assertTrue(MOTOR.texto.contains("Fecha de emisión\n01/12/2026"));
        assertFalse(MOTOR.texto.contains("15/07/2026"));

        servicio.prepararConstancia(20L);
        assertTrue(MOTOR.texto.contains("realizó una donación de sangre el 15/07/2026"));
        assertTrue(MOTOR.texto.contains("1 · Plasma (U-030)"));
        assertTrue(MOTOR.texto.contains("Sin campaña"));
        assertTrue(MOTOR.texto.contains("Primera donación"));
        assertFalse(MOTOR.texto.contains("28/11/2026"));
    }

    @Test
    void laConstanciaRechazaNumerosInvalidosEInexistentes() {
        assertEquals("No existe la donación N.º 99.",
                assertThrows(ValidacionException.class, () -> servicio.prepararConstancia(99L)).getMessage());
        assertThrows(ValidacionException.class, () -> servicio.prepararConstancia(null));
        assertThrows(ValidacionException.class, () -> servicio.prepararConstancia(-3L));

        assertEquals(12L, InformeService.leerNumeroDonacion(" 12 "));
        for (String invalido : new String[]{null, "", "   ", "0", "-4", "12a", "1.5", "D-012", "9".repeat(19)}) {
            assertThrows(ValidacionException.class, () -> InformeService.leerNumeroDonacion(invalido), invalido);
        }
    }

    @Test
    void elInventarioValidaElRangoAntesDeConsultar() {
        assertTrue(assertThrows(ValidacionException.class, () -> servicio.prepararInventario(
                new FiltroInventario(HOY.plusDays(3), HOY, null, null, null))).getMessage().contains("posterior"));
        assertThrows(ValidacionException.class, () -> servicio.prepararInventario(
                new FiltroInventario(null, HOY, null, null, null)));
        assertThrows(ValidacionException.class, () -> servicio.prepararInventario(
                new FiltroInventario(HOY, HOY, null, GrupoAbo.O, null)));
        assertEquals(0, unidades.consultas.size());
    }

    @Test
    void elInventarioPasaLosFiltrosAlDaoYClasificaConLaFechaDeCorte() {
        unidades.respuesta = List.of(
                datos(5L, Componente.PLASMA, -1),
                datos(3L, Componente.GLOBULOS_ROJOS, 7),
                datos(4L, Componente.GLOBULOS_ROJOS, 0),
                datos(2L, Componente.PLAQUETAS, 8),
                datos(1L, Componente.GLOBULOS_ROJOS, 0));

        InformePreparado informe = servicio.prepararInventario(
                new FiltroInventario(HOY.minusDays(2), HOY.plusDays(10), null, GrupoAbo.O, FactorRh.NEGATIVO));
        assertEquals(Arrays.asList(HOY.minusDays(2), HOY.plusDays(10), null, GrupoAbo.O, FactorRh.NEGATIVO),
                unidades.consultas.get(0));
        assertEquals("unidades-por-vencer-2026-11-29-al-2026-12-11.pdf", informe.nombreSugerido());
        assertEquals(5, informe.registros());
        assertEquals(HOY, MOTOR.parametros.get("P_FECHA_CORTE"));
        assertEquals(HOY.atTime(15, 30), MOTOR.parametros.get("P_GENERADO_EN"));
        assertNull(MOTOR.parametros.get("P_COMPONENTE"));
        assertEquals("O−", MOTOR.parametros.get("P_GRUPO"));

        List<FilaUnidadInforme> filas = MOTOR.filasInventario();
        assertEquals(List.of("U-001", "U-004", "U-003", "U-005", "U-002"),
                filas.stream().map(FilaUnidadInforme::getCodigo).toList());
        FilaUnidadInforme venceHoy = filas.get(0);
        assertEquals(0, venceHoy.getDiasRestantes());
        assertEquals("Por vencer", venceHoy.getCaducidad());
        assertTrue(venceHoy.getElegible());
        FilaUnidadInforme vencida = filas.get(3);
        assertEquals("Vencida", vencida.getCaducidad());
        assertTrue(vencida.getVencida());
        assertFalse(vencida.getElegible());
        assertEquals("Vigente", filas.get(4).getCaducidad());
        assertTrue(MOTOR.texto.contains("Total: 5 unidades disponibles"));
        assertTrue(MOTOR.texto.contains("4 elegibles · 3 por vencer · 1 vencida sin descartar"));
        assertTrue(MOTOR.texto.contains("Fecha de corte: 01/12/2026"));
        assertTrue(MOTOR.texto.contains("Por vencer: plaquetas 2 días, glóbulos rojos 7, plasma 30"));
    }

    @Test
    void unInventarioVacioTambienSeGeneraConSuAviso() {
        InformePreparado vacio = servicio.prepararInventario(
                new FiltroInventario(HOY, HOY.plusDays(7), Componente.PLAQUETAS, null, null));
        assertEquals(0, vacio.registros());
        assertEquals("Plaquetas", MOTOR.parametros.get("P_COMPONENTE"));
        assertTrue(MOTOR.texto.contains("No hay unidades disponibles que venzan en el rango y con los filtros elegidos."));
        assertTrue(TextoInforme.esPdfConDejaVu(vacio.pdf()));
    }

    @Test
    void unFalloDeJasperLlegaComoServicioExceptionConMensajeParaElOperador() {
        InformeService conFallo = new InformeService(donantes, donaciones, unidades,
                new MotorInformes(new MarcaInformes(null, Duration.ofSeconds(1))) {
                    @Override
                    public byte[] generarPdf(Plantilla plantilla, Map<String, Object> parametros, Collection<?> filas) {
                        throw new InformeException("No se pudo generar el PDF «" + plantilla.titulo() + "».", null);
                    }
                }, RELOJ);
        ServicioException error = assertThrows(ServicioException.class, () -> conFallo.prepararInventario(
                new FiltroInventario(HOY, HOY, null, null, null)));
        assertFalse(error.isSinConexion());
        assertTrue(error.getMessage().startsWith("No se pudo generar el PDF «Unidades próximas a vencer»."));
    }

    @Test
    void guardaConExtensionPdfReemplazaSinDejarTemporalesYAvisaSiNoPuedeEscribir(@TempDir Path carpeta)
            throws IOException {
        InformePreparado informe = new InformePreparado("x.pdf", "%PDF-1.4 prueba".getBytes(), 0, "Prueba");
        Path guardado = servicio.guardar(informe, carpeta.resolve("informe"));
        assertEquals(carpeta.resolve("informe.pdf"), guardado);
        assertArrayEquals(informe.pdf(), Files.readAllBytes(guardado));

        InformePreparado otro = new InformePreparado("x.pdf", "%PDF-1.4 otro".getBytes(), 0, "Prueba");
        servicio.guardar(otro, carpeta.resolve("informe.PDF"));
        assertArrayEquals(otro.pdf(), Files.readAllBytes(carpeta.resolve("informe.PDF")));
        try (var archivos = Files.list(carpeta)) {
            assertTrue(archivos.noneMatch(archivo -> archivo.getFileName().toString().endsWith(".tmp")));
        }

        Path sinCarpeta = carpeta.resolve("no-existe").resolve("informe.pdf");
        ServicioException error = assertThrows(ServicioException.class, () -> servicio.guardar(informe, sinCarpeta));
        assertTrue(error.getMessage().contains("informe.pdf"));
        assertFalse(Files.exists(sinCarpeta));
    }

    private static Donante donante(long id, String nombres, String apellidos, GrupoAbo grupo, FactorRh factor,
                                   boolean activo) {
        Donante donante = new Donante() {
            @Override
            public Long getId() {
                return id;
            }
        };
        donante.setNombres(nombres);
        donante.setApellidos(apellidos);
        donante.setCedula("001-150390-000" + (id % 10) + "A");
        donante.setGrupoAbo(grupo);
        donante.setFactorRh(factor);
        donante.setDepartamento(new Departamento() {
            @Override
            public String getNombre() {
                return "Managua";
            }
        });
        if (!activo) {
            donante.darDeBaja(HOY.minusDays(10), "Prueba");
        }
        return donante;
    }

    private static Donacion donacion(long id, Donante donante, LocalDate fecha, Campania campania,
                                     String observaciones, UnidadSanguinea... unidades) {
        Donacion donacion = new Donacion() {
            @Override
            public Long getId() {
                return id;
            }
        };
        donacion.setDonante(donante);
        donacion.setFechaDonacion(fecha);
        donacion.setCampania(campania);
        donacion.setObservaciones(observaciones);
        for (UnidadSanguinea unidad : unidades) {
            donacion.agregarUnidad(unidad);
        }
        return donacion;
    }

    private static UnidadSanguinea unidad(long id, Componente componente) {
        UnidadSanguinea unidad = new UnidadSanguinea() {
            @Override
            public Long getId() {
                return id;
            }
        };
        unidad.setComponente(componente);
        return unidad;
    }

    private static DatosUnidad datos(long id, Componente componente, int dias) {
        return new DatosUnidad(id, componente, GrupoAbo.O, FactorRh.NEGATIVO, HOY.plusDays(dias),
                DestinoUnidad.DISPONIBLE, null);
    }

    private static final class DonantesFalsos extends DonanteDAO {
        private final Map<Long, Donante> donantes = new HashMap<>();

        void agregar(Donante donante) {
            donantes.put(donante.getId(), donante);
        }

        @Override
        public Optional<Donante> buscarPorId(Long id) {
            return Optional.ofNullable(donantes.get(id));
        }
    }

    private static final class DonacionesFalsas extends DonacionDAO {
        private final Map<Long, Donacion> donaciones = new HashMap<>();

        void agregar(Donacion donacion) {
            donaciones.put(donacion.getId(), donacion);
        }

        @Override
        public Optional<Donacion> buscarConDetalle(Long id) {
            return Optional.ofNullable(donaciones.get(id));
        }
    }

    private static final class UnidadesFalsas extends UnidadSanguineaDAO {
        final List<List<Object>> consultas = new ArrayList<>();
        List<DatosUnidad> respuesta = List.of();

        @Override
        public List<DatosUnidad> listarDisponiblesPorVencimiento(LocalDate desde, LocalDate hasta, Componente componente,
                                                                GrupoAbo grupoAbo, FactorRh factorRh) {
            consultas.add(Arrays.asList(desde, hasta, componente, grupoAbo, factorRh));
            return respuesta;
        }
    }
}
