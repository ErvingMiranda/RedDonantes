package ni.edu.uam.reddonantes.service;

import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Decide si una prueba puede confirmar escrituras: solo en un PostgreSQL local que además se declaró desechable
// en BD_PRUEBA_URL (la convención de DonantesConflictoIT). Ante cualquier duda la respuesta es no.
final class BaseDesechable {

    // Un solo host local, puerto opcional y nombre de base; nada de varios hosts ni usuario@host.
    private static final Pattern URL_LOCAL = Pattern.compile(
            "jdbc:postgresql://(localhost|127\\.0\\.0\\.1)(:[0-9]{1,5})?/([A-Za-z0-9_]+)(\\?(.*))?");
    // pgjdbc acepta parámetros que cambian el destino (host, PGHOST, service…): solo se admiten los de TLS
    // que JPAUtil exige en BD_URL.
    private static final Set<String> PARAMETROS_PERMITIDOS = Set.of("sslmode", "sslrootcert");

    private BaseDesechable() {
    }

    static boolean permiteEscrituras(String bdUrl, String bdPruebaUrl) {
        String base = baseLocal(bdUrl);
        return base != null && base.equals(baseLocal(bdPruebaUrl));
    }

    // Para las pruebas que abren su propia conexión solo con BD_PRUEBA_URL (DonantesConflictoIT): la misma regla.
    static boolean esLocal(String url) {
        return baseLocal(url) != null;
    }

    // «host:puerto/base» si la URL apunta sin duda a una base local; null en cualquier otro caso.
    private static String baseLocal(String url) {
        if (url == null) {
            return null;
        }
        Matcher partes = URL_LOCAL.matcher(url);
        if (!partes.matches() || !parametrosPermitidos(partes.group(5))) {
            return null;
        }
        String puerto = partes.group(2) == null ? ":5432" : partes.group(2);
        return partes.group(1) + puerto + "/" + partes.group(3);
    }

    private static boolean parametrosPermitidos(String parametros) {
        if (parametros == null) {
            return true;
        }
        for (String par : parametros.split("&", -1)) {
            int igual = par.indexOf('=');
            if (igual <= 0 || !PARAMETROS_PERMITIDOS.contains(par.substring(0, igual))) {
                return false;
            }
        }
        return true;
    }
}
