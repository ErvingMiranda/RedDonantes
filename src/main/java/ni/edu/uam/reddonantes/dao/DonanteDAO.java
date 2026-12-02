package ni.edu.uam.reddonantes.dao;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.TypedQuery;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.ResumenDonaciones;
import org.hibernate.Hibernate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Collectors;

// Sin borrado: la baja es lógica (Donante.darDeBaja) y la cuenta de aplicación no tiene DELETE (V002).
public class DonanteDAO extends DAOBase {

    // El departamento se trae en la misma consulta para poder mostrarlo después de cerrar el EntityManager.
    private static final String CONSULTA_BASE = "SELECT d FROM Donante d JOIN FETCH d.departamento";

    public DonanteDAO() {
    }

    public DonanteDAO(EntityManager emExterno) {
        super(emExterno);
    }

    public Optional<Donante> buscarPorId(Long id) {
        return ejecutar(em -> em.createQuery(CONSULTA_BASE + " WHERE d.id = :id", Donante.class)
                .setParameter("id", id)
                .getResultList().stream().findFirst());
    }

    public Optional<Donante> buscarPorCedula(String cedula) {
        return ejecutar(em -> em.createQuery(CONSULTA_BASE + " WHERE d.cedula = :cedula", Donante.class)
                .setParameter("cedula", cedula)
                .getResultList().stream().findFirst());
    }

    public List<Donante> filtrar(FiltroDonantes filtro) {
        return ejecutar(em -> {
            List<String> condiciones = new ArrayList<>();
            Map<String, Object> parametros = new HashMap<>();
            if (filtro.nombre() != null && !filtro.nombre().isBlank()) {
                // Busca en «nombres apellidos»; ! escapa los comodines % y _ que escriba el operador.
                condiciones.add("lower(concat(d.nombres, ' ', d.apellidos)) LIKE lower(:nombre) ESCAPE '!'");
                parametros.put("nombre", "%" + escaparLike(filtro.nombre().trim()) + "%");
            }
            if (filtro.grupoAbo() != null) {
                condiciones.add("d.grupoAbo = :grupoAbo");
                parametros.put("grupoAbo", filtro.grupoAbo());
            }
            if (filtro.factorRh() != null) {
                condiciones.add("d.factorRh = :factorRh");
                parametros.put("factorRh", filtro.factorRh());
            }
            if (filtro.departamentoId() != null) {
                condiciones.add("d.departamento.id = :departamentoId");
                parametros.put("departamentoId", filtro.departamentoId());
            }
            if (filtro.activo() != null) {
                condiciones.add("d.activo = :activo");
                parametros.put("activo", filtro.activo());
            }

            String jpql = CONSULTA_BASE
                    + (condiciones.isEmpty() ? "" : " WHERE " + String.join(" AND ", condiciones))
                    + " ORDER BY lower(d.apellidos), lower(d.nombres), d.id";
            TypedQuery<Donante> consulta = em.createQuery(jpql, Donante.class);
            parametros.forEach(consulta::setParameter);
            return consulta.getResultList();
        });
    }

    // flush() envía el INSERT dentro de la operación, para que un rechazo de la base (23505, 23514…) salga aquí.
    public Donante guardar(Donante donante) {
        return ejecutar(em -> {
            em.persist(donante);
            em.flush();
            return donante;
        });
    }

    // Bloquea la fila (FOR UPDATE) antes de aplicar los cambios: otra edición o baja del mismo donante espera
    // a que esta transacción termine. Así quien llama puede revalidar sobre el estado actual dentro de
    // «cambios»; si lanza una excepción, la transacción se revierte. Vacío si el donante no existe.
    public Optional<Donante> actualizar(Long id, Consumer<Donante> cambios) {
        return ejecutar(em -> {
            Donante donante = em.find(Donante.class, id, LockModeType.PESSIMISTIC_WRITE);
            if (donante == null) {
                return Optional.empty();
            }
            cambios.accept(donante);
            em.flush();
            Hibernate.initialize(donante.getDepartamento());
            return Optional.of(donante);
        });
    }

    public Optional<ResumenDonaciones> ultimaDonacion(Long donanteId) {
        return ejecutar(em -> Optional.ofNullable(em.find(ResumenDonaciones.class, donanteId)));
    }

    // Última donación de varios donantes en una sola consulta, para no consultar fila por fila en la tabla.
    // Quien nunca donó no aparece en el mapa.
    public Map<Long, LocalDate> ultimasDonaciones(Collection<Long> donanteIds) {
        if (donanteIds.isEmpty()) {
            return Map.of();
        }
        return ejecutar(em -> em.createQuery(
                        "SELECT r FROM ResumenDonaciones r "
                                + "WHERE r.donanteId IN :ids AND r.ultimaDonacion IS NOT NULL",
                        ResumenDonaciones.class)
                .setParameter("ids", donanteIds)
                .getResultList().stream()
                .collect(Collectors.toMap(ResumenDonaciones::getDonanteId, ResumenDonaciones::getUltimaDonacion)));
    }

    private static String escaparLike(String texto) {
        return texto.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
