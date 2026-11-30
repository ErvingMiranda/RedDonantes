package ni.edu.uam.reddonantes.dao;

import jakarta.persistence.EntityManager;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.service.ValidacionException;

import java.util.List;

public class DepartamentoDAO {

    // Orden por id: es el orden en que V003 cargó el catálogo.
    public List<Departamento> listar() {
        EntityManager em = JPAUtil.crearEntityManager();
        try {
            return em.createQuery("SELECT d FROM Departamento d ORDER BY d.id", Departamento.class)
                    .getResultList();
        } finally {
            em.close();
        }
    }

    // Busca el departamento dentro de la transacción del llamador, para guardar una referencia que existe
    // y está gestionada por ese mismo EntityManager.
    static Departamento obtener(EntityManager em, Departamento departamento) {
        if (departamento == null || departamento.getId() == null) {
            throw new ValidacionException("Elija el departamento.");
        }
        Departamento encontrado = em.find(Departamento.class, departamento.getId());
        if (encontrado == null) {
            throw new ValidacionException("El departamento elegido no existe en el catálogo.");
        }
        return encontrado;
    }
}
