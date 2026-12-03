package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.DepartamentoDAO;
import ni.edu.uam.reddonantes.dao.DonanteDAO;
import ni.edu.uam.reddonantes.dao.FiltroDonantes;
import ni.edu.uam.reddonantes.dao.HospitalDAO;
import ni.edu.uam.reddonantes.dao.SolicitudDAO;
import ni.edu.uam.reddonantes.dao.SolicitudDAO.DatosSolicitud;
import ni.edu.uam.reddonantes.dao.SolicitudDAO.SolicitudConHistorial;
import ni.edu.uam.reddonantes.dao.SolicitudDAO.UnidadAsignada;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.DestinoUnidad;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.EstadoSolicitud;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.Hospital;
import ni.edu.uam.reddonantes.model.PrioridadSolicitud;
import ni.edu.uam.reddonantes.model.Solicitud;
import ni.edu.uam.reddonantes.model.UnidadSanguinea;
import ni.edu.uam.reddonantes.service.InventarioService.Unidad;

import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.function.Supplier;

public class SolicitudService {

    // Fecha de referencia aprobada: el día civil de Managua, la misma al proponer y al revalidar.
    public static final ZoneId ZONA = ZoneId.of("America/Managua");

    private static final System.Logger REGISTRO = System.getLogger(SolicitudService.class.getName());
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String SIN_CAMBIOS = " No se asignó ninguna unidad.";

    private final SolicitudDAO solicitudDAO;
    private final HospitalDAO hospitalDAO;
    private final InventarioService inventario;
    private final DonanteDAO donanteDAO;
    private final DonanteService donantes;
    private final Clock reloj;

    public SolicitudService() {
        this(new SolicitudDAO(), new HospitalDAO(), new InventarioService(), new DonanteDAO(), Clock.system(ZONA));
    }

    SolicitudService(SolicitudDAO solicitudDAO, HospitalDAO hospitalDAO, InventarioService inventario,
                     DonanteDAO donanteDAO, Clock reloj) {
        this.solicitudDAO = solicitudDAO;
        this.hospitalDAO = hospitalDAO;
        this.inventario = inventario;
        this.donanteDAO = donanteDAO;
        this.donantes = new DonanteService(donanteDAO, new DepartamentoDAO());
        this.reloj = reloj;
    }

    public LocalDate hoy() {
        return LocalDate.now(reloj.withZone(ZONA));
    }

    public List<DatosSolicitud> listar() {
        return ordenarParaAtencion(conTraduccion(solicitudDAO::listar));
    }

    // Una solicitud nueva solo se registra para un hospital activo.
    public List<Hospital> listarHospitalesActivos() {
        return conTraduccion(() -> hospitalDAO.listar().stream().filter(Hospital::isActivo).toList());
    }

    public static Map<CampoSolicitud, String> validar(NuevaSolicitud datos, LocalDate hoy) {
        Map<CampoSolicitud, String> errores = new EnumMap<>(CampoSolicitud.class);
        if (datos.hospitalId() == null) {
            errores.put(CampoSolicitud.HOSPITAL, "Elija el hospital.");
        }
        if (datos.componente() == null) {
            errores.put(CampoSolicitud.COMPONENTE, "Elija el componente.");
        }
        if (datos.grupoAbo() == null || datos.factorRh() == null) {
            errores.put(CampoSolicitud.GRUPO, "Elija el grupo del receptor.");
        }
        if (datos.cantidad() == null || datos.cantidad() <= 0) {
            errores.put(CampoSolicitud.CANTIDAD, "Escriba una cantidad entera mayor que cero.");
        }
        if (datos.prioridad() == null) {
            errores.put(CampoSolicitud.PRIORIDAD, "Elija la prioridad.");
        }
        if (datos.fecha() == null) {
            errores.put(CampoSolicitud.FECHA, "Elija la fecha de la solicitud.");
        } else if (datos.fecha().isAfter(hoy)) {
            errores.put(CampoSolicitud.FECHA, "La fecha no puede ser posterior a hoy.");
        }
        String observaciones = Textos.recortar(datos.observaciones());
        if (observaciones != null && observaciones.length() > 300) {
            errores.put(CampoSolicitud.OBSERVACIONES, "Las observaciones no pueden pasar de 300 caracteres.");
        }
        return errores;
    }

