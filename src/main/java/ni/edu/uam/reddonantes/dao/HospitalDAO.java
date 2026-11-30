package ni.edu.uam.reddonantes.dao;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.TypedQuery;
import ni.edu.uam.reddonantes.model.Hospital;
import org.hibernate.Hibernate;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

// Sin borrado: un hospital se desactiva (activo = false) y sus solicitudes conservan la referencia.
public class HospitalDAO extends DAOBase {

    public HospitalDAO() {
    }

    public HospitalDAO(EntityManager emExterno) {
        super(emExterno);
    }

    // Incluye los inactivos: siguen en el catálogo para editarlos o volver a activarlos.
    public List<Hospital> listar() {
        return ejecutar(em -> em.createQuery("SELECT h FROM Hospital h JOIN FETCH h.departamento ORDER BY h.nombre",
                        Hospital.class)
                .getResultList());
    }

    // uq_hospital_nombre distingue mayúsculas; esta consulta no, para que «Hospital A» y «hospital a»
    // cuenten como el mismo. Al editar se excluye el propio hospital.
    public boolean existeNombre(String nombre, Long idExcluido) {
        return ejecutar(em -> {
            // El filtro por id se añade solo si hace falta: PostgreSQL no admite un parámetro nulo sin tipo.
            String jpql = "SELECT COUNT(h) FROM Hospital h WHERE LOWER(TRIM(h.nombre)) = LOWER(:nombre)";
            if (idExcluido != null) {
                jpql += " AND h.id <> :idExcluido";
            }
            TypedQuery<Long> consulta = em.createQuery(jpql, Long.class);
            consulta.setParameter("nombre", nombre.trim());
            if (idExcluido != null) {
                consulta.setParameter("idExcluido", idExcluido);
            }
            return consulta.getSingleResult() > 0;
        });
    }

    // flush() envía el INSERT dentro de la operación, para que un rechazo de la base (23505, 23503…) salga aquí.
    public Hospital guardar(Hospital hospital) {
        return ejecutar(em -> {
            em.persist(hospital);
            em.flush();
            return hospital;
        });
    }

    // Bloquea la fila (FOR UPDATE) y aplica los cambios sobre el hospital gestionado, así el id no cambia y
    // otra edición simultánea espera a que esta termine. Vacío si el hospital no existe.
    public Optional<Hospital> actualizar(Long id, Consumer<Hospital> cambios) {
        return ejecutar(em -> {
            Hospital hospital = em.find(Hospital.class, id, LockModeType.PESSIMISTIC_WRITE);
            if (hospital == null) {
                return Optional.empty();
            }
            cambios.accept(hospital);
            em.flush();
            Hibernate.initialize(hospital.getDepartamento());
            return Optional.of(hospital);
        });
    }
}
