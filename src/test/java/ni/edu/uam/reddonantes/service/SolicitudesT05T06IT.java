package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.JPAUtil;
import ni.edu.uam.reddonantes.dao.SolicitudDAO.UnidadAsignada;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.EstadoSolicitud;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.PrioridadSolicitud;
import ni.edu.uam.reddonantes.model.Sexo;
import ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.Estado;
import ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.Hospital;
import ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.Saldo;
import ni.edu.uam.reddonantes.service.SolicitudService.Candidato;
import ni.edu.uam.reddonantes.service.SolicitudService.DetalleSolicitud;
import ni.edu.uam.reddonantes.service.SolicitudService.NuevaSolicitud;
import ni.edu.uam.reddonantes.service.SolicitudService.ResultadoAsignacion;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static ni.edu.uam.reddonantes.model.Componente.GLOBULOS_ROJOS;
import static ni.edu.uam.reddonantes.model.Componente.PLAQUETAS;
import static ni.edu.uam.reddonantes.model.Componente.PLASMA;
import static ni.edu.uam.reddonantes.model.FactorRh.NEGATIVO;
import static ni.edu.uam.reddonantes.model.FactorRh.POSITIVO;
import static ni.edu.uam.reddonantes.model.GrupoAbo.A;
import static ni.edu.uam.reddonantes.model.GrupoAbo.AB;
import static ni.edu.uam.reddonantes.model.GrupoAbo.B;
import static ni.edu.uam.reddonantes.model.GrupoAbo.O;
import static ni.edu.uam.reddonantes.model.PrioridadSolicitud.NORMAL;
import static ni.edu.uam.reddonantes.model.PrioridadSolicitud.URGENTE;
import static ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.abrir;
import static ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.comprobarSinCambios;
import static ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.crearDonacion;
import static ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.crearDonante;
import static ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.crearUnidad;
import static ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.estado;
import static ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.hoy;
import static ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.registrar;
import static ni.edu.uam.reddonantes.service.DatosPruebaSolicitudes.saldo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

// T05 y T06 contra PostgreSQL desechable, con la cuenta de aplicación y el servicio real.
class SolicitudesT05T06IT {

    private final SolicitudService servicio = new SolicitudService();

    @BeforeAll
    static void verificarBaseDesechable() {
        assumeTrue(DatosPruebaSolicitudes.baseDesechable(),
                "F2 requiere BD_URL y BD_PRUEBA_URL hacia la misma base local desechable.");
        // Valida el mapeo (hbm2ddl validate) antes de las pruebas.
        new SolicitudService().listar();
    }

    @AfterAll
    static void cerrarFabrica() {
        JPAUtil.cerrar();
    }

