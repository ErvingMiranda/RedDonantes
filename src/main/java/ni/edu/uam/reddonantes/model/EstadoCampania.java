package ni.edu.uam.reddonantes.model;

// Los mismos cuatro valores del CHECK ck_campania_estado (V001). El texto es el que ve el operador.
public enum EstadoCampania {
    PLANIFICADA("Planificada"),
    EN_CURSO("En curso"),
    FINALIZADA("Finalizada"),
    CANCELADA("Cancelada");

    private final String texto;

    EstadoCampania(String texto) {
        this.texto = texto;
    }

    @Override
    public String toString() {
        return texto;
    }
}
