package ni.edu.uam.reddonantes.dao;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import ni.edu.uam.reddonantes.model.Campania;
import org.hibernate.Hibernate;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

// Sin borrado: la cuenta de aplicación no tiene DELETE (V002) y las donaciones referencian la campaña.
public class CampaniaDAO extends DAOBase {

    public CampaniaDAO() {
    }

    public CampaniaDAO(EntityManager emExterno) {
        super(emExterno);
    }

    // JOIN FETCH trae el departamento antes de cerrar el EntityManager; la tabla lo muestra después.
    public List<Campania> listar() {
        return ejecutar(em -> em.createQuery("SELECT c FROM Campania c JOIN FETCH c.departamento "
                        + "ORDER BY c.fechaInicio DESC, c.id DESC", Campania.class)
                .getResultList());
    }

    // flush() envía el INSERT dentro de la operación, para que un rechazo de la base (23503, 23514…) salga aquí.
    public Campania guardar(Campania campania) {
        return ejecutar(em -> {
            em.persist(campania);
            em.flush();
            return campania;
        });
    }

    // Bloquea la fila (FOR UPDATE) y aplica los cambios sobre la campaña gestionada, así el id no cambia y
    // otra edición simultánea espera a que esta termine. Vacío si la campaña no existe.
    public Optional<Campania> actualizar(Long id, Consumer<Campania> cambios) {
        return ejecutar(em -> {
            Campania campania = em.find(Campania.class, id, LockModeType.PESSIMISTIC_WRITE);
            if (campania == null) {
                return Optional.empty();
            }
            cambios.accept(campania);
            em.flush();
            Hibernate.initialize(campania.getDepartamento());
            return Optional.of(campania);
        });
    }
}
