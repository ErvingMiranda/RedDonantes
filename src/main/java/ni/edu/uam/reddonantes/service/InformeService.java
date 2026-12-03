package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.DonacionDAO;
import ni.edu.uam.reddonantes.dao.DonanteDAO;
import ni.edu.uam.reddonantes.dao.UnidadSanguineaDAO;
import ni.edu.uam.reddonantes.informes.FilaCarnet;
import ni.edu.uam.reddonantes.informes.FilaConstancia;
import ni.edu.uam.reddonantes.informes.FilaUnidadInforme;
import ni.edu.uam.reddonantes.informes.InformeException;
import ni.edu.uam.reddonantes.informes.MotorInformes;
import ni.edu.uam.reddonantes.informes.MotorInformes.Plantilla;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.Donacion;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.UnidadSanguinea;
import ni.edu.uam.reddonantes.service.InventarioService.Caducidad;
import ni.edu.uam.reddonantes.service.InventarioService.Unidad;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Prepara los tres PDF de la entrega G: consulta las filas con los DAO, las pasa a MotorInformes y entrega el PDF
 * en memoria. La vista previa y guardar() reciben el mismo informe preparado.
 */
public class InformeService {

    private static final System.Logger REGISTRO = System.getLogger(InformeService.class.getName());

    private final DonanteDAO donanteDAO;
    private final DonacionDAO donacionDAO;
    private final UnidadSanguineaDAO unidadDAO;
    private final MotorInformes motor;
    private final Clock reloj;

    public InformeService() {
        this(new DonanteDAO(), new DonacionDAO(), new UnidadSanguineaDAO(), new MotorInformes(),
                Clock.system(SolicitudService.ZONA));
    }

    public InformeService(DonanteDAO donanteDAO, DonacionDAO donacionDAO, UnidadSanguineaDAO unidadDAO,
                          MotorInformes motor, Clock reloj) {
        this.donanteDAO = donanteDAO;
        this.donacionDAO = donacionDAO;
        this.unidadDAO = unidadDAO;
        this.motor = motor;
        this.reloj = reloj.withZone(SolicitudService.ZONA);
    }

    public InformePreparado prepararCarnet(Long idDonante) {
        if (idDonante == null || idDonante <= 0) {
            throw new ValidacionException("Seleccione un donante guardado para generar su carnet.");
        }
        Donante donante = conTraduccion(() -> donanteDAO.buscarPorId(idDonante))
                .orElseThrow(() -> new ValidacionException("El donante N.º " + idDonante
                        + " ya no existe en la base de datos. Recargue la lista."));
        if (!donante.isActivo()) {
            throw new ValidacionException("El donante está dado de baja. Reactívelo para emitir su carnet.");
        }
        FilaCarnet fila = new FilaCarnet(donante.getId(), donante.getNombreCompleto(), donante.getCedula(),
                textoGrupo(donante.getGrupoAbo(), donante.getFactorRh()), donante.getDepartamento().getNombre());
        Map<String, Object> parametros = new HashMap<>();
        parametros.put("P_ID_DONANTE", idDonante);
        parametros.put("P_FECHA_EMISION", LocalDate.now(reloj));
        byte[] pdf = generar(Plantilla.CARNET, parametros, List.of(fila));
        return new InformePreparado("carnet-donante-" + idDonante + ".pdf", pdf, 1,
                "Carnet de " + donante.getNombreCompleto());
    }

    /** Lee el número que el operador escribió o eligió en el historial de Donaciones. */
    public static long leerNumeroDonacion(String texto) {
        String limpio = texto == null ? "" : texto.strip();
        if (limpio.isEmpty()) {
            throw new ValidacionException("Escriba el número de la donación o elíjala en el historial.");
        }
        if (!limpio.matches("[0-9]{1,18}") || Long.parseLong(limpio) == 0) {
            throw new ValidacionException("El número de donación es un entero mayor que cero (por ejemplo, 12).");
        }
        return Long.parseLong(limpio);
    }

