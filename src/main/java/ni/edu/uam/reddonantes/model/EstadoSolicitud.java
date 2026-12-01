package ni.edu.uam.reddonantes.model;

// No se guarda: v_solicitud_saldo lo deriva de las unidades asignadas.
public enum EstadoSolicitud {
    PENDIENTE("Pendiente"),
    PARCIAL("Parcial"),
    COMPLETA("Completa");

    private final String texto;

    EstadoSolicitud(String texto) {
        this.texto = texto;
    }

    @Override
    public String toString() {
        return texto;
    }
}