    // Devuelve el ID de la solicitud registrada. Saldo y estado iniciales los deriva la vista de la base.
    public long registrar(NuevaSolicitud datos) {
        Map<CampoSolicitud, String> errores = validar(datos, hoy());
        if (!errores.isEmpty()) {
            throw new ValidacionException(errores.values().iterator().next());
        }
        Solicitud solicitud = new Solicitud();
        solicitud.setComponente(datos.componente());
        solicitud.setGrupoAbo(datos.grupoAbo());
        solicitud.setFactorRh(datos.factorRh());
        solicitud.setCantidad(datos.cantidad());
        solicitud.setPrioridad(datos.prioridad());
        solicitud.setFechaSolicitud(datos.fecha());
        solicitud.setObservaciones(Textos.recortar(datos.observaciones()));
        return conTraduccion(() -> solicitudDAO.registrar(datos.hospitalId(), solicitud))
                .orElseThrow(() -> new ConflictoException(
                        "El hospital elegido ya no existe o fue desactivado. Elija otro de la lista actualizada."));
    }

    public DetalleSolicitud consultarDetalle(long solicitudId) {
        LocalDate hoy = hoy();
        SolicitudConHistorial detalle = conTraduccion(() -> solicitudDAO.buscarConHistorial(solicitudId))
                .orElseThrow(() -> solicitudInexistente(solicitudId));
        DatosSolicitud solicitud = detalle.solicitud();
        List<Unidad> propuestas = solicitud.saldo() > 0 ? proponer(solicitud, hoy) : List.of();
        return new DetalleSolicitud(solicitud, detalle.asignadas(), propuestas);
    }

    // Foto sin bloqueos: aparecer en la propuesta no reserva la unidad. Las existencias llegan de Inventario (F1)
    // ya elegibles para la fecha (destino DISPONIBLE y vencimiento >= hoy) y ordenadas por vencimiento e ID.
    List<Unidad> proponer(DatosSolicitud solicitud, LocalDate hoy) {
        return inventario.listarElegibles(solicitud.componente(), hoy).stream()
                .filter(unidad -> Compatibilidad.esCompatible(solicitud.componente(), solicitud.grupoAbo(),
                        solicitud.factorRh(), unidad.datos().grupoAbo(), unidad.datos().factorRh()))
                .toList();
    }

    /**
     * Asigna las unidades en una sola transacción (R5, S2–S4): bloquea la solicitud y las unidades por ID
     * ascendente, revalida saldo, destino, componente, compatibilidad y caducidad, y confirma solo si todo se
     * cumple. Ante cualquier cambio de otro operador revierte y lanza {@link ConflictoException}.
     */
    public ResultadoAsignacion asignar(long solicitudId, Collection<Long> idsUnidades) {
        if (idsUnidades == null || idsUnidades.isEmpty()) {
            throw new ValidacionException("Seleccione al menos una unidad para asignar.");
        }
        // Todas las asignaciones bloquean las unidades en el mismo orden, así dos operadores no se interbloquean.
        List<Long> ids = List.copyOf(new TreeSet<>(idsUnidades));
        if (ids.size() != idsUnidades.size()) {
            throw new ValidacionException("La selección repite una unidad.");
        }
        return conTraduccionAsignacion(() -> solicitudDAO.asignarConBloqueo(solicitudId, ids,
                (solicitud, saldo, unidades) -> {
                    OffsetDateTime ahora = OffsetDateTime.now(reloj.withZone(ZONA));
                    revalidar(solicitud, saldo, unidades, ahora.toLocalDate());
                    for (UnidadSanguinea unidad : unidades.values()) {
                        unidad.setDestino(DestinoUnidad.ASIGNADA);
                        unidad.setSolicitudId(solicitud.getId());
                        unidad.setFechaAsignacion(ahora);
                    }
                    return new ResultadoAsignacion(solicitudId, unidades.size(), saldo - unidades.size());
                }))
                .orElseThrow(() -> new ConflictoException("La solicitud " + codigoSolicitud(solicitudId)
                        + " ya no existe." + SIN_CAMBIOS));
    }

