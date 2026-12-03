package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.DonanteDAO;
import ni.edu.uam.reddonantes.dao.FiltroDonantes;
import ni.edu.uam.reddonantes.dao.HospitalDAO;
import ni.edu.uam.reddonantes.dao.SolicitudDAO;
import ni.edu.uam.reddonantes.dao.SolicitudDAO.DatosSolicitud;
import ni.edu.uam.reddonantes.dao.SolicitudDAO.UnidadAsignada;
import ni.edu.uam.reddonantes.dao.UnidadSanguineaDAO.DatosUnidad;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.DestinoUnidad;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.EstadoSolicitud;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.PrioridadSolicitud;
import ni.edu.uam.reddonantes.model.Sexo;
import ni.edu.uam.reddonantes.model.Solicitud;
import ni.edu.uam.reddonantes.model.UnidadSanguinea;
import ni.edu.uam.reddonantes.service.InventarioService.Unidad;
import ni.edu.uam.reddonantes.service.SolicitudService.CampoSolicitud;
import ni.edu.uam.reddonantes.service.SolicitudService.Candidato;
import ni.edu.uam.reddonantes.service.SolicitudService.DetalleSolicitud;
import ni.edu.uam.reddonantes.service.SolicitudService.NuevaSolicitud;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static ni.edu.uam.reddonantes.model.Componente.GLOBULOS_ROJOS;
import static ni.edu.uam.reddonantes.model.Componente.PLASMA;
import static ni.edu.uam.reddonantes.model.FactorRh.NEGATIVO;
import static ni.edu.uam.reddonantes.model.FactorRh.POSITIVO;
import static ni.edu.uam.reddonantes.model.GrupoAbo.A;
import static ni.edu.uam.reddonantes.model.GrupoAbo.B;
import static ni.edu.uam.reddonantes.model.GrupoAbo.O;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Reglas de F2 sin base de datos: validación, revalidación bajo bloqueo, propuesta, candidatos y traducción.
class SolicitudServiceTest {

    // 23:30 del 30 de noviembre en Managua ya es 1 de diciembre en UTC: la fecha de referencia es la de Managua.
    private static final Clock RELOJ = Clock.fixed(
            ZonedDateTime.of(2026, 11, 30, 23, 30, 0, 0, SolicitudService.ZONA).toInstant(), SolicitudService.ZONA);
    private static final LocalDate HOY = LocalDate.of(2026, 11, 30);

    private final SolicitudesFalsas solicitudes = new SolicitudesFalsas();
    private final InventarioFalso inventario = new InventarioFalso();
    private final DonantesFalsos donantes = new DonantesFalsos();
    private final SolicitudService servicio = new SolicitudService(solicitudes, new HospitalDAO(), inventario,
            donantes, RELOJ);

    @Test
    void laFechaDeReferenciaEsLaDeManagua() {
        assertEquals(HOY, servicio.hoy());
    }

    @Test
    void validaCadaCampoDeUnaSolicitudNueva() {
        Map<CampoSolicitud, String> vacia = SolicitudService.validar(
                new NuevaSolicitud(null, null, null, null, null, null, null, null), HOY);
        assertEquals(List.of(CampoSolicitud.HOSPITAL, CampoSolicitud.COMPONENTE, CampoSolicitud.GRUPO,
                CampoSolicitud.CANTIDAD, CampoSolicitud.PRIORIDAD, CampoSolicitud.FECHA), List.copyOf(vacia.keySet()));
        assertEquals("Elija el grupo del receptor.", vacia.get(CampoSolicitud.GRUPO));

        assertEquals(Map.of(CampoSolicitud.CANTIDAD, "Escriba una cantidad entera mayor que cero."),
                SolicitudService.validar(nueva(0, HOY, null), HOY));
        assertTrue(SolicitudService.validar(nueva(-2, HOY, null), HOY).containsKey(CampoSolicitud.CANTIDAD));
        assertEquals(Map.of(CampoSolicitud.FECHA, "La fecha no puede ser posterior a hoy."),
                SolicitudService.validar(nueva(1, HOY.plusDays(1), null), HOY));
        assertEquals(Map.of(CampoSolicitud.OBSERVACIONES, "Las observaciones no pueden pasar de 300 caracteres."),
                SolicitudService.validar(nueva(1, HOY, "x".repeat(301)), HOY));
        assertTrue(SolicitudService.validar(nueva(1, HOY, "  " + "x".repeat(300) + "  "), HOY).isEmpty());
        assertTrue(SolicitudService.validar(nueva(1, HOY.minusDays(3), null), HOY).isEmpty());
        assertTrue(SolicitudService.validar(new NuevaSolicitud(1L, PLASMA, A, null, 1, PrioridadSolicitud.NORMAL,
                HOY, null), HOY).containsKey(CampoSolicitud.GRUPO));
    }

