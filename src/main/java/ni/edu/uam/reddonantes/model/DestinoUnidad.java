package ni.edu.uam.reddonantes.model;

public enum DestinoUnidad {
    DISPONIBLE("Disponible"),
    ASIGNADA("Asignada"),
    DESCARTADA("Descartada");

    private final String texto;

    DestinoUnidad(String texto) {
        this.texto = texto;
    }

    @Override
    public String toString() {
        return texto;
    }
}