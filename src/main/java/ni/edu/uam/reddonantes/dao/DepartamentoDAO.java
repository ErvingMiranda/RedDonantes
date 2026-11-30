package ni.edu.uam.reddonantes.dao;

import jakarta.persistence.EntityManager;
import ni.edu.uam.reddonantes.model.Departamento;

import java.util.List;

public class DepartamentoDAO extends DAOBase {

    public DepartamentoDAO() {
    }

    public DepartamentoDAO(EntityManager emExterno) {
        super(emExterno);
    }

    // Orden de V003, el mismo que usan los combos de las vistas.
    public List<Departamento> listar() {
        return ejecutar(em -> em.createQuery("SELECT d FROM Departamento d ORDER BY d.id", Departamento.class)
                .getResultList());
    }
}