    // Se ejecuta con la solicitud y las unidades ya bloqueadas: lo que se lee aquí ya no puede cambiar.
    static void revalidar(Solicitud solicitud, int saldo, Map<Long, UnidadSanguinea> unidades, LocalDate hoy) {
        String codigo = codigoSolicitud(solicitud.getId());
        if (saldo <= 0) {
            throw new ConflictoException(codigo + " ya está completa: otro operador confirmó las unidades que "
                    + "faltaban." + SIN_CAMBIOS);
        }
        if (unidades.size() > saldo) {
            throw new ConflictoException("Seleccionó " + unidades.size() + " unidades y a " + codigo + " solo "
                    + (saldo == 1 ? "le falta 1." : "le faltan " + saldo + ".") + SIN_CAMBIOS
                    + " Revise la selección.");
        }
        for (Map.Entry<Long, UnidadSanguinea> entrada : unidades.entrySet()) {
            String problema = problemaDeUnidad(solicitud, entrada.getValue(), hoy);
            if (problema != null) {
                throw new ConflictoException(codigoUnidad(entrada.getKey()) + " " + problema + SIN_CAMBIOS
                        + " Revise las unidades propuestas y confirme de nuevo.");
            }
        }
    }

    private static String problemaDeUnidad(Solicitud solicitud, UnidadSanguinea unidad, LocalDate hoy) {
        if (unidad == null) {
            return "ya no existe en la base de datos.";
        }
        if (unidad.getDestino() == DestinoUnidad.ASIGNADA) {
            return Objects.equals(unidad.getSolicitudId(), solicitud.getId())
                    ? "ya está asignada a esta solicitud." : "ya fue asignada a otra solicitud.";
        }
        if (unidad.getDestino() == DestinoUnidad.DESCARTADA) {
            return "fue descartada.";
        }
        if (unidad.getComponente() != solicitud.getComponente()) {
            return "es de " + texto(unidad.getComponente()) + " y la solicitud pide " + texto(solicitud.getComponente()) + ".";
        }
        if (!Compatibilidad.esCompatible(solicitud.getComponente(), solicitud.getGrupoAbo(), solicitud.getFactorRh(),
                unidad.getGrupoAbo(), unidad.getFactorRh())) {
            return "(" + textoGrupo(unidad.getGrupoAbo(), unidad.getFactorRh()) + ") no es compatible con un receptor "
                    + textoGrupo(solicitud.getGrupoAbo(), solicitud.getFactorRh()) + " en la matriz simulada.";
        }
        // Decisión provisional: la unidad es elegible todo el día de su vencimiento.
        if (unidad.getFechaVencimiento().isBefore(hoy)) {
            return "venció el " + FORMATO_FECHA.format(unidad.getFechaVencimiento()) + ".";
        }
        return null;
    }

    // Candidatos orientativos ante un faltante urgente: no reservan nada ni sustituyen el criterio médico.
    public List<Candidato> consultarCandidatos(long solicitudId) {
        LocalDate hoy = hoy();
        DatosSolicitud solicitud = buscar(solicitudId);
        String motivo = DetalleSolicitud.motivoSinCandidatos(solicitud, proponer(solicitud, hoy).size());
        if (motivo != null) {
            throw new ValidacionException(motivo);
        }
        List<Donante> activos = conTraduccion(() -> donanteDAO.filtrar(new FiltroDonantes(null, null, null, null, true)));
        List<Donante> compatibles = activos.stream()
                .filter(donante -> Compatibilidad.esCompatible(solicitud.componente(), solicitud.grupoAbo(),
                        solicitud.factorRh(), donante.getGrupoAbo(), donante.getFactorRh()))
                .toList();
        // Misma regla y misma última donación que Donantes y Donaciones (entrega E).
        Map<Long, Aptitud> aptitudes = donantes.evaluarAptitudes(compatibles, hoy);
        return seleccionarCandidatos(solicitud, compatibles, aptitudes);
    }