    public InformePreparado prepararConstancia(Long idDonacion) {
        if (idDonacion == null || idDonacion <= 0) {
            throw new ValidacionException("El número de donación es un entero mayor que cero (por ejemplo, 12).");
        }
        Donacion donacion = conTraduccion(() -> donacionDAO.buscarConDetalle(idDonacion))
                .orElseThrow(() -> new ValidacionException("No existe la donación N.º " + idDonacion + "."));
        Donante donante = donacion.getDonante();
        List<UnidadSanguinea> unidades = donacion.getUnidades().stream()
                .sorted(Comparator.comparing(UnidadSanguinea::getComponente).thenComparing(UnidadSanguinea::getId))
                .toList();
        String textoUnidades = unidades.stream()
                .map(unidad -> unidad.getComponente() + " (" + codigoUnidad(unidad.getId()) + ")")
                .collect(Collectors.joining(", "));
        FilaConstancia fila = new FilaConstancia(donacion.getId(), donacion.getFechaDonacion(),
                donante.getNombreCompleto(), donante.getCedula(), textoGrupo(donante.getGrupoAbo(), donante.getFactorRh()),
                donacion.getCampania() == null ? "Sin campaña" : donacion.getCampania().getNombre(),
                textoUnidades, unidades.size(), donacion.getObservaciones());
        Map<String, Object> parametros = new HashMap<>();
        parametros.put("P_ID_DONACION", idDonacion);
        parametros.put("P_FECHA_EMISION", LocalDate.now(reloj));
        byte[] pdf = generar(Plantilla.CONSTANCIA, parametros, List.of(fila));
        return new InformePreparado("constancia-donacion-" + idDonacion + ".pdf", pdf, 1,
                "Constancia de la donación N.º " + idDonacion);
    }

