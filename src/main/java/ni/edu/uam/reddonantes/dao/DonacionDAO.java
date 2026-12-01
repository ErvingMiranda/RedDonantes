package ni.edu.uam.reddonantes.dao;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import ni.edu.uam.reddonantes.model.Campania;
import ni.edu.uam.reddonantes.model.Donacion;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.EstadoCampania;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;

public class DonacionDAO extends DAOBase {

    public DonacionDAO() {
    }

    public DonacionDAO(EntityManager emExterno) {
        super(emExterno);
    }

    // Trae campaña y unidades en la misma consulta para mostrarlas en la tabla tras cerrar el EntityManager.
    public List<Donacion> listarPorDonante(Long donanteId) {
        return ejecutar(em -> em.createQuery(
                        "SELECT DISTINCT d FROM Donacion d "
                                + "LEFT JOIN FETCH d.campania "
                                + "LEFT JOIN FETCH d.unidades "
                                + "WHERE d.donante.id = :donanteId "
                                + "ORDER BY d.fechaDonacion DESC, d.id DESC",
                        Donacion.class)
                .setParameter("donanteId", donanteId)
                .getResultList());
    }

    // Para la constancia: donante con su departamento, campaña y unidades en una sola consulta.
    public Optional<Donacion> buscarConDetalle(Long id) {
        return ejecutar(em -> em.createQuery(
                        "SELECT d FROM Donacion d "
                                + "JOIN FETCH d.donante dn "
                                + "JOIN FETCH dn.departamento "
                                + "LEFT JOIN FETCH d.campania "
                                + "LEFT JOIN FETCH d.unidades "
                                + "WHERE d.id = :id",
                        Donacion.class)
                .setParameter("id", id)
                .getResultList().stream().findFirst());
    }

    // Solo campañas activas o cerradas; excluye PLANIFICADA y CANCELADA.
    public List<Campania> listarCampaniasElegibles() {
        return ejecutar(em -> em.createQuery(
                        "SELECT c FROM Campania c "
                                + "WHERE c.estado IN (:enCurso, :finalizada) "
                                + "ORDER BY c.fechaInicio DESC, c.id DESC",
                        Campania.class)
                .setParameter("enCurso", EstadoCampania.EN_CURSO)
                .setParameter("finalizada", EstadoCampania.FINALIZADA)
                .getResultList());
    }

    // Escenario S1 + R3: bloquea al donante (FOR UPDATE), revalida aptitud con la última donación real
    // en BD y guarda la donación junto con sus unidades en la misma transacción.
    public Optional<Donacion> registrarConBloqueo(Long donanteId, Long campaniaId, Donacion donacion,
                                                  BiConsumer<Donante, LocalDate> revalidarAptitud) {
        return ejecutar(em -> {
            Donante donante = em.find(Donante.class, donanteId, LockModeType.PESSIMISTIC_WRITE);
            if (donante == null) {
                return Optional.empty();
            }

            LocalDate ultimaDonacion = em.createQuery(
                            "SELECT MAX(d.fechaDonacion) FROM Donacion d WHERE d.donante.id = :id",
                            LocalDate.class)
                    .setParameter("id", donanteId)
                    .getSingleResult();

            // Si no es apto (o si otro operador acaba de registrar una donación), lanza excepción y revierte.
            revalidarAptitud.accept(donante, ultimaDonacion);

            donacion.setDonante(donante);
            if (campaniaId != null) {
                Campania campania = em.find(Campania.class, campaniaId);
                if (campania == null) {
                    return Optional.empty();
                }
                donacion.setCampania(campania);
            }

            // CascadeType.PERSIST guarda la donación y todas sus unidades en la misma transacción.
            em.persist(donacion);
            em.flush();
            return Optional.of(donacion);
        });
    }
}