    // Solo los aptos. Primero los del departamento del hospital y luego el resto, cada grupo en el orden
    // alfabético del DAO; la proximidad entre departamentos no está definida y no se calcula.
    static List<Candidato> seleccionarCandidatos(DatosSolicitud solicitud, List<Donante> donantes,
                                                 Map<Long, Aptitud> aptitudes) {
        return donantes.stream()
                .filter(donante -> aptitudes.get(donante.getId()).estado() == Aptitud.Estado.APTO)
                .map(donante -> new Candidato(donante.getId(), donante.getNombreCompleto(), donante.getTelefono(),
                        donante.getGrupoAbo(), donante.getFactorRh(), donante.getDepartamento().getNombre(),
                        Objects.equals(donante.getDepartamento().getId(), solicitud.departamentoId()),
                        aptitudes.get(donante.getId())))
                .sorted(Comparator.comparing(candidato -> !candidato.mismoDepartamento()))
                .toList();
    }

    // Orden de atención en la lista: con saldo antes que completas, urgentes primero y la más antigua primero.
    static List<DatosSolicitud> ordenarParaAtencion(List<DatosSolicitud> solicitudes) {
        return solicitudes.stream()
                .sorted(Comparator.comparing((DatosSolicitud solicitud) -> solicitud.estado() == EstadoSolicitud.COMPLETA)
                        .thenComparing(solicitud -> solicitud.prioridad() != PrioridadSolicitud.URGENTE)
                        .thenComparing(DatosSolicitud::fecha)
                        .thenComparing(DatosSolicitud::id))
                .toList();
    }

    public static String codigoSolicitud(long id) {
        return "SOL-%03d".formatted(id);
    }

    public static String codigoUnidad(long id) {
        return "U-%03d".formatted(id);
    }

    public static String textoGrupo(GrupoAbo abo, FactorRh rh) {
        return abo + (rh == FactorRh.POSITIVO ? "+" : "−");
    }

    private static String texto(Componente componente) {
        return componente.toString().toLowerCase(Locale.ROOT);
    }

    private DatosSolicitud buscar(long solicitudId) {
        return conTraduccion(() -> solicitudDAO.buscar(solicitudId))
                .orElseThrow(() -> solicitudInexistente(solicitudId));
    }

    private static ConflictoException solicitudInexistente(long solicitudId) {
        return new ConflictoException("La solicitud " + codigoSolicitud(solicitudId) + " ya no existe.");
    }

    private static <T> T conTraduccion(Supplier<T> operacion) {
        try {
            return operacion.get();
        } catch (ServicioException | ValidacionException e) {
            throw e;
        } catch (RuntimeException e) {
            REGISTRO.log(System.Logger.Level.WARNING,
                    "Error de base de datos en Solicitudes (SQLSTATE " + ErrorBaseDatos.sqlState(e) + ")", e);
            throw ErrorBaseDatos.traducir(e);
        }
    }

    private static <T> T conTraduccionAsignacion(Supplier<T> operacion) {
        try {
            return operacion.get();
        } catch (RuntimeException e) {
            throw traducirAsignacion(e);
        }
    }

