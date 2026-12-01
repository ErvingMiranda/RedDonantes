package ni.edu.uam.reddonantes.dao;

import jakarta.persistence.LockModeType;
import jakarta.persistence.Tuple;
import jakarta.persistence.TypedQuery;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.DestinoUnidad;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.UnidadSanguinea;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

public class UnidadSanguineaDAO extends DAOBase {

    private static final String CONSULTA_UNIDADES = """
            SELECT u.id AS id, u.componente AS componente, u.grupoAbo AS grupoAbo, u.factorRh AS factorRh,
                   u.fechaVencimiento AS vencimiento, u.destino AS destino, u.motivoDescarte AS motivo
            FROM UnidadSanguinea u
            """;

    public List<DatosUnidad> listar() {
        return ejecutar(em -> datosDe(em.createQuery(CONSULTA_UNIDADES + "ORDER BY u.id", Tuple.class)
                .getResultList()));
    }

    public List<DatosUnidad> listarElegibles(Componente componente, LocalDate fechaReferencia) {
        return ejecutar(em -> datosDe(em.createQuery(CONSULTA_UNIDADES + """
                        WHERE u.componente = :componente AND u.destino = :destino
                            AND u.fechaVencimiento >= :fechaReferencia
                        ORDER BY u.fechaVencimiento, u.id
                        """, Tuple.class)
                .setParameter("componente", componente)
                .setParameter("destino", DestinoUnidad.DISPONIBLE)
                .setParameter("fechaReferencia", fechaReferencia)
                .getResultList()));
    }

    // Existencias para el informe de vencimientos: solo DISPONIBLE, con el rango de vencimiento incluido en ambos
    // extremos. Un componente o un grupo nulo no filtra.
    public List<DatosUnidad> listarDisponiblesPorVencimiento(LocalDate desde, LocalDate hasta, Componente componente,
                                                            GrupoAbo grupoAbo, FactorRh factorRh) {
        return ejecutar(em -> {
            StringBuilder jpql = new StringBuilder(CONSULTA_UNIDADES).append("""
                    WHERE u.destino = :destino AND u.fechaVencimiento BETWEEN :desde AND :hasta
                    """);
            if (componente != null) {
                jpql.append(" AND u.componente = :componente");
            }
            if (grupoAbo != null) {
                jpql.append(" AND u.grupoAbo = :grupoAbo AND u.factorRh = :factorRh");
            }
            TypedQuery<Tuple> consulta = em.createQuery(jpql.append(" ORDER BY u.fechaVencimiento, u.id").toString(),
                            Tuple.class)
                    .setParameter("destino", DestinoUnidad.DISPONIBLE)
                    .setParameter("desde", desde)
                    .setParameter("hasta", hasta);
            if (componente != null) {
                consulta.setParameter("componente", componente);
            }
            if (grupoAbo != null) {
                consulta.setParameter("grupoAbo", grupoAbo).setParameter("factorRh", factorRh);
            }
            return datosDe(consulta.getResultList());
        });
    }

    private static List<DatosUnidad> datosDe(List<Tuple> filas) {
        return filas.stream().map(fila -> new DatosUnidad(
                fila.get("id", Long.class), fila.get("componente", Componente.class), fila.get("grupoAbo", GrupoAbo.class),
                fila.get("factorRh", FactorRh.class), fila.get("vencimiento", LocalDate.class),
                fila.get("destino", DestinoUnidad.class), fila.get("motivo", String.class))).toList();
    }

    // Con un EntityManager nuevo, se lee el destino después de adquirir el bloqueo de la fila.
    public boolean descartarConBloqueo(long idUnidad, Consumer<UnidadSanguinea> descartar) {
        return ejecutar(em -> {
            UnidadSanguinea unidad = em.find(UnidadSanguinea.class, idUnidad, LockModeType.PESSIMISTIC_WRITE);
            if (unidad == null) {
                return false;
            }
            descartar.accept(unidad);
            return true;
        });
    }

    public record DatosUnidad(Long id, Componente componente, GrupoAbo grupoAbo, FactorRh factorRh,
                              LocalDate fechaVencimiento, DestinoUnidad destino, String motivoDescarte) {
    }
}
