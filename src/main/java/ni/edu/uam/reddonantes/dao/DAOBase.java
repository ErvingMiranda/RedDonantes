package ni.edu.uam.reddonantes.dao;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;

import java.util.function.Function;

abstract class DAOBase {

    private final EntityManager emExterno;

    protected DAOBase() {
        this(null);
    }

    // Con un EntityManager externo, el DAO trabaja dentro de la transacción de quien lo creó, que es quien
    // confirma o revierte (la prueba T01 lo usa para revertirlo todo al final).
    protected DAOBase(EntityManager emExterno) {
        this.emExterno = emExterno;
    }

    // Un EntityManager y una transacción por operación: si algo falla, rollback() y se relanza el error original.
    protected <T> T ejecutar(Function<EntityManager, T> operacion) {
        if (emExterno != null) {
            return operacion.apply(emExterno);
        }
        EntityManager em = JPAUtil.crearEntityManager();
        EntityTransaction transaccion = em.getTransaction();
        try {
            transaccion.begin();
            T resultado = operacion.apply(em);
            transaccion.commit();
            return resultado;
        } catch (RuntimeException e) {
            if (transaccion.isActive()) {
                try {
                    transaccion.rollback();
                } catch (RuntimeException errorRollback) {
                    e.addSuppressed(errorRollback);
                }
            }
            throw e;
        } finally {
            em.close();
        }
    }
}
