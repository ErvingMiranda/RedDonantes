package ni.edu.uam.reddonantes.dao;

import jakarta.persistence.LockModeType;
import jakarta.persistence.Tuple;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.DestinoUnidad;
import ni.edu.uam.reddonantes.model.EstadoSolicitud;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.Hospital;
import ni.edu.uam.reddonantes.model.PrioridadSolicitud;
import ni.edu.uam.reddonantes.model.SaldoSolicitud;
import ni.edu.uam.reddonantes.model.Solicitud;
import ni.edu.uam.reddonantes.model.UnidadSanguinea;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class SolicitudDAO extends DAOBase {

    // Saldo y estado vienen de v_solicitud_saldo, nunca de una columna de la solicitud.
    private static final String CAMPOS_SOLICITUD = """
            s.id AS id, s.fechaSolicitud AS fecha, h.nombre AS hospital, d.id AS departamentoId,
                   d.nombre AS departamento, s.componente AS componente, s.grupoAbo AS grupoAbo,
                   s.factorRh AS factorRh, s.cantidad AS cantidad, s.prioridad AS prioridad,
                   s.observaciones AS observaciones, v.asignadas AS asignadas, v.saldo AS saldo, v.estado AS estado
            """;
    private static final String TABLAS_SOLICITUD = """
            FROM Solicitud s JOIN s.hospital h JOIN h.departamento d
                JOIN SaldoSolicitud v ON v.solicitudId = s.id
            """;
    private static final String CONSULTA_SOLICITUDES = "SELECT " + CAMPOS_SOLICITUD + TABLAS_SOLICITUD;

    public List<DatosSolicitud> listar() {
        return ejecutar(em -> em.createQuery(CONSULTA_SOLICITUDES + "ORDER BY s.id", Tuple.class)
                .getResultList().stream().map(SolicitudDAO::datosDe).toList());
    }

    public Optional<DatosSolicitud> buscar(long id) {
        return ejecutar(em -> em.createQuery(CONSULTA_SOLICITUDES + "WHERE s.id = :id", Tuple.class)
                .setParameter("id", id)
                .getResultList().stream().map(SolicitudDAO::datosDe).findFirst());
    }

    // Una sola consulta ve el saldo y el historial en la misma instantánea, sin bloquear asignaciones.
    public Optional<SolicitudConHistorial> buscarConHistorial(long id) {
        List<Tuple> filas = ejecutar(em -> em.createQuery("SELECT " + CAMPOS_SOLICITUD + """
                        , u.id AS unidadId, u.grupoAbo AS unidadAbo, u.factorRh AS unidadRh,
                          u.fechaVencimiento AS vencimiento, u.fechaAsignacion AS asignacion
                        """ + TABLAS_SOLICITUD + """
                        LEFT JOIN UnidadSanguinea u ON u.solicitudId = s.id AND u.destino = :destino
                        WHERE s.id = :id
                        ORDER BY u.fechaAsignacion, u.id
                        """, Tuple.class)
                .setParameter("id", id)
                .setParameter("destino", DestinoUnidad.ASIGNADA)
                .getResultList());
        if (filas.isEmpty()) {
            return Optional.empty();
        }
        List<UnidadAsignada> asignadas = filas.stream().filter(fila -> fila.get("unidadId") != null)
                .map(fila -> new UnidadAsignada(fila.get("unidadId", Long.class), fila.get("unidadAbo", GrupoAbo.class),
                        fila.get("unidadRh", FactorRh.class), fila.get("vencimiento", LocalDate.class),
                        fila.get("asignacion", OffsetDateTime.class)))
                .toList();
        return Optional.of(new SolicitudConHistorial(datosDe(filas.getFirst()), asignadas));
    }

    // El hospital se lee con FOR SHARE: si otro operador lo desactiva a la vez, una de las dos operaciones espera.
    // Vacío si el hospital no existe o ya no está activo.
    public Optional<Long> registrar(long hospitalId, Solicitud solicitud) {
        return ejecutar(em -> {
            Hospital hospital = em.find(Hospital.class, hospitalId, LockModeType.PESSIMISTIC_READ);
            if (hospital == null || !hospital.isActivo()) {
                return Optional.empty();
            }
            solicitud.setHospital(hospital);
            em.persist(solicitud);
            em.flush();
            return Optional.of(solicitud.getId());
        });
    }

    /**
     * Asignación en una sola transacción: bloquea primero la solicitud y después cada unidad por ID ascendente
     * (PESSIMISTIC_WRITE), lee el saldo ya con los bloqueos tomados y deja que {@code revision} revalide y
     * cambie las unidades. Si la revisión lanza una excepción, todo se revierte. Una unidad inexistente llega
     * como null en el mapa. Vacío si la solicitud no existe.
     */
    public <T> Optional<T> asignarConBloqueo(long solicitudId, List<Long> idsAscendentes, RevisionAsignacion<T> revision) {
        return ejecutar(em -> {
            Solicitud solicitud = em.find(Solicitud.class, solicitudId, LockModeType.PESSIMISTIC_WRITE);
            if (solicitud == null) {
                return Optional.empty();
            }
            Map<Long, UnidadSanguinea> unidades = new LinkedHashMap<>();
            for (Long id : idsAscendentes) {
                unidades.put(id, em.find(UnidadSanguinea.class, id, LockModeType.PESSIMISTIC_WRITE));
            }
            // Con la solicitud bloqueada, la vista ya cuenta cualquier asignación que se confirmó antes.
            SaldoSolicitud saldo = em.find(SaldoSolicitud.class, solicitudId);
            T resultado = revision.revisar(solicitud, saldo.getSaldo(), unidades);
            em.flush();
            return Optional.of(resultado);
        });
    }

    private static DatosSolicitud datosDe(Tuple fila) {
        return new DatosSolicitud(fila.get("id", Long.class), fila.get("fecha", LocalDate.class),
                fila.get("hospital", String.class), fila.get("departamentoId", Integer.class),
                fila.get("departamento", String.class), fila.get("componente", Componente.class),
                fila.get("grupoAbo", GrupoAbo.class), fila.get("factorRh", FactorRh.class),
                fila.get("cantidad", Integer.class), fila.get("prioridad", PrioridadSolicitud.class),
                fila.get("observaciones", String.class), fila.get("asignadas", Integer.class),
                fila.get("saldo", Integer.class), fila.get("estado", EstadoSolicitud.class));
    }

    @FunctionalInterface
    public interface RevisionAsignacion<T> {
        T revisar(Solicitud solicitud, int saldo, Map<Long, UnidadSanguinea> unidades);
    }

    public record DatosSolicitud(long id, LocalDate fecha, String hospital, int departamentoId, String departamento,
                                 Componente componente, GrupoAbo grupoAbo, FactorRh factorRh, int cantidad,
                                 PrioridadSolicitud prioridad, String observaciones, int asignadas, int saldo,
                                 EstadoSolicitud estado) {
    }

    public record UnidadAsignada(long id, GrupoAbo grupoAbo, FactorRh factorRh, LocalDate fechaVencimiento,
                                 OffsetDateTime fechaAsignacion) {
    }

    public record SolicitudConHistorial(DatosSolicitud solicitud, List<UnidadAsignada> asignadas) {
    }
}
