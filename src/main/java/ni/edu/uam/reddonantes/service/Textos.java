package ni.edu.uam.reddonantes.service;

import java.util.regex.Pattern;

// Reglas de texto comunes a los servicios: espacios sobrantes, obligatorios y largo máximo de la columna.
final class Textos {

    // Caracteres que admite un teléfono de donante o de hospital: cifras, espacios, guiones, + y paréntesis.
    private static final Pattern FORMATO_TELEFONO = Pattern.compile("[0-9+() -]+");

    private Textos() {
    }

    static boolean esTelefonoValido(String telefono) {
        return FORMATO_TELEFONO.matcher(telefono).matches();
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
