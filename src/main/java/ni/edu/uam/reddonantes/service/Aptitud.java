package ni.edu.uam.reddonantes.service;

// Resultado de la regla de aptitud simulada (DonacionService.evaluarAptitud).
public record Aptitud(Estado estado, String detalle) {

    public enum Estado {
        PENDIENTE, APTO, NO_APTO
    }
}
