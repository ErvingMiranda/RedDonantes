package ni.edu.uam.reddonantes.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.time.LocalDate;

// Vista v_donante_ultima_donacion (V001), de solo lectura: una fila por donante, derivada de su historial.
@Entity
@Immutable
@Table(name = "v_donante_ultima_donacion")
public class ResumenDonaciones {

    @Id
    @Column(name = "donante_id")
    private Long donanteId;

    @Column(name = "ultima_donacion")
    private LocalDate ultimaDonacion;

    @Column(name = "total_donaciones", nullable = false)
    private int totalDonaciones;

    protected ResumenDonaciones() {
    }

    public Long getDonanteId() {
        return donanteId;
    }

    // Vacía si el donante nunca donó.
    public LocalDate getUltimaDonacion() {
        return ultimaDonacion;
    }

    public int getTotalDonaciones() {
        return totalDonaciones;
    }
}
