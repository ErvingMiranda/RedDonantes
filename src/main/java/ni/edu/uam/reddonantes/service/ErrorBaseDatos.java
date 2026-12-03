package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.ConfiguracionBDException;
import ni.edu.uam.reddonantes.dao.JPAUtil;
import org.hibernate.exception.ConstraintViolationException;

import java.io.IOException;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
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

    // Errores que no dependen del módulo: configuración, conexión, permisos, tiempos y restricciones sin un
    // mensaje propio. Cada servicio traduce antes sus casos (duplicados, reglas del esquema) y delega aquí el resto.
    static ServicioException traducir(RuntimeException error) {
        if (error instanceof ConfiguracionBDException) {
            return new ServicioException("La conexión con la base de datos no está configurada. " + error.getMessage(),
                    true, error);
        }
        String estado = sqlState(error);
        return switch (estado == null ? "" : estado) {
            case "23505" -> new ServicioException("Ya existe un registro con esos datos.", false, error);
            case "23514" -> new ServicioException(
                    "La base de datos rechazó los datos porque no cumplen una regla del registro.", false, error);
            case "23503" -> new ServicioException("Los datos hacen referencia a un registro que no existe.", false, error);
            case "23502" -> new ServicioException("Falta un dato obligatorio.", false, error);
            case "22001" -> new ServicioException("Uno de los datos es más largo de lo permitido.", false, error);
            case "55P03" -> new ServicioException(
                    "Otro operador está modificando este registro. Espere unos segundos e intente de nuevo.", false, error);
            case "40001", "40P01" -> new ServicioException(
                    "La operación coincidió con otra al mismo tiempo. Intente de nuevo.", false, error);
            case "57014" -> new ServicioException(
                    "La base de datos tardó demasiado en responder. Intente de nuevo.", false, error);
            case "42501" -> new ServicioException(
                    "La cuenta de la aplicación no tiene permiso para esta operación. Avise al equipo.", false, error);
            default -> traducirOtro(estado, error);
        };
    }

    // Clase 28: usuario o contraseña. Clases 08 (conexión), 53 (p. ej. demasiadas conexiones) y 57P (servidor
    // detenido), o un fallo de red sin SQLSTATE: no hay conexión y la vista ofrece «Reintentar».
    private static ServicioException traducirOtro(String estado, RuntimeException error) {
        if (estado != null && estado.startsWith("28")) {
            return new ServicioException("La base de datos rechazó el usuario o la contraseña de la conexión.", true, error);
        }
        if ((estado != null && (estado.startsWith("08") || estado.startsWith("53") || estado.startsWith("57P")))
                || esDeRed(error)) {
            // Tras una caída se cierra la fábrica, y con ella el pool: el siguiente intento («Reintentar») empieza
            // con conexiones nuevas.
            JPAUtil.cerrar();
            return new ServicioException("No hay conexión con la base de datos. Revise la red e intente de nuevo.",
                    true, error);
        }
        if (esperaAgotada(error)) {
            return new ServicioException("La base de datos está ocupada. Espere unos segundos e intente de nuevo.",
                    false, error);
        }
        return new ServicioException("No se pudo completar la operación. Intente de nuevo; si el problema sigue, "
                + "avise al equipo.", false, error);
    }

    // HikariCP no consiguió una conexión libre en todo el tiempo de espera (connectionTimeout). Llega sin SQLSTATE
    // porque la base sí responde; si no respondiera, traería la clase 08 y se trataría como desconexión.
    private static boolean esperaAgotada(Throwable error) {
        for (Throwable causa = error; causa != null; causa = siguiente(causa)) {
            if (causa instanceof SQLTransientConnectionException) {
                return true;
            }
        }
        return false;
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