    // Últimas barreras de la base (V001 y V004). El servicio ya revalidó con los bloqueos, así que llegar aquí
    // significa que otra operación ganó la carrera o que el esquema detectó algo que el servicio no previó.
    static RuntimeException traducirAsignacion(RuntimeException error) {
        if (error instanceof ServicioException || error instanceof ValidacionException) {
            return error;
        }
        String estado = ErrorBaseDatos.sqlState(error);
        String restriccion = ErrorBaseDatos.restriccion(error);
        String mensaje = mensajeServidor(error);
        RuntimeException traducido = switch (estado == null ? "" : estado) {
            case "23514" -> {
                if ("ck_unidad_destino_coherente".equals(restriccion)) {
                    yield new ConflictoException("La base de datos rechazó la asignación porque una unidad quedaría "
                            + "con datos incoherentes." + SIN_CAMBIOS);
                }
                if (mensaje.contains("destino terminal")) {
                    yield new ConflictoException("Otro operador asignó o descartó una de las unidades al mismo tiempo."
                            + SIN_CAMBIOS + " Revise las unidades propuestas y confirme de nuevo.");
                }
                if (mensaje.contains("solo pidió")) {
                    yield new ConflictoException("La solicitud ya no tiene saldo para esas unidades: otro operador "
                            + "asignó las que faltaban." + SIN_CAMBIOS);
                }
                yield new ConflictoException("La base de datos rechazó la asignación." + SIN_CAMBIOS);
            }
            case "23503" -> "fk_unidad_solicitud".equals(restriccion)
                    ? new ConflictoException("La base de datos rechazó la asignación: la unidad no es del componente "
                    + "de la solicitud o la solicitud ya no existe." + SIN_CAMBIOS)
                    : ErrorBaseDatos.traducir(error);
            case "55P03" -> new ConflictoException("Otro operador está asignando o descartando estas unidades. "
                    + "Espere unos segundos, revise los datos actualizados e intente de nuevo." + SIN_CAMBIOS);
            case "40P01", "40001" -> new ConflictoException("La asignación coincidió con otra operación. "
                    + "Revise los datos actualizados e intente de nuevo." + SIN_CAMBIOS);
            default -> ErrorBaseDatos.traducir(error);
        };
        REGISTRO.log(System.Logger.Level.WARNING, "Asignación rechazada por la base (SQLSTATE " + estado + ")", error);
        return traducido;
    }

    private static String mensajeServidor(Throwable error) {
        for (Throwable causa = error; causa != null && causa.getCause() != causa; causa = causa.getCause()) {
            if (causa instanceof SQLException sql && sql.getMessage() != null) {
                return sql.getMessage();
            }
        }
        return "";
    }

    public enum CampoSolicitud {
        HOSPITAL, COMPONENTE, GRUPO, CANTIDAD, PRIORIDAD, FECHA, OBSERVACIONES
    }

    // Lo que escribe el operador; la cantidad es null si el texto no era un entero.
    public record NuevaSolicitud(Long hospitalId, Componente componente, GrupoAbo grupoAbo, FactorRh factorRh,
                                 Integer cantidad, PrioridadSolicitud prioridad, LocalDate fecha,
                                 String observaciones) {
    }

    public record DetalleSolicitud(DatosSolicitud solicitud, List<UnidadAsignada> asignadas, List<Unidad> propuestas) {

        // Las primeras de la propuesta (las que vencen antes) que bastan para cubrir el saldo.
        public int sugeridas() {
            return Math.min(solicitud.saldo(), propuestas.size());
        }

        public int faltante() {
            return Math.max(0, solicitud.saldo() - propuestas.size());
        }

        public boolean admiteCandidatos() {
            return motivoSinCandidatos(solicitud, propuestas.size()) == null;
        }

        public String motivoSinCandidatos() {
            return motivoSinCandidatos(solicitud, propuestas.size());
        }

        // Los candidatos se consultan solo si la solicitud es urgente y el inventario elegible no la cubre.
        static String motivoSinCandidatos(DatosSolicitud solicitud, int elegibles) {
            if (solicitud.saldo() <= 0) {
                return "La solicitud está completa.";
            }
            if (solicitud.prioridad() != PrioridadSolicitud.URGENTE) {
                return "Los candidatos se consultan solo para solicitudes urgentes.";
            }
            if (elegibles >= solicitud.saldo()) {
                return "El inventario elegible cubre el saldo; no hace falta consultar candidatos.";
            }
            return null;
        }
    }

    public record ResultadoAsignacion(long solicitudId, int asignadas, int saldo) {
    }

    public record Candidato(long id, String nombre, String telefono, GrupoAbo grupoAbo, FactorRh factorRh,
                            String departamento, boolean mismoDepartamento, Aptitud aptitud) {
    }
}
