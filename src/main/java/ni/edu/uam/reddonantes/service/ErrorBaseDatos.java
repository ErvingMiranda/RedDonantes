package ni.edu.uam.reddonantes.service;

import org.hibernate.exception.ConstraintViolationException;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Locale;

// Lee la causa de un error de JPA: Hibernate envuelve la SQLException del driver en una o más excepciones.
final class ErrorBaseDatos {

    private ErrorBaseDatos() {
    }

    static String sqlState(Throwable error) {
        for (Throwable causa = error; causa != null; causa = siguiente(causa)) {
            if (causa instanceof SQLException sql && sql.getSQLState() != null) {
                return sql.getSQLState();
            }
        }
        return null;
    }

    static String restriccion(Throwable error) {
        for (Throwable causa = error; causa != null; causa = siguiente(causa)) {
            if (causa instanceof ConstraintViolationException violacion && violacion.getConstraintName() != null) {
                return violacion.getConstraintName().toLowerCase(Locale.ROOT);
            }
        }
        return null;
    }

    static boolean esDeRed(Throwable error) {
        for (Throwable causa = error; causa != null; causa = siguiente(causa)) {
            if (causa instanceof IOException) {
                return true;
            }
        }
        return false;
    }

    private static Throwable siguiente(Throwable causa) {
        return causa.getCause() == causa ? null : causa.getCause();
    }
}
