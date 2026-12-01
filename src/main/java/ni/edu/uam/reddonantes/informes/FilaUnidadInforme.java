package ni.edu.uam.reddonantes.informes;

import java.time.LocalDate;

// Fila de inventario-vencimientos.jrxml. La caducidad ya viene calculada por InventarioService para la fecha de
// corte del informe, así que el PDF y la pantalla de Inventario aplican la misma regla.
public class FilaUnidadInforme {

    private final Long idUnidad;
    private final String codigo;
    private final String componente;
    private final String grupo;
    private final LocalDate fechaVencimiento;
    private final Integer diasRestantes;
    private final String caducidad;
    private final Boolean vencida;
    private final Boolean porVencer;
    private final Boolean elegible;

    public FilaUnidadInforme(Long idUnidad, String codigo, String componente, String grupo, LocalDate fechaVencimiento,
                             Integer diasRestantes, String caducidad, Boolean vencida, Boolean porVencer,
                             Boolean elegible) {
        this.idUnidad = idUnidad;
        this.codigo = codigo;
        this.componente = componente;
        this.grupo = grupo;
        this.fechaVencimiento = fechaVencimiento;
        this.diasRestantes = diasRestantes;
        this.caducidad = caducidad;
        this.vencida = vencida;
        this.porVencer = porVencer;
        this.elegible = elegible;
    }

    public Long getIdUnidad() {
        return idUnidad;
    }

    public String getCodigo() {
        return codigo;
    }

    public String getComponente() {
        return componente;
    }

    public String getGrupo() {
        return grupo;
    }

    public LocalDate getFechaVencimiento() {
        return fechaVencimiento;
    }

    public Integer getDiasRestantes() {
        return diasRestantes;
    }

    public String getCaducidad() {
        return caducidad;
    }

    public Boolean getVencida() {
        return vencida;
    }

    public Boolean getPorVencer() {
        return porVencer;
    }

    public Boolean getElegible() {
        return elegible;
    }
}
