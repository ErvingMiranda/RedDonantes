package ni.edu.uam.reddonantes.dao;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import ni.edu.uam.reddonantes.model.Campania;

import java.util.List;

public class CampaniaDAO {

    // JOIN FETCH trae el departamento antes de cerrar el EntityManager; la tabla lo muestra después.
    public List<Campania> listar() {
        EntityManager em = JPAUtil.crearEntityManager();
        try {
            return em.createQuery("SELECT c FROM Campania c JOIN FETCH c.departamento "
                            + "ORDER BY c.fechaInicio DESC, c.id DESC", Campania.class)
                    .getResultList();
        } finally {
            em.close();
        }
    }

    // Inserta la campaña si no tiene id; si lo tiene, la actualiza conservando ese id.
    public Campania guardar(Campania campania) {
        EntityManager em = JPAUtil.crearEntityManager();
        EntityTransaction tx = em.getTransaction();
        try {
            tx.begin();
            campania.setDepartamento(DepartamentoDAO.obtener(em, campania.getDepartamento()));

            Campania guardada;
            if (campania.getId() == null) {
                em.persist(campania);
                guardada = campania;
            } else {
                // merge con un id que no existe insertaría otra fila con id nuevo; por eso se comprueba antes.
                if (em.find(Campania.class, campania.getId()) == null) {
                    throw new IllegalStateException("La campaña " + campania.getId() + " no existe en la base.");
                }
                guardada = em.merge(campania);
            }

            tx.commit();
            return guardada;
        } catch (RuntimeException e) {
            if (tx.isActive()) {
                tx.rollback();
            }
            throw e;
        } finally {
            em.close();
        }
    }
}
