package ni.edu.uam.reddonantes.model;

public enum Componente {
    GLOBULOS_ROJOS("Glóbulos rojos"),
    PLASMA("Plasma"),
    PLAQUETAS("Plaquetas");

    private final String texto;

    Componente(String texto) {
        this.texto = texto;
    }

    @Override
    public String toString() {
        return texto;
    }
}
