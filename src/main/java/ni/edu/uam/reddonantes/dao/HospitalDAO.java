package ni.edu.uam.reddonantes.dao;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import jakarta.persistence.TypedQuery;
import ni.edu.uam.reddonantes.model.Hospital;

import java.util.List;

public class HospitalDAO {

    // Incluye los inactivos: siguen en el catálogo para editarlos o volver a activarlos.
    public List<Hospital> listar() {
        EntityManager em = JPAUtil.crearEntityManager();
        try {
            return em.createQuery("SELECT h FROM Hospital h JOIN FETCH h.departamento ORDER BY h.nombre",
                            Hospital.class)
                    .getResultList();
        } finally {
            em.close();
        }
    }

    // uq_hospital_nombre distingue mayúsculas; esta consulta no, para que «Hospital A» y «hospital a»
    // cuenten como el mismo. Al editar se excluye el propio hospital.
    public boolean existeNombre(String nombre, Long idExcluido) {
        EntityManager em = JPAUtil.crearEntityManager();
        try {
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
        } finally {
            em.close();
        }
    }

    // Inserta el hospital si no tiene id; si lo tiene, lo actualiza conservando ese id.
    public Hospital guardar(Hospital hospital) {
        EntityManager em = JPAUtil.crearEntityManager();
        EntityTransaction tx = em.getTransaction();
        try {
            tx.begin();
            hospital.setDepartamento(DepartamentoDAO.obtener(em, hospital.getDepartamento()));

            Hospital guardado;
            if (hospital.getId() == null) {
                em.persist(hospital);
                guardado = hospital;
            } else {
                // merge con un id que no existe insertaría otra fila con id nuevo; por eso se comprueba antes.
                if (em.find(Hospital.class, hospital.getId()) == null) {
                    throw new IllegalStateException("El hospital " + hospital.getId() + " no existe en la base.");
                }
                guardado = em.merge(hospital);
            }

            tx.commit();
            return guardado;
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