    @Test
    void registrarConDatosInvalidosNoLlegaALaBase() {
        ValidacionException error = assertThrows(ValidacionException.class,
                () -> servicio.registrar(nueva(0, HOY, null)));
        assertEquals("Escriba una cantidad entera mayor que cero.", error.getMessage());
        assertEquals(0, solicitudes.registros);
    }

    @Test
    void asignarExigeUnaSeleccionSinRepetidos() {
        assertThrows(ValidacionException.class, () -> servicio.asignar(1, List.of()));
        assertThrows(ValidacionException.class, () -> servicio.asignar(1, null));
        assertEquals("La selección repite una unidad.",
                assertThrows(ValidacionException.class, () -> servicio.asignar(1, List.of(5L, 5L))).getMessage());
    }

    @Test
    void asignarBloqueaLasUnidadesEnOrdenAscendenteDeId() {
        assertThrows(ConflictoException.class, () -> servicio.asignar(7, List.of(30L, 4L, 12L)));
        assertEquals(List.of(4L, 12L, 30L), solicitudes.idsBloqueados);
    }

    @Test
    void revalidarRechazaUnaSolicitudCompletaOUnaSeleccionMayorQueElSaldo() {
        Solicitud solicitud = solicitud(14, GLOBULOS_ROJOS, O, NEGATIVO);
        Map<Long, UnidadSanguinea> una = unidades(unidad(1, GLOBULOS_ROJOS, O, NEGATIVO, HOY));
        assertTrue(conflicto(solicitud, 0, una).startsWith("SOL-014 ya está completa"));

        Map<Long, UnidadSanguinea> tres = unidades(unidad(1, GLOBULOS_ROJOS, O, NEGATIVO, HOY),
                unidad(2, GLOBULOS_ROJOS, O, NEGATIVO, HOY), unidad(3, GLOBULOS_ROJOS, O, NEGATIVO, HOY));
        assertTrue(conflicto(solicitud, 2, tres).contains("Seleccionó 3 unidades y a SOL-014 solo le faltan 2."));
        assertTrue(conflicto(solicitud, 1, unidades(unidad(1, GLOBULOS_ROJOS, O, NEGATIVO, HOY),
                unidad(2, GLOBULOS_ROJOS, O, NEGATIVO, HOY))).contains("solo le falta 1."));
        assertDoesNotThrow(() -> SolicitudService.revalidar(solicitud, 3, tres, HOY));
    }

