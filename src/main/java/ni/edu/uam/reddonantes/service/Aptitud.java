package ni.edu.uam.reddonantes.service;

// Resultado de la regla de aptitud simulada. Mientras no se integre Donaciones (E), siempre está pendiente.
public record Aptitud(Estado estado, String detalle) {

    public enum Estado {
        PENDIENTE, APTO, NO_APTO
    }

    public static Aptitud pendiente() {
        return new Aptitud(Estado.PENDIENTE, "se calcula al integrar Donaciones (E)");
    }
}
