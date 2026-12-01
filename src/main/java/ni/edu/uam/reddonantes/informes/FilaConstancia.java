package ni.edu.uam.reddonantes.informes;

import java.time.LocalDate;

// Fila de constancia-donacion.jrxml: una donación con su donante, campaña y unidades ya formateadas.
public class FilaConstancia {

    private final Long idDonacion;
    private final LocalDate fechaDonacion;
    private final String donante;
    private final String cedula;
    private final String grupo;
    private final String campania;
    private final String unidades;
    private final Integer cantidadUnidades;
    private final String observaciones;

    public FilaConstancia(Long idDonacion, LocalDate fechaDonacion, String donante, String cedula, String grupo,
                          String campania, String unidades, Integer cantidadUnidades, String observaciones) {
        this.idDonacion = idDonacion;
        this.fechaDonacion = fechaDonacion;
        this.donante = donante;
        this.cedula = cedula;
        this.grupo = grupo;
        this.campania = campania;
        this.unidades = unidades;
        this.cantidadUnidades = cantidadUnidades;
        this.observaciones = observaciones;
    }

    public Long getIdDonacion() {
        return idDonacion;
    }

    public LocalDate getFechaDonacion() {
        return fechaDonacion;
    }

    public String getDonante() {
        return donante;
    }

    public String getCedula() {
        return cedula;
    }

    public String getGrupo() {
        return grupo;
    }

    public String getCampania() {
        return campania;
    }

    public String getUnidades() {
        return unidades;
    }

    public Integer getCantidadUnidades() {
        return cantidadUnidades;
    }

    public String getObservaciones() {
        return observaciones;
    }
}
