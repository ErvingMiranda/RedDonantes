package ni.edu.uam.reddonantes.model;

public enum PrioridadSolicitud {
    NORMAL("Normal"),
    URGENTE("Urgente");

    private final String texto;

    PrioridadSolicitud(String texto) {
        this.texto = texto;
    }

    @Override
    public String toString() {
        return texto;
    }
}
