package ni.edu.uam.reddonantes.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

// Vista v_solicitud_saldo (V001), de solo lectura: saldo y estado se calculan con las unidades ASIGNADAS,
// así no pueden contradecir el historial de cada unidad.
@Entity
@Immutable
@Table(name = "v_solicitud_saldo")
public class SaldoSolicitud {

    @Id
    @Column(name = "solicitud_id")
    private Long solicitudId;

    @Column(name = "cantidad", nullable = false)
    private int cantidad;

    @Column(name = "asignadas", nullable = false)
    private int asignadas;

    @Column(name = "saldo", nullable = false)
    private int saldo;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false)
    private EstadoSolicitud estado;

    protected SaldoSolicitud() {
    }

    public Long getSolicitudId() {
        return solicitudId;
    }

    public int getCantidad() {
        return cantidad;
    }

    public int getAsignadas() {
        return asignadas;
    }

    public int getSaldo() {
        return saldo;
    }

    public EstadoSolicitud getEstado() {
        return estado;
    }
}
