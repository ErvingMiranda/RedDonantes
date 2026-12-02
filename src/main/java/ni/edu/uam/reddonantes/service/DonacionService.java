package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.DonacionDAO;
import ni.edu.uam.reddonantes.dao.DonanteDAO;
import ni.edu.uam.reddonantes.model.Campania;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.DestinoUnidad;
import ni.edu.uam.reddonantes.model.Donacion;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.EstadoCampania;
import ni.edu.uam.reddonantes.model.ResumenDonaciones;
import ni.edu.uam.reddonantes.model.Sexo;
import ni.edu.uam.reddonantes.model.UnidadSanguinea;

import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

public class DonacionService {

    private static final System.Logger REGISTRO = System.getLogger(DonacionService.class.getName());
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int EDAD_MINIMA = 18;
    private static final int EDAD_MAXIMA = 65;

    private final DonacionDAO donacionDAO;
    private final DonanteDAO donanteDAO;

    public DonacionService() {
        this(new DonacionDAO(), new DonanteDAO());
    }

    public DonacionService(DonacionDAO donacionDAO, DonanteDAO donanteDAO) {
        this.donacionDAO = donacionDAO;
        this.donanteDAO = donanteDAO;
    }

    public List<Campania> listarCampaniasElegibles() {
        return conTraduccion(donacionDAO::listarCampaniasElegibles);
    }

    public ConsultaDonante consultarPorCedula(String cedula, LocalDate fechaDonacion) {
        String cedulaLimpia = DatosDonante.limpiar(cedula);
        if (cedulaLimpia == null) {
            throw new ValidacionException("Escriba la cédula del donante.");
        }
        String cedulaNormalizada = cedulaLimpia.toUpperCase();
        return conTraduccion(() -> {
            Donante donante = donanteDAO.buscarPorCedula(cedulaNormalizada)
                    .orElseThrow(() -> new ValidacionException("No hay un donante registrado con esa cédula."));
            ResumenDonaciones resumen = donanteDAO.ultimaDonacion(donante.getId()).orElse(null);
            LocalDate ultimaDonacion = resumen == null ? null : resumen.getUltimaDonacion();
            LocalDate fechaEvaluacion = fechaDonacion != null ? fechaDonacion : LocalDate.now();
            Aptitud aptitud = evaluarAptitud(donante, ultimaDonacion, fechaEvaluacion);
            List<Donacion> historial = donacionDAO.listarPorDonante(donante.getId());
            return new ConsultaDonante(donante, aptitud, historial);
        });
    }

    // Registra la donación y sus unidades en una sola transacción, bloqueando al donante (S1).
    public Donacion registrar(Long donanteId, Long campaniaId, LocalDate fechaDonacion,
                              Set<Componente> componentes, String observaciones) {
        if (donanteId == null) {
            throw new ValidacionException("Seleccione un donante antes de registrar la donación.");
        }
        if (fechaDonacion == null) {
            throw new ValidacionException("Elija la fecha de la donación.");
        }
        if (fechaDonacion.isAfter(LocalDate.now())) {
            throw new ValidacionException("La fecha de la donación no puede ser posterior a hoy.");
        }
        if (componentes == null || componentes.isEmpty()) {
            throw new ValidacionException("Marque al menos un componente sanguíneo.");
        }

        String obsLimpias = DatosDonante.limpiar(observaciones);
        Textos.limitar(obsLimpias, 300, "Las observaciones");
        Set<Componente> componentesCopia = EnumSet.copyOf(componentes);

        return conTraduccion(() -> {
            Donacion donacion = new Donacion();
            donacion.setFechaDonacion(fechaDonacion);
            donacion.setObservaciones(obsLimpias);

            return donacionDAO.registrarConBloqueo(donanteId, campaniaId, donacion,
                            (donante, ultimaDonacion) -> {
                                Aptitud aptitud = evaluarAptitud(donante, ultimaDonacion, fechaDonacion);
                                if (aptitud.estado() != Aptitud.Estado.APTO) {
                                    throw new ConflictoException("No se puede registrar la donación: " + aptitud.detalle());
                                }
                                if (campaniaId != null) {
                                    validarCampania(campaniaId);
                                }
                                // Limpia por si la lambda se reejecutara y agrega cada unidad a esta donación local.
                                donacion.getUnidades().clear();
                                for (Componente componente : componentesCopia) {
                                    UnidadSanguinea unidad = new UnidadSanguinea();
                                    unidad.setComponente(componente);
                                    unidad.setGrupoAbo(donante.getGrupoAbo());
                                    unidad.setFactorRh(donante.getFactorRh());
                                    unidad.setFechaVencimiento(calcularVencimiento(fechaDonacion, componente));
                                    unidad.setDestino(DestinoUnidad.DISPONIBLE);
                                    donacion.agregarUnidad(unidad);
                                }
                            })
                    .orElseThrow(() -> new ConflictoException("El donante o la campaña ya no existen en la base."));
        });
    }

