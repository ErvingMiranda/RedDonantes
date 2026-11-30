package ni.edu.uam.reddonantes.service;

// Separada de ValidacionException para que la vista marque el campo del nombre en lugar de un aviso general.
public class NombreDuplicadoException extends ValidacionException {

    public NombreDuplicadoException(String mensaje) {
        super(mensaje);
    }
}
