package ni.edu.uam.reddonantes.service;

// Operación que no se pudo completar, con un mensaje para el operador. Si sinConexion es verdadero,
// la vista muestra el aviso de desconexión con «Reintentar»; si no, el aviso de error.
public class ServicioException extends RuntimeException {

    private final boolean sinConexion;

    public ServicioException(String mensaje) {
        this(mensaje, false, null);
    }

    public ServicioException(String mensaje, boolean sinConexion, Throwable causa) {
        super(mensaje, causa);
        this.sinConexion = sinConexion;
    }

    public boolean isSinConexion() {
        return sinConexion;
    }
}