    // Regla simulada de aptitud (compartida con Donantes).
    public static Aptitud evaluarAptitud(Donante donante, LocalDate ultimaDonacion, LocalDate fecha) {
        LocalDate referencia = fecha != null ? fecha : LocalDate.now();
        if (!donante.isActivo()) {
            return new Aptitud(Aptitud.Estado.NO_APTO, "el donante está inactivo (dado de baja).");
        }
        if (donante.getImpedimentoHasta() != null && !referencia.isAfter(donante.getImpedimentoHasta())) {
            String motivo = donante.getImpedimentoMotivo() != null ? " (" + donante.getImpedimentoMotivo() + ")" : "";
            return new Aptitud(Aptitud.Estado.NO_APTO,
                    "impedimento temporal vigente hasta el " + FORMATO_FECHA.format(donante.getImpedimentoHasta()) + motivo + ".");
        }
        int edad = Period.between(donante.getFechaNacimiento(), referencia).getYears();
        if (edad < EDAD_MINIMA || edad > EDAD_MAXIMA) {
            return new Aptitud(Aptitud.Estado.NO_APTO,
                    "fuera del rango de edad simulado (" + EDAD_MINIMA + " a " + EDAD_MAXIMA + " años).");
        }
        if (ultimaDonacion != null) {
            if (!referencia.isAfter(ultimaDonacion)) {
                return new Aptitud(Aptitud.Estado.NO_APTO,
                        "ya existe una donación registrada el " + FORMATO_FECHA.format(ultimaDonacion) + ".");
            }
            int mesesMinimos = donante.getSexo() == Sexo.F ? 4 : 3;
            LocalDate proximaFechaApta = ultimaDonacion.plusMonths(mesesMinimos);
            if (referencia.isBefore(proximaFechaApta)) {
                return new Aptitud(Aptitud.Estado.NO_APTO,
                        "debe esperar " + mesesMinimos + " meses desde su última donación ("
                                + FORMATO_FECHA.format(ultimaDonacion) + "). Apto desde el "
                                + FORMATO_FECHA.format(proximaFechaApta) + ".");
            }
        }
        return new Aptitud(Aptitud.Estado.APTO, "cumple los criterios simulados.");
    }

    // Regla simulada de caducidad al momento de registrar cada unidad.
    public static LocalDate calcularVencimiento(LocalDate fechaDonacion, Componente componente) {
        return switch (componente) {
            case GLOBULOS_ROJOS -> fechaDonacion.plusDays(42);
            case PLASMA -> fechaDonacion.plusDays(365);
            case PLAQUETAS -> fechaDonacion.plusDays(5);
        };
    }

    private void validarCampania(Long campaniaId) {
        boolean elegible = donacionDAO.listarCampaniasElegibles().stream()
                .anyMatch(c -> c.getId().equals(campaniaId)
                        && (c.getEstado() == EstadoCampania.EN_CURSO || c.getEstado() == EstadoCampania.FINALIZADA));
        if (!elegible) {
            throw new ConflictoException("La campaña seleccionada ya no está en curso ni finalizada.");
        }
    }

    static RuntimeException traducir(RuntimeException error) {
        if (error instanceof ValidacionException || error instanceof ServicioException) {
            return error;
        }
        String estado = ErrorBaseDatos.sqlState(error);
        String restriccion = ErrorBaseDatos.restriccion(error);
        if ("23505".equals(estado) && "uq_unidad_donacion_componente".equals(restriccion)) {
            return new ValidacionException("No se puede registrar dos unidades del mismo componente en una donación.");
        }
        if ("23503".equals(estado)) {
            if ("fk_donacion_donante".equals(restriccion)) {
                return new ConflictoException("El donante seleccionado ya no existe.");
            }
            if ("fk_donacion_campania".equals(restriccion)) {
                return new ConflictoException("La campaña seleccionada ya no existe.");
            }
        }
        if ("55P03".equals(estado)) {
            return new ConflictoException("Otro operador está registrando una donación para este donante en este momento.");
        }
        REGISTRO.log(System.Logger.Level.WARNING, "Error de base de datos en Donaciones (SQLSTATE " + estado + ")", error);
        return ErrorBaseDatos.traducir(error);
    }

    private static <T> T conTraduccion(Supplier<T> operacion) {
        try {
            return operacion.get();
        } catch (RuntimeException e) {
            throw traducir(e);
        }
    }

    public record ConsultaDonante(Donante donante, Aptitud aptitud, List<Donacion> historial) {
    }
}