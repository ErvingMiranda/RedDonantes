package ni.edu.uam.reddonantes.dao;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.TypedQuery;
import org.hibernate.Session;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

public class InicioDAO extends DAOBase {

    private static final String INVENTARIO = """
            SELECT grupo_abo, factor_rh, count(*) AS disponibles,
                   count(*) FILTER (WHERE fecha_vencimiento >= :hoy) AS elegibles,
                   count(*) FILTER (WHERE fecha_vencimiento BETWEEN :hoy AND :hasta) AS por_vencer
            FROM banco_sangre.unidad_sanguinea
            WHERE destino = 'DISPONIBLE'
            GROUP BY grupo_abo, factor_rh
            """;

    private static final String TOTALES_SOLICITUDES = """
            SELECT count(*) AS con_saldo, count(*) FILTER (WHERE prioridad = 'URGENTE') AS urgentes
            FROM banco_sangre.v_solicitud_saldo
            WHERE saldo > 0
            """;

    private static final String URGENTES = """
            SELECT s.solicitud_id, h.nombre, s.componente, s.grupo_abo, s.factor_rh, s.saldo
            FROM banco_sangre.v_solicitud_saldo s
            JOIN banco_sangre.hospital h ON h.id = s.hospital_id
            WHERE s.saldo > 0 AND s.prioridad = 'URGENTE'
            ORDER BY s.fecha_solicitud, s.solicitud_id
            """;

    private static final String POR_VENCER = """
            SELECT id, componente, grupo_abo, factor_rh, fecha_vencimiento
            FROM banco_sangre.unidad_sanguinea
            WHERE destino = 'DISPONIBLE' AND fecha_vencimiento BETWEEN :hoy AND :hasta
            ORDER BY fecha_vencimiento, id
            """;

    public DatosInicio consultar(LocalDate hoy, LocalDate hasta, int limite) {
        return ejecutar(em -> {
            // Los totales y las listas deben ver los mismos datos aunque otro operador escriba durante la carga.
            em.createNativeQuery("SET TRANSACTION ISOLATION LEVEL REPEATABLE READ READ ONLY").executeUpdate();
            long donantes = em.createQuery("SELECT count(d) FROM Donante d WHERE d.activo = true", Long.class)
                    .getSingleResult();
            List<Existencia> existencias = filas(em, INVENTARIO)
                    .setParameter("hoy", hoy).setParameter("hasta", hasta).getResultList().stream()
                    .map(fila -> new Existencia(abo(fila), rh(fila), numero(fila, "disponibles"),
                            numero(fila, "elegibles"), numero(fila, "por_vencer")))
                    .toList();
            Tuple solicitudes = filas(em, TOTALES_SOLICITUDES).getSingleResult();
            List<SolicitudUrgente> urgentes = filas(em, URGENTES).setMaxResults(limite).getResultList().stream()
                    .map(fila -> new SolicitudUrgente(numero(fila, "solicitud_id"), fila.get("nombre", String.class),
                            componente(fila), abo(fila), rh(fila), fila.get("saldo", Number.class).intValue()))
                    .toList();
            List<UnidadPorVencer> unidades = filas(em, POR_VENCER)
                    .setParameter("hoy", hoy).setParameter("hasta", hasta).setMaxResults(limite)
                    .getResultList().stream()
                    .map(fila -> new UnidadPorVencer(numero(fila, "id"), componente(fila), abo(fila), rh(fila),
                            fila.get("fecha_vencimiento", Date.class).toLocalDate()))
                    .toList();
            return new DatosInicio(donantes, existencias, numero(solicitudes, "con_saldo"),
                    numero(solicitudes, "urgentes"), urgentes, unidades);
        });
    }

    private static TypedQuery<Tuple> filas(EntityManager em, String sql) {
        return em.unwrap(Session.class).createNativeQuery(sql, Tuple.class);
    }

    private static long numero(Tuple fila, String alias) {
        return fila.get(alias, Number.class).longValue();
    }

    private static GrupoAbo abo(Tuple fila) {
        return GrupoAbo.valueOf(fila.get("grupo_abo", String.class));
    }

    private static FactorRh rh(Tuple fila) {
        return FactorRh.valueOf(fila.get("factor_rh", String.class));
    }

    private static Componente componente(Tuple fila) {
        return Componente.valueOf(fila.get("componente", String.class));
    }

    public record DatosInicio(long donantesActivos, List<Existencia> existencias, long solicitudesConSaldo,
                              long urgentesConSaldo, List<SolicitudUrgente> urgentes, List<UnidadPorVencer> unidades) {
        public long disponibles() {
            return existencias.stream().mapToLong(Existencia::disponibles).sum();
        }

        public long elegibles() {
            return existencias.stream().mapToLong(Existencia::elegibles).sum();
        }

        public long porVencer() {
            return existencias.stream().mapToLong(Existencia::porVencer).sum();
        }
    }

    public record Existencia(GrupoAbo abo, FactorRh rh, long disponibles, long elegibles, long porVencer) {
    }

    public record SolicitudUrgente(long id, String hospital, Componente componente, GrupoAbo abo, FactorRh rh, int saldo) {
    }

    public record UnidadPorVencer(long id, Componente componente, GrupoAbo abo, FactorRh rh, LocalDate vencimiento) {
    }
}
