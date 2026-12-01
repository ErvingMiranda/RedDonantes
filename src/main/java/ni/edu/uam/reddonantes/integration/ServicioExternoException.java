package ni.edu.uam.reddonantes.integration;

// Falla de un servicio REST externo, con un mensaje que se puede mostrar al operador tal cual.
public class ServicioExternoException extends RuntimeException {

    public ServicioExternoException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
