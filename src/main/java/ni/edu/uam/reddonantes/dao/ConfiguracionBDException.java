package ni.edu.uam.reddonantes.dao;

// Falta una variable de conexión o no es válida; el mensaje está pensado para mostrarse al operador.
public class ConfiguracionBDException extends IllegalStateException {

    public ConfiguracionBDException(String mensaje) {
        super(mensaje);
    }
}
