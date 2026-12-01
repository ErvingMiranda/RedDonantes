package ni.edu.uam.reddonantes.informes;

// Falla de JasperReports al compilar, llenar o exportar una plantilla. El mensaje se puede mostrar al operador.
public class InformeException extends RuntimeException {

    public InformeException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