    @Test
    void revalidarExplicaPorQueUnaUnidadYaNoSirve() {
        Solicitud solicitud = solicitud(14, GLOBULOS_ROJOS, O, NEGATIVO);
        UnidadSanguinea otraSolicitud = unidad(2, GLOBULOS_ROJOS, O, NEGATIVO, HOY);
        otraSolicitud.setDestino(DestinoUnidad.ASIGNADA);
        otraSolicitud.setSolicitudId(99L);
        UnidadSanguinea estaSolicitud = unidad(3, GLOBULOS_ROJOS, O, NEGATIVO, HOY);
        estaSolicitud.setDestino(DestinoUnidad.ASIGNADA);
        estaSolicitud.setSolicitudId(14L);
        UnidadSanguinea descartada = unidad(4, GLOBULOS_ROJOS, O, NEGATIVO, HOY);
        descartada.setDestino(DestinoUnidad.DESCARTADA);

        Map<Long, UnidadSanguinea> inexistente = new LinkedHashMap<>();
        inexistente.put(1L, null);
        assertEquals("U-001 ya no existe en la base de datos. No se asignó ninguna unidad. Revise las unidades "
                + "propuestas y confirme de nuevo.", conflicto(solicitud, 5, inexistente));
        assertTrue(conflicto(solicitud, 5, unidades(otraSolicitud)).startsWith("U-002 ya fue asignada a otra solicitud."));
        assertTrue(conflicto(solicitud, 5, unidades(estaSolicitud)).startsWith("U-003 ya está asignada a esta solicitud."));
        assertTrue(conflicto(solicitud, 5, unidades(descartada)).startsWith("U-004 fue descartada."));
        assertTrue(conflicto(solicitud, 5, unidades(unidad(5, PLASMA, O, NEGATIVO, HOY)))
                .startsWith("U-005 es de plasma y la solicitud pide glóbulos rojos."));
        assertTrue(conflicto(solicitud, 5, unidades(unidad(6, GLOBULOS_ROJOS, O, POSITIVO, HOY)))
                .startsWith("U-006 (O+) no es compatible con un receptor O− en la matriz simulada."));
        assertTrue(conflicto(solicitud, 5, unidades(unidad(7, GLOBULOS_ROJOS, O, NEGATIVO, HOY.minusDays(1))))
                .startsWith("U-007 venció el 29/11/2026."));
        assertDoesNotThrow(() -> SolicitudService.revalidar(solicitud, 5,
                unidades(unidad(8, GLOBULOS_ROJOS, O, NEGATIVO, HOY)), HOY));
    }

    @Test
    void laRevalidacionRechazaTodaLaSeleccionSiUnaUnidadFalla() {
        Solicitud solicitud = solicitud(14, GLOBULOS_ROJOS, A, POSITIVO);
        UnidadSanguinea valida = unidad(1, GLOBULOS_ROJOS, O, NEGATIVO, HOY.plusDays(3));
        UnidadSanguinea incompatible = unidad(2, GLOBULOS_ROJOS, B, POSITIVO, HOY.plusDays(3));
        assertTrue(conflicto(solicitud, 2, unidades(valida, incompatible)).startsWith("U-002 (B+) no es compatible"));
        assertEquals(DestinoUnidad.DISPONIBLE, valida.getDestino());
    }

    @Test
    void laPropuestaFiltraPorCompatibilidadYConservaElOrdenDeInventario() {
        inventario.elegibles = List.of(elegible(3, A, POSITIVO, 0), elegible(8, B, NEGATIVO, 0),
                elegible(1, O, NEGATIVO, 1), elegible(9, A, NEGATIVO, 1), elegible(2, O, POSITIVO, 4));
        solicitudes.encontrada = datos(PrioridadSolicitud.URGENTE, A, POSITIVO, 3);

        DetalleSolicitud detalle = servicio.consultarDetalle(20);
        assertEquals(List.of(3L, 1L, 9L, 2L), detalle.propuestas().stream().map(unidad -> unidad.datos().id()).toList());
        assertEquals(GLOBULOS_ROJOS, inventario.componenteConsultado);
        assertEquals(HOY, inventario.fechaConsultada);
        assertEquals(3, detalle.sugeridas());
        assertEquals(0, detalle.faltante());
        assertFalse(detalle.admiteCandidatos());
        assertEquals("El inventario elegible cubre el saldo; no hace falta consultar candidatos.",
                detalle.motivoSinCandidatos());
    }

    @Test
    void losCandidatosSeHabilitanSoloAnteUnFaltanteUrgente() {
        inventario.elegibles = List.of(elegible(1, O, NEGATIVO, 2));
        solicitudes.encontrada = datos(PrioridadSolicitud.URGENTE, O, NEGATIVO, 3);
        DetalleSolicitud urgente = servicio.consultarDetalle(20);
        assertEquals(1, urgente.sugeridas());
        assertEquals(2, urgente.faltante());
        assertTrue(urgente.admiteCandidatos());
        assertNull(urgente.motivoSinCandidatos());

        solicitudes.encontrada = datos(PrioridadSolicitud.NORMAL, O, NEGATIVO, 3);
        assertEquals("Los candidatos se consultan solo para solicitudes urgentes.",
                servicio.consultarDetalle(20).motivoSinCandidatos());
        assertThrows(ValidacionException.class, () -> servicio.consultarCandidatos(20));

        solicitudes.encontrada = datos(PrioridadSolicitud.URGENTE, O, NEGATIVO, 0);
        DetalleSolicitud completa = servicio.consultarDetalle(20);
        assertTrue(completa.propuestas().isEmpty());
        assertEquals("La solicitud está completa.", completa.motivoSinCandidatos());
    }

