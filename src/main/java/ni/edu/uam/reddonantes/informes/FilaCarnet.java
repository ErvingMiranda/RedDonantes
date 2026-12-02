package ni.edu.uam.reddonantes.informes;

// Fila de carnet-donante.jrxml. JRBeanCollectionDataSource lee cada campo por su getter.
public class FilaCarnet {

    private final Long idDonante;
    private final String nombreCompleto;
    private final String cedula;
    private final String grupo;
    private final String departamento;

    public FilaCarnet(Long idDonante, String nombreCompleto, String cedula, String grupo, String departamento) {
        this.idDonante = idDonante;
        this.nombreCompleto = nombreCompleto;
        this.cedula = cedula;
        this.grupo = grupo;
        this.departamento = departamento;
    }

    public Long getIdDonante() {
        return idDonante;
    }

    public String getNombreCompleto() {
        return nombreCompleto;
    }

    public String getCedula() {
        return cedula;
    }

    public String getGrupo() {
        return grupo;
    }

    public String getDepartamento() {
        return departamento;
    }
}
