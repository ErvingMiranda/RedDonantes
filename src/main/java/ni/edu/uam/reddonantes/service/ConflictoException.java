package ni.edu.uam.reddonantes.service;

// Lo que el operador tiene en pantalla ya no coincide con la base (otro operador lo cambió o ya no existe):
// la vista debe volver a cargar los datos actuales en lugar de reintentar.
public class ConflictoException extends ServicioException {

    public ConflictoException(String mensaje) {
        super(mensaje);
    }
}