    @Test
    void losCandidatosSonAptosCompatiblesYPrimeroDelDepartamentoDelHospital() {
        inventario.elegibles = List.of();
        solicitudes.encontrada = datos(PrioridadSolicitud.URGENTE, A, NEGATIVO, 2);
        Departamento managua = departamento(10, "Managua");
        Departamento leon = departamento(8, "León");
        donantes.agregar(1, "Ana Uno", A, NEGATIVO, leon, Sexo.F, null, null);
        donantes.agregar(2, "Beto Dos", O, NEGATIVO, managua, Sexo.M, null, null).setTelefono("8800-0002");
        donantes.agregar(3, "Carla Tres", O, NEGATIVO, leon, Sexo.F, HOY.minusMonths(3), null);
        donantes.agregar(4, "Dino Cuatro", O, NEGATIVO, managua, Sexo.M, HOY.minusMonths(3), null);
        donantes.agregar(5, "Eva Cinco", A, NEGATIVO, managua, Sexo.F, null, HOY);
        donantes.agregar(6, "Fabio Seis", A, POSITIVO, managua, Sexo.M, null, null);
        donantes.agregar(7, "Gabi Siete", B, NEGATIVO, managua, Sexo.F, null, null);
        donantes.agregar(8, "Hilda Ocho", A, NEGATIVO, leon, Sexo.F, null, HOY.minusDays(1));

        List<Candidato> candidatos = servicio.consultarCandidatos(20);
        assertEquals(List.of(2L, 4L, 1L, 8L), candidatos.stream().map(Candidato::id).toList());
        assertEquals(List.of(true, true, false, false), candidatos.stream().map(Candidato::mismoDepartamento).toList());
        assertEquals("León", candidatos.get(2).departamento());
        assertEquals("8800-0002", candidatos.get(0).telefono());
        assertNull(candidatos.get(1).telefono());
        assertTrue(candidatos.stream().allMatch(candidato -> candidato.aptitud().estado() == Aptitud.Estado.APTO));
        assertEquals(new FiltroDonantes(null, null, null, null, true), donantes.filtroUsado);
    }

    @Test
    void laListaPoneArribaLasQueTienenSaldoYLasUrgentes() {
        solicitudes.listado = List.of(
                fila(1, PrioridadSolicitud.NORMAL, EstadoSolicitud.PENDIENTE, HOY.minusDays(5)),
                fila(2, PrioridadSolicitud.URGENTE, EstadoSolicitud.COMPLETA, HOY.minusDays(9)),
                fila(3, PrioridadSolicitud.URGENTE, EstadoSolicitud.PARCIAL, HOY.minusDays(1)),
                fila(4, PrioridadSolicitud.URGENTE, EstadoSolicitud.PENDIENTE, HOY.minusDays(1)),
                fila(5, PrioridadSolicitud.NORMAL, EstadoSolicitud.COMPLETA, HOY.minusDays(20)),
                fila(6, PrioridadSolicitud.NORMAL, EstadoSolicitud.PARCIAL, HOY.minusDays(7)));
        assertEquals(List.of(3L, 4L, 6L, 1L, 2L, 5L), servicio.listar().stream().map(DatosSolicitud::id).toList());
    }

