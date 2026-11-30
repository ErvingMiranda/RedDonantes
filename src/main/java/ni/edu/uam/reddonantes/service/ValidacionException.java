package ni.edu.uam.reddonantes.service;

// Dato que no cumple una regla del módulo. Su mensaje está pensado para mostrarse tal cual al operador.
public class ValidacionException extends RuntimeException {

    public ValidacionException(String mensaje) {
        super(mensaje);
    }
}
