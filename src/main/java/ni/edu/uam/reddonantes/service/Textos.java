package ni.edu.uam.reddonantes.service;

// Reglas de texto comunes a los servicios: espacios sobrantes, obligatorios y largo máximo de la columna.
final class Textos {

    private Textos() {
    }

    // Quita los espacios de los extremos; un texto vacío queda como null para guardarse como NULL.
    static String recortar(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        return texto.trim();
    }

    static void exigir(String texto, String mensajeSiFalta) {
        if (texto == null || texto.isBlank()) {
            throw new ValidacionException(mensajeSiFalta);
        }
    }

    // El largo coincide con el varchar de la columna: así se avisa antes de que la base rechace el dato.
    static void limitar(String texto, int maximo, String campo) {
        if (texto != null && texto.length() > maximo) {
            throw new ValidacionException(campo + " no puede pasar de " + maximo + " caracteres.");
        }
    }
}