    @Test
    void traduceLasBarrerasDeLaBaseAConflictosComprensibles() {
        assertTrue(traducir(sql("La unidad 3 ya tiene destino terminal DESCARTADA.", "23514"))
                .contains("asignó o descartó"));
        assertTrue(traducir(sql("La solicitud 4 recibiría 3 unidades y solo pidió 2.", "23514"))
                .contains("ya no tiene saldo"));
        assertTrue(traducir(new ConstraintViolationException("violación", new SQLException("check", "23514"),
                "ck_unidad_destino_coherente")).contains("datos incoherentes"));
        assertTrue(traducir(new ConstraintViolationException("violación", new SQLException("fk", "23503"),
                "fk_unidad_solicitud")).contains("no es del componente"));
        assertTrue(traducir(sql("canceling statement due to lock timeout", "55P03")).contains("Otro operador está asignando"));
        assertTrue(traducir(sql("deadlock detected", "40P01")).contains("coincidió con otra operación"));

        RuntimeException sinConexion = SolicitudService.traducirAsignacion(sql("connection lost", "08006"));
        ServicioException servicioError = assertInstanceOf(ServicioException.class, sinConexion);
        assertFalse(servicioError instanceof ConflictoException);
        assertTrue(servicioError.isSinConexion());
        ConflictoException propio = new ConflictoException("propio");
        assertEquals(propio, SolicitudService.traducirAsignacion(propio));
    }

    @Test
    void codigosYGruposSeMuestranComoEnLasDemasVistas() {
        assertEquals("SOL-014", SolicitudService.codigoSolicitud(14));
        assertEquals("SOL-1234", SolicitudService.codigoSolicitud(1234));
        assertEquals("U-007", SolicitudService.codigoUnidad(7));
        assertEquals("AB−", SolicitudService.textoGrupo(GrupoAbo.AB, NEGATIVO));
        assertEquals("O+", SolicitudService.textoGrupo(O, POSITIVO));
    }

    private static String conflicto(Solicitud solicitud, int saldo, Map<Long, UnidadSanguinea> unidades) {
        return assertThrows(ConflictoException.class, () -> SolicitudService.revalidar(solicitud, saldo, unidades, HOY))
                .getMessage();
    }

    private static String traducir(RuntimeException error) {
        return assertInstanceOf(ConflictoException.class, SolicitudService.traducirAsignacion(error)).getMessage();
    }

    private static RuntimeException sql(String mensaje, String estado) {
        return new RuntimeException(new SQLException("ERROR: " + mensaje, estado));
    }

    private static NuevaSolicitud nueva(int cantidad, LocalDate fecha, String observaciones) {
        return new NuevaSolicitud(1L, GLOBULOS_ROJOS, O, NEGATIVO, cantidad, PrioridadSolicitud.NORMAL, fecha,
                observaciones);
    }

    private static Solicitud solicitud(long id, Componente componente, GrupoAbo abo, FactorRh rh) {
        Solicitud solicitud = new Solicitud() {
            @Override
            public Long getId() {
                return id;
            }
        };
        solicitud.setComponente(componente);
        solicitud.setGrupoAbo(abo);
        solicitud.setFactorRh(rh);
        return solicitud;
    }

    private static UnidadSanguinea unidad(long id, Componente componente, GrupoAbo abo, FactorRh rh, LocalDate vence) {
        UnidadSanguinea unidad = new UnidadSanguinea() {
            @Override
            public Long getId() {
                return id;
            }
        };
        unidad.setComponente(componente);
        unidad.setGrupoAbo(abo);
        unidad.setFactorRh(rh);
        unidad.setFechaVencimiento(vence);
        return unidad;
    }

    private static Map<Long, UnidadSanguinea> unidades(UnidadSanguinea... unidades) {
        Map<Long, UnidadSanguinea> mapa = new LinkedHashMap<>();
        for (UnidadSanguinea unidad : unidades) {
            mapa.put(unidad.getId(), unidad);
        }
        return mapa;
    }

    private static Unidad elegible(long id, GrupoAbo abo, FactorRh rh, int dias) {
        return Unidad.paraFecha(new DatosUnidad(id, GLOBULOS_ROJOS, abo, rh, HOY.plusDays(dias),
                DestinoUnidad.DISPONIBLE, null), HOY);
    }

