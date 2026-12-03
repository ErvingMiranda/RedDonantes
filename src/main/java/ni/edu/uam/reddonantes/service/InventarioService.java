package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.UnidadSanguineaDAO;
import ni.edu.uam.reddonantes.dao.UnidadSanguineaDAO.DatosUnidad;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.DestinoUnidad;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;

public class InventarioService {

    private static final System.Logger REGISTRO = System.getLogger(InventarioService.class.getName());
    private static final int LIMITE_MOTIVO = 200;
    private static final Pattern ESPACIOS_EN_EXTREMOS = Pattern.compile("(?U)^\\s+|\\s+\\z");

    private final UnidadSanguineaDAO unidadDAO = new UnidadSanguineaDAO();

    public List<Unidad> listar() {
        LocalDate hoy = LocalDate.now(SolicitudService.ZONA);
        return conTraduccion(() -> clasificar(unidadDAO.listar(), hoy));
    }

    /**
     * Existencias del componente, por vencimiento e ID. La consulta es una foto para F2.
     * Al asignar, se debe volver a verificar la elegibilidad con la unidad bloqueada.
     */
    public List<Unidad> listarElegibles(Componente componente, LocalDate fechaReferencia) {
        if (componente == null || fechaReferencia == null) {
            throw new ValidacionException("Indique un componente y una fecha para consultar existencias.");
        }
        return conTraduccion(() -> clasificar(unidadDAO.listarElegibles(componente, fechaReferencia), fechaReferencia));
    }

    // Regla simulada aprobada por el docente: el aviso «Por vencer» depende de cuánto dura cada componente.
    public static int diasDeAviso(Componente componente) {
        return switch (componente) {
            case PLAQUETAS -> 2;
            case GLOBULOS_ROJOS -> 7;
            case PLASMA -> 30;
        };
    }

    public static LocalDate finAvisoVencimiento(Componente componente, LocalDate hoy) {
        return hoy.plusDays(diasDeAviso(componente));
    }

    /** Último día en que alguna unidad, del componente que sea, puede estar «Por vencer». */
    public static LocalDate finAvisoVencimiento(LocalDate hoy) {
        int mayor = 0;
        for (Componente componente : Componente.values()) {
            mayor = Math.max(mayor, diasDeAviso(componente));
        }
        return hoy.plusDays(mayor);
    }

    public static Map<Componente, LocalDate> finesAvisoVencimiento(LocalDate hoy) {
        Map<Componente, LocalDate> fines = new EnumMap<>(Componente.class);
        for (Componente componente : Componente.values()) {
            fines.put(componente, finAvisoVencimiento(componente, hoy));
        }
        return fines;
    }

    public void descartar(long idUnidad, String motivo) {
        String motivoLimpio = validarMotivo(motivo);
        boolean encontrada = conTraduccion(() -> unidadDAO.descartarConBloqueo(idUnidad, unidad -> {
            if (unidad.getDestino() != DestinoUnidad.DISPONIBLE) {
                throw new ConflictoException("No se pudo descartar la unidad: ya está "
                        + (unidad.getDestino() == DestinoUnidad.ASIGNADA ? "asignada." : "descartada."));
            }
            unidad.setDestino(DestinoUnidad.DESCARTADA);
            unidad.setFechaDescarte(OffsetDateTime.now(ZoneOffset.UTC));
            unidad.setMotivoDescarte(motivoLimpio);
        }));
        if (!encontrada) {
            throw new ConflictoException("La unidad seleccionada ya no existe en la base de datos.");
        }
    }

    public static String validarMotivo(String motivo) {
        String limpio = motivo == null ? null : ESPACIOS_EN_EXTREMOS.matcher(motivo).replaceAll("");
        Textos.exigir(limpio, "Escriba el motivo del descarte.");
        if (limpio.codePointCount(0, limpio.length()) > LIMITE_MOTIVO) {
            throw new ValidacionException("El motivo no puede pasar de 200 caracteres.");
        }
        return limpio;
    }

    private static List<Unidad> clasificar(List<DatosUnidad> datos, LocalDate fechaReferencia) {
        return datos.stream().map(unidad -> Unidad.paraFecha(unidad, fechaReferencia)).toList();
    }

    private static <T> T conTraduccion(Supplier<T> operacion) {
        try {
            return operacion.get();
        } catch (ServicioException e) {
            throw e;
        } catch (RuntimeException e) {
            String estado = ErrorBaseDatos.sqlState(e);
            if ("55P03".equals(estado) || "40P01".equals(estado) || "40001".equals(estado)) {
                throw new ConflictoException("La operación coincidió con la de otro operador. Revise el inventario e intente de nuevo.");
            }
            REGISTRO.log(System.Logger.Level.WARNING, "Error de base de datos en Inventario (SQLSTATE " + estado + ")", e);
            throw ErrorBaseDatos.traducir(e);
        }
    }

    public enum Caducidad {
        VIGENTE("Vigente"), POR_VENCER("Por vencer"), VENCIDA("Vencida");

        private final String texto;

        Caducidad(String texto) {
            this.texto = texto;
        }

        @Override
        public String toString() {
            return texto;
        }
    }

    public record Unidad(DatosUnidad datos, long diasRestantes, Caducidad caducidad) {

        static Unidad paraFecha(DatosUnidad datos, LocalDate fechaReferencia) {
            long dias = ChronoUnit.DAYS.between(fechaReferencia, datos.fechaVencimiento());
            Caducidad caducidad = dias < 0 ? Caducidad.VENCIDA
                    : !datos.fechaVencimiento().isAfter(finAvisoVencimiento(datos.componente(), fechaReferencia))
                    ? Caducidad.POR_VENCER : Caducidad.VIGENTE;
            return new Unidad(datos, dias, caducidad);
        }

        public boolean elegible() {
            return datos.destino() == DestinoUnidad.DISPONIBLE && caducidad != Caducidad.VENCIDA;
        }
    }
}