    /** Misma regla para el diálogo de Inventario y para el servicio. */
    public static void validarRango(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null) {
            throw new ValidacionException("Elija la fecha inicial y la final del rango de vencimiento.");
        }
        if (desde.isAfter(hasta)) {
            throw new ValidacionException("La fecha inicial no puede ser posterior a la final.");
        }
    }

    public InformePreparado prepararInventario(FiltroInventario filtro) {
        if (filtro == null) {
            throw new ValidacionException("Elija la fecha inicial y la final del rango de vencimiento.");
        }
        validarRango(filtro.desde(), filtro.hasta());
        if ((filtro.grupoAbo() == null) != (filtro.factorRh() == null)) {
            throw new ValidacionException("Elija el grupo completo (ABO y Rh) o déjelo en «Todos».");
        }
        // La misma fecha de corte clasifica las filas y se imprime en el PDF.
        LocalDateTime ahora = LocalDateTime.now(reloj).truncatedTo(ChronoUnit.MINUTES);
        LocalDate corte = ahora.toLocalDate();
        List<Unidad> unidades = conTraduccion(() -> unidadDAO.listarDisponiblesPorVencimiento(filtro.desde(),
                filtro.hasta(), filtro.componente(), filtro.grupoAbo(), filtro.factorRh())).stream()
                .map(datos -> Unidad.paraFecha(datos, corte))
                .sorted(Comparator.comparing((Unidad unidad) -> unidad.datos().componente())
                        .thenComparing(unidad -> unidad.datos().fechaVencimiento())
                        .thenComparing(unidad -> unidad.datos().id()))
                .toList();
        List<FilaUnidadInforme> filas = unidades.stream().map(InformeService::filaInforme).toList();

        Map<String, Object> parametros = new HashMap<>();
        parametros.put("P_FECHA_INICIO", filtro.desde());
        parametros.put("P_FECHA_FIN", filtro.hasta());
        parametros.put("P_COMPONENTE", filtro.componente() == null ? null : filtro.componente().toString());
        parametros.put("P_GRUPO", filtro.grupoAbo() == null ? null : textoGrupo(filtro.grupoAbo(), filtro.factorRh()));
        parametros.put("P_FECHA_CORTE", corte);
        // La leyenda del PDF sale de la misma regla que clasifica las filas.
        parametros.put("P_AVISO_POR_VENCER", "plaquetas " + InventarioService.diasDeAviso(Componente.PLAQUETAS)
                + " días, glóbulos rojos " + InventarioService.diasDeAviso(Componente.GLOBULOS_ROJOS)
                + ", plasma " + InventarioService.diasDeAviso(Componente.PLASMA));
        parametros.put("P_GENERADO_EN", ahora);
        byte[] pdf = generar(Plantilla.INVENTARIO, parametros, filas);
        return new InformePreparado("unidades-por-vencer-" + filtro.desde() + "-al-" + filtro.hasta() + ".pdf", pdf,
                filas.size(), "Informe de vencimientos (" + switch (filas.size()) {
                    case 0 -> "sin unidades en el rango";
                    case 1 -> "1 unidad";
                    default -> filas.size() + " unidades";
                } + ")");
    }

    /**
     * Escribe el PDF en un temporal de la misma carpeta y lo mueve al nombre elegido: si algo falla, no queda un
     * PDF a medias con ese nombre.
     */
    public Path guardar(InformePreparado informe, Path destino) {
        Path archivo = conExtensionPdf(destino);
        Path carpeta = archivo.toAbsolutePath().getParent();
        Path temporal = null;
        try {
            // createTempFile dejaría el PDF final con permisos solo para el dueño en Linux y macOS.
            temporal = carpeta.resolve("." + archivo.getFileName() + "." + UUID.randomUUID() + ".tmp");
            Files.write(temporal, informe.pdf(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            try {
                Files.move(temporal, archivo, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporal, archivo, StandardCopyOption.REPLACE_EXISTING);
            }
            return archivo;
        } catch (IOException | SecurityException e) {
            REGISTRO.log(System.Logger.Level.WARNING, "No se pudo guardar el PDF en " + archivo, e);
            throw new ServicioException("No se pudo guardar «" + archivo.getFileName() + "». Revise que la carpeta "
                    + "permita escribir y que el archivo no esté abierto en otro programa.", false, e);
        } finally {
            if (temporal != null) {
                try {
                    Files.deleteIfExists(temporal);
                } catch (IOException e) {
                    REGISTRO.log(System.Logger.Level.WARNING, "No se pudo borrar el temporal " + temporal, e);
                }
            }
        }
    }

    static Path conExtensionPdf(Path destino) {
        String nombre = destino.getFileName().toString();
        return nombre.toLowerCase(Locale.ROOT).endsWith(".pdf") ? destino : destino.resolveSibling(nombre + ".pdf");
    }

    public static String textoGrupo(GrupoAbo grupoAbo, FactorRh factorRh) {
        return grupoAbo + (factorRh == FactorRh.POSITIVO ? "+" : "−");
    }

    static String codigoUnidad(long id) {
        return "U-%03d".formatted(id);
    }

    private static FilaUnidadInforme filaInforme(Unidad unidad) {
        return new FilaUnidadInforme(unidad.datos().id(), codigoUnidad(unidad.datos().id()),
                unidad.datos().componente().toString(),
                textoGrupo(unidad.datos().grupoAbo(), unidad.datos().factorRh()),
                unidad.datos().fechaVencimiento(), Math.toIntExact(unidad.diasRestantes()),
                unidad.caducidad().toString(), unidad.caducidad() == Caducidad.VENCIDA,
                unidad.caducidad() == Caducidad.POR_VENCER, unidad.elegible());
    }

    private byte[] generar(Plantilla plantilla, Map<String, Object> parametros, List<?> filas) {
        try {
            return motor.generarPdf(plantilla, parametros, filas);
        } catch (InformeException e) {
            REGISTRO.log(System.Logger.Level.ERROR, e.getMessage(), e);
            throw new ServicioException(e.getMessage() + " Intente de nuevo; si el problema sigue, avise al equipo.",
                    false, e);
        }
    }

    private static <T> T conTraduccion(Supplier<T> operacion) {
        try {
            return operacion.get();
        } catch (ServicioException | ValidacionException e) {
            throw e;
        } catch (RuntimeException e) {
            REGISTRO.log(System.Logger.Level.WARNING, "Error de base de datos en Informes (SQLSTATE "
                    + ErrorBaseDatos.sqlState(e) + ")", e);
            throw ErrorBaseDatos.traducir(e);
        }
    }

    public record FiltroInventario(LocalDate desde, LocalDate hasta, Componente componente, GrupoAbo grupoAbo,
                                   FactorRh factorRh) {
    }

    /** PDF ya generado en memoria, con el nombre que se propone en el FileChooser. */
    public record InformePreparado(String nombreSugerido, byte[] pdf, int registros, String descripcion) {
    }
}