    private static DatosSolicitud datos(PrioridadSolicitud prioridad, GrupoAbo abo, FactorRh rh, int saldo) {
        return new DatosSolicitud(20, HOY, "Hospital de demostración A", 10, "Managua", GLOBULOS_ROJOS, abo, rh, 3,
                prioridad, null, 3 - saldo, saldo, saldo == 0 ? EstadoSolicitud.COMPLETA
                : saldo == 3 ? EstadoSolicitud.PENDIENTE : EstadoSolicitud.PARCIAL);
    }

    private static DatosSolicitud fila(long id, PrioridadSolicitud prioridad, EstadoSolicitud estado, LocalDate fecha) {
        return new DatosSolicitud(id, fecha, "Hospital", 10, "Managua", PLASMA, O, POSITIVO, 1, prioridad, null,
                estado == EstadoSolicitud.COMPLETA ? 1 : 0, estado == EstadoSolicitud.COMPLETA ? 0 : 1, estado);
    }

    private static Departamento departamento(int id, String nombre) {
        return new Departamento() {
            @Override
            public Integer getId() {
                return id;
            }

            @Override
            public String getNombre() {
                return nombre;
            }
        };
    }

    private static final class SolicitudesFalsas extends SolicitudDAO {
        private DatosSolicitud encontrada;
        private List<DatosSolicitud> listado = List.of();
        private List<Long> idsBloqueados;
        private int registros;

        @Override
        public List<DatosSolicitud> listar() {
            return listado;
        }

        @Override
        public Optional<DatosSolicitud> buscar(long id) {
            return Optional.ofNullable(encontrada);
        }

        @Override
        public Optional<SolicitudConHistorial> buscarConHistorial(long solicitudId) {
            return buscar(solicitudId).map(solicitud -> new SolicitudConHistorial(solicitud, List.of()));
        }

        @Override
        public Optional<Long> registrar(long hospitalId, Solicitud solicitud) {
            registros++;
            return Optional.of(1L);
        }

        // Simula que la solicitud ya no existe, después de registrar el orden de los bloqueos pedidos.
        @Override
        public <T> Optional<T> asignarConBloqueo(long solicitudId, List<Long> idsAscendentes,
                                                 RevisionAsignacion<T> revision) {
            idsBloqueados = idsAscendentes;
            return Optional.empty();
        }
    }

    private static final class InventarioFalso extends InventarioService {
        private List<Unidad> elegibles = List.of();
        private Componente componenteConsultado;
        private LocalDate fechaConsultada;

        @Override
        public List<Unidad> listarElegibles(Componente componente, LocalDate fechaReferencia) {
            componenteConsultado = componente;
            fechaConsultada = fechaReferencia;
            return elegibles;
        }
    }

    private static final class DonantesFalsos extends DonanteDAO {
        private final Map<Long, Donante> donantes = new LinkedHashMap<>();
        private final Map<Long, LocalDate> ultimas = new LinkedHashMap<>();
        private FiltroDonantes filtroUsado;

        Donante agregar(long id, String nombre, GrupoAbo abo, FactorRh rh, Departamento departamento, Sexo sexo,
                        LocalDate ultimaDonacion, LocalDate impedimentoHasta) {
            Donante donante = new Donante() {
                @Override
                public Long getId() {
                    return id;
                }
            };
            donante.setNombres(nombre.split(" ")[0]);
            donante.setApellidos(nombre.split(" ")[1]);
            donante.setGrupoAbo(abo);
            donante.setFactorRh(rh);
            donante.setDepartamento(departamento);
            donante.setSexo(sexo);
            donante.setFechaNacimiento(HOY.minusYears(30));
            donante.setImpedimentoHasta(impedimentoHasta);
            donantes.put(id, donante);
            if (ultimaDonacion != null) {
                ultimas.put(id, ultimaDonacion);
            }
            return donante;
        }

        @Override
        public List<Donante> filtrar(FiltroDonantes filtro) {
            filtroUsado = filtro;
            return List.copyOf(donantes.values());
        }

        @Override
        public Map<Long, LocalDate> ultimasDonaciones(Collection<Long> donanteIds) {
            return ultimas.entrySet().stream().filter(entrada -> donanteIds.contains(entrada.getKey()))
                    .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        }
    }
}