    @Test
    void t05RegistraUnaSolicitudDeTresYLaAtiendeConUnaYLuegoConDos() throws SQLException {
        LocalDate hoy = hoy();
        long solicitud = registrar(servicio, GLOBULOS_ROJOS, O, NEGATIVO, 3, URGENTE);
        long u1 = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy.plusDays(10));
        long u2 = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy.plusDays(20));
        long u3 = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy.plusDays(30));

        try (Connection sesion = abrir()) {
            DetalleSolicitud inicial = servicio.consultarDetalle(solicitud);
            assertEquals(EstadoSolicitud.PENDIENTE, inicial.solicitud().estado());
            assertEquals(3, inicial.solicitud().saldo());
            assertTrue(idsPropuestos(inicial).containsAll(List.of(u1, u2, u3)));
            assertEquals(new Saldo(0, 3, "PENDIENTE"), saldo(sesion, solicitud));

            ResultadoAsignacion primera = servicio.asignar(solicitud, List.of(u1));
            assertEquals(new ResultadoAsignacion(solicitud, 1, 2), primera);
            assertEquals(new Saldo(1, 2, "PARCIAL"), saldo(sesion, solicitud));
            Estado asignada = estado(sesion, u1);
            assertEquals("ASIGNADA", asignada.destino());
            assertEquals(solicitud, asignada.solicitudId());
            assertNotNull(asignada.fechaAsignacion());

            // Pedir más de lo que falta se rechaza sin tocar nada.
            Saldo parcial = saldo(sesion, solicitud);
            long u4 = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy.plusDays(40));
            ConflictoException exceso = assertThrows(ConflictoException.class,
                    () -> servicio.asignar(solicitud, List.of(u2, u3, u4)));
            assertTrue(exceso.getMessage().contains("solo le faltan 2"), exceso.getMessage());
            assertTrue(exceso.getMessage().contains("No se asignó ninguna unidad"));
            for (long unidad : List.of(u2, u3, u4)) {
                comprobarSinCambios(sesion, unidad, solicitud, parcial);
            }

            assertEquals(new ResultadoAsignacion(solicitud, 2, 0), servicio.asignar(solicitud, List.of(u3, u2)));
            assertEquals(new Saldo(3, 0, "COMPLETA"), saldo(sesion, solicitud));

            DetalleSolicitud completa = servicio.consultarDetalle(solicitud);
            assertEquals(EstadoSolicitud.COMPLETA, completa.solicitud().estado());
            assertTrue(completa.propuestas().isEmpty());
            List<UnidadAsignada> historial = completa.asignadas();
            assertEquals(List.of(u1, u2, u3), historial.stream().map(UnidadAsignada::id).toList());
            assertTrue(historial.get(0).fechaAsignacion().isBefore(historial.get(1).fechaAsignacion()));
            assertEquals(historial.get(1).fechaAsignacion(), historial.get(2).fechaAsignacion());
            assertEquals("DISPONIBLE", estado(sesion, u4).destino());
        }
    }

    @Test
    void t05RechazaIncompatiblesVencidasNoDisponiblesYDeOtroComponenteSinAsignarNinguna() throws SQLException {
        LocalDate hoy = hoy();
        long solicitud = registrar(servicio, GLOBULOS_ROJOS, O, NEGATIVO, 5, NORMAL);
        long otra = registrar(servicio, GLOBULOS_ROJOS, O, NEGATIVO, 1, NORMAL);
        long valida = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy.plusDays(5));
        long incompatible = crearUnidad(GLOBULOS_ROJOS, A, NEGATIVO, hoy.plusDays(5));
        long rhPositivo = crearUnidad(GLOBULOS_ROJOS, O, POSITIVO, hoy.plusDays(5));
        long vencida = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy.minusDays(1));
        long otroComponente = crearUnidad(PLASMA, O, NEGATIVO, hoy.plusDays(5));
        long descartada = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy.plusDays(5));
        new InventarioService().descartar(descartada, "Prueba F2");
        long deOtraSolicitud = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy.plusDays(5));
        servicio.asignar(otra, List.of(deOtraSolicitud));

        Map<Long, String> casos = Map.of(
                incompatible, "(A−) no es compatible con un receptor O−",
                rhPositivo, "(O+) no es compatible con un receptor O−",
                vencida, "venció el",
                otroComponente, "es de plasma",
                descartada, "fue descartada",
                deOtraSolicitud, "ya fue asignada a otra solicitud",
                Long.MAX_VALUE, "ya no existe");
        try (Connection sesion = abrir()) {
            Saldo antes = saldo(sesion, solicitud);
            for (Map.Entry<Long, String> caso : casos.entrySet()) {
                ConflictoException rechazo = assertThrows(ConflictoException.class,
                        () -> servicio.asignar(solicitud, List.of(valida, caso.getKey())));
                assertTrue(rechazo.getMessage().contains(caso.getValue()), rechazo.getMessage());
                assertTrue(rechazo.getMessage().contains(SolicitudService.codigoUnidad(caso.getKey())));
                assertTrue(rechazo.getMessage().contains("No se asignó ninguna unidad"));
                comprobarSinCambios(sesion, valida, solicitud, antes);
            }
            assertEquals("DESCARTADA", estado(sesion, descartada).destino());
            assertEquals(otra, estado(sesion, deOtraSolicitud).solicitudId());

            // Frontera aprobada: la unidad sigue siendo elegible el día de su vencimiento.
            long venceHoy = crearUnidad(GLOBULOS_ROJOS, O, NEGATIVO, hoy);
            assertEquals(new ResultadoAsignacion(solicitud, 2, 3), servicio.asignar(solicitud, Set.of(valida, venceHoy)));
            assertEquals(new Saldo(2, 3, "PARCIAL"), saldo(sesion, solicitud));
            assertTrue(assertThrows(ConflictoException.class, () -> servicio.asignar(solicitud, List.of(valida)))
                    .getMessage().contains("ya está asignada a esta solicitud"));
        }
    }

    @Test
    void t07PriorizaLasCompatiblesQueVencenAntesConElIdComoDesempate() throws SQLException {
        LocalDate hoy = hoy();
        long solicitud = registrar(servicio, PLAQUETAS, A, NEGATIVO, 2, NORMAL);
        long a3 = crearUnidad(PLAQUETAS, A, NEGATIVO, hoy.plusDays(3));
        long o1 = crearUnidad(PLAQUETAS, O, NEGATIVO, hoy.plusDays(1));
        long o3 = crearUnidad(PLAQUETAS, O, NEGATIVO, hoy.plusDays(3));
        long venceHoy = crearUnidad(PLAQUETAS, A, NEGATIVO, hoy);
        long vencida = crearUnidad(PLAQUETAS, A, NEGATIVO, hoy.minusDays(1));
        long grupoB = crearUnidad(PLAQUETAS, B, NEGATIVO, hoy.plusDays(1));
        long rhPositivo = crearUnidad(PLAQUETAS, A, POSITIVO, hoy.plusDays(1));
        long plasma = crearUnidad(PLASMA, A, NEGATIVO, hoy.plusDays(1));
        List<Long> delCaso = List.of(a3, o1, o3, venceHoy, vencida, grupoB, rhPositivo, plasma);

        DetalleSolicitud detalle = servicio.consultarDetalle(solicitud);
        assertEquals(List.of(venceHoy, o1, a3, o3), idsPropuestos(detalle).stream().filter(delCaso::contains).toList());
        assertTrue(detalle.propuestas().stream().allMatch(unidad -> unidad.datos().componente() == PLAQUETAS
                && Set.of(A, O).contains(unidad.datos().grupoAbo()) && unidad.datos().factorRh() == NEGATIVO
                && !unidad.datos().fechaVencimiento().isBefore(hoy)));
        assertEquals(2, detalle.sugeridas());
        assertFalse(detalle.admiteCandidatos());
    }

    @Test
    void t06PlasmaInvierteLaReglaAboYNoConsideraElRh() throws SQLException {
        LocalDate hoy = hoy();
        long solicitud = registrar(servicio, PLASMA, B, POSITIVO, 1, NORMAL);
        long bNegativo = crearUnidad(PLASMA, B, NEGATIVO, hoy.plusDays(60));
        long abPositivo = crearUnidad(PLASMA, AB, POSITIVO, hoy.plusDays(60));
        long oPositivo = crearUnidad(PLASMA, O, POSITIVO, hoy.plusDays(60));
        long aNegativo = crearUnidad(PLASMA, A, NEGATIVO, hoy.plusDays(60));

        List<Long> propuestos = idsPropuestos(servicio.consultarDetalle(solicitud));
        assertTrue(propuestos.containsAll(List.of(bNegativo, abPositivo)));
        assertFalse(propuestos.contains(oPositivo));
        assertFalse(propuestos.contains(aNegativo));
        ConflictoException rechazo = assertThrows(ConflictoException.class,
                () -> servicio.asignar(solicitud, List.of(oPositivo)));
        assertTrue(rechazo.getMessage().contains("(O+) no es compatible con un receptor B+"), rechazo.getMessage());
        assertEquals(new ResultadoAsignacion(solicitud, 1, 0), servicio.asignar(solicitud, List.of(bNegativo)));
    }

    @Test
    void t06CandidatosExcluyenNoAptosEIncompatiblesYOrdenanPorDepartamentoDelHospital() throws SQLException {
        LocalDate hoy = hoy();
        Hospital hospital = DatosPruebaSolicitudes.hospitalActivo();
        int mismo = hospital.departamentoId();
        int otro = mismo == 1 ? 2 : 1;
        LocalDate adulto = hoy.minusYears(30);

        long otroDepartamento = crearDonante("F2 Ana", B, NEGATIVO, otro, Sexo.F, adulto, null, true);
        long mismoDepartamento = crearDonante("F2 Beto", O, NEGATIVO, mismo, Sexo.M, adulto, null, true);
        long limiteDeTresMeses = crearDonante("F2 Carlos", B, NEGATIVO, mismo, Sexo.M, adulto, null, true);
        crearDonacion(limiteDeTresMeses, hoy.minusMonths(3));
        long impedimentoVencido = crearDonante("F2 Dora", O, NEGATIVO, otro, Sexo.F, adulto, hoy.minusDays(1), true);
        long dieciocho = crearDonante("F2 Elsa", O, NEGATIVO, mismo, Sexo.F, hoy.minusYears(18), null, true);

        long mujerSinCuatroMeses = crearDonante("F2 Flor", O, NEGATIVO, mismo, Sexo.F, adulto, null, true);
        crearDonacion(mujerSinCuatroMeses, hoy.minusMonths(4).plusDays(1));
        long impedimentoHoy = crearDonante("F2 Gina", B, NEGATIVO, mismo, Sexo.F, adulto, hoy, true);
        long inactivo = crearDonante("F2 Hugo", O, NEGATIVO, mismo, Sexo.M, adulto, null, false);
        long menor = crearDonante("F2 Iris", O, NEGATIVO, mismo, Sexo.F, hoy.minusYears(18).plusDays(1), null, true);
        long mayor = crearDonante("F2 Juan", O, NEGATIVO, mismo, Sexo.M, hoy.minusYears(66), null, true);
        long grupoA = crearDonante("F2 Karla", A, NEGATIVO, mismo, Sexo.F, adulto, null, true);
        long rhPositivo = crearDonante("F2 Luis", B, POSITIVO, mismo, Sexo.M, adulto, null, true);
        List<Long> delCaso = List.of(otroDepartamento, mismoDepartamento, limiteDeTresMeses, impedimentoVencido,
                dieciocho, mujerSinCuatroMeses, impedimentoHoy, inactivo, menor, mayor, grupoA, rhPositivo);

        // Urgente y con más saldo del que cubre cualquier inventario de prueba: hay faltante.
        long solicitud = servicio.registrar(new NuevaSolicitud(hospital.id(), GLOBULOS_ROJOS, B, NEGATIVO, 100_000,
                URGENTE, hoy, "Faltante de prueba F2"));
        assertTrue(servicio.consultarDetalle(solicitud).admiteCandidatos());
        List<Candidato> candidatos = servicio.consultarCandidatos(solicitud);

        assertEquals(List.of(mismoDepartamento, limiteDeTresMeses, dieciocho, otroDepartamento, impedimentoVencido),
                candidatos.stream().map(Candidato::id).filter(delCaso::contains).toList());
        assertTrue(candidatos.stream().allMatch(candidato -> candidato.aptitud().estado() == Aptitud.Estado.APTO
                && Set.of(B, O).contains(candidato.grupoAbo()) && candidato.factorRh() == NEGATIVO));
        int primeroDeOtro = candidatos.stream().map(Candidato::mismoDepartamento).toList().indexOf(false);
        assertTrue(primeroDeOtro < 0 || candidatos.subList(primeroDeOtro, candidatos.size()).stream()
                .noneMatch(Candidato::mismoDepartamento), "Los del departamento del hospital van primero");
    }

    @Test
    void t06CandidatosSoloAnteUnFaltanteUrgente() throws SQLException {
        LocalDate hoy = hoy();
        long normal = registrar(servicio, PLASMA, AB, NEGATIVO, 100_000, NORMAL);
        ValidacionException noUrgente = assertThrows(ValidacionException.class, () -> servicio.consultarCandidatos(normal));
        assertTrue(noUrgente.getMessage().contains("solo para solicitudes urgentes"));

        long cubierta = registrar(servicio, PLASMA, AB, NEGATIVO, 1, URGENTE);
        crearUnidad(PLASMA, AB, NEGATIVO, hoy.plusDays(90));
        DetalleSolicitud detalle = servicio.consultarDetalle(cubierta);
        assertFalse(detalle.admiteCandidatos());
        assertEquals(0, detalle.faltante());
        assertTrue(assertThrows(ValidacionException.class, () -> servicio.consultarCandidatos(cubierta))
                .getMessage().contains("cubre el saldo"));
    }

    @Test
    void t05RegistroValidaLosDatosYRechazaUnHospitalInactivo() throws SQLException {
        LocalDate hoy = hoy();
        assertTrue(assertThrows(ValidacionException.class, () -> servicio.registrar(new NuevaSolicitud(
                null, null, null, null, null, null, null, null))).getMessage().contains("hospital"));
        Hospital hospital = DatosPruebaSolicitudes.hospitalActivo();
        assertTrue(assertThrows(ValidacionException.class, () -> servicio.registrar(new NuevaSolicitud(
                hospital.id(), PLASMA, O, POSITIVO, 0, NORMAL, hoy, null))).getMessage().contains("cantidad"));
        assertTrue(assertThrows(ValidacionException.class, () -> servicio.registrar(new NuevaSolicitud(
                hospital.id(), PLASMA, O, POSITIVO, 1, NORMAL, hoy.plusDays(1), null))).getMessage().contains("posterior"));

        long inactivo;
        try (Connection sesion = abrir(); var consulta = sesion.prepareStatement("""
                INSERT INTO hospital (nombre, departamento_id, activo) VALUES (?, ?, false) RETURNING id
                """)) {
            consulta.setString(1, "Hospital inactivo F2 " + System.nanoTime());
            consulta.setInt(2, hospital.departamentoId());
            try (var fila = consulta.executeQuery()) {
                fila.next();
                inactivo = fila.getLong(1);
            }
        }
        assertTrue(assertThrows(ConflictoException.class, () -> servicio.registrar(new NuevaSolicitud(inactivo, PLASMA,
                O, POSITIVO, 1, NORMAL, hoy, null))).getMessage().contains("desactivado"));
        assertFalse(servicio.listarHospitalesActivos().stream().anyMatch(h -> h.getId() == inactivo));

        long id = servicio.registrar(new NuevaSolicitud(hospital.id(), PLASMA, O, POSITIVO, 2,
                PrioridadSolicitud.URGENTE, hoy, "   Con espacios   "));
        var registrada = servicio.listar().stream().filter(fila -> fila.id() == id).findFirst().orElseThrow();
        assertEquals(Componente.PLASMA, registrada.componente());
        assertEquals(GrupoAbo.O, registrada.grupoAbo());
        assertEquals(FactorRh.POSITIVO, registrada.factorRh());
        assertEquals("Con espacios", registrada.observaciones());
        assertEquals(EstadoSolicitud.PENDIENTE, registrada.estado());
        assertEquals(2, registrada.saldo());
        assertEquals(0, registrada.asignadas());
        long sinObservaciones = servicio.registrar(new NuevaSolicitud(hospital.id(), PLASMA, O, POSITIVO, 1, NORMAL,
                hoy, "   "));
        assertNull(servicio.listar().stream().filter(fila -> fila.id() == sinObservaciones).findFirst().orElseThrow()
                .observaciones());
    }

    private static List<Long> idsPropuestos(DetalleSolicitud detalle) {
        return detalle.propuestas().stream().map(unidad -> unidad.datos().id()).toList();
    }
}
