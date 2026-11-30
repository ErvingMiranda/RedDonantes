package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.ConfiguracionBDException;
import ni.edu.uam.reddonantes.dao.DepartamentoDAO;
import ni.edu.uam.reddonantes.dao.DonanteDAO;
import ni.edu.uam.reddonantes.dao.FiltroDonantes;
import ni.edu.uam.reddonantes.dao.JPAUtil;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.ResumenDonaciones;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import static ni.edu.uam.reddonantes.service.CampoDonante.APELLIDOS;
import static ni.edu.uam.reddonantes.service.CampoDonante.CEDULA;
import static ni.edu.uam.reddonantes.service.CampoDonante.CORREO;
import static ni.edu.uam.reddonantes.service.CampoDonante.DEPARTAMENTO;
import static ni.edu.uam.reddonantes.service.CampoDonante.FECHA_BAJA;
import static ni.edu.uam.reddonantes.service.CampoDonante.FECHA_NACIMIENTO;
import static ni.edu.uam.reddonantes.service.CampoDonante.GRUPO;
import static ni.edu.uam.reddonantes.service.CampoDonante.IMPEDIMENTO_HASTA;
import static ni.edu.uam.reddonantes.service.CampoDonante.IMPEDIMENTO_MOTIVO;
import static ni.edu.uam.reddonantes.service.CampoDonante.MOTIVO_BAJA;
import static ni.edu.uam.reddonantes.service.CampoDonante.NOMBRES;
import static ni.edu.uam.reddonantes.service.CampoDonante.SEXO;
import static ni.edu.uam.reddonantes.service.CampoDonante.TELEFONO;

public class DonanteService {

    private static final System.Logger REGISTRO = System.getLogger(DonanteService.class.getName());

    // Mismos formatos que las restricciones CHECK de la tabla donante (V001).
    private static final Pattern FORMATO_CEDULA = Pattern.compile("[0-9]{3}-[0-9]{6}-[0-9]{4}[A-Z]");
    private static final Pattern FORMATO_CORREO = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");
    private static final Pattern FORMATO_TELEFONO = Pattern.compile("[0-9+() -]+");
    private static final LocalDate NACIMIENTO_MINIMO = LocalDate.of(1900, 1, 1);
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    // Última barrera: si la base rechaza algo que la validación dejó pasar, el mensaje va junto a su campo.
    private static final Map<String, ReglaEsquema> REGLAS_ESQUEMA = Map.of(
            "ck_donante_cedula", new ReglaEsquema(CEDULA, "Use el formato 000-000000-0000A."),
            "ck_donante_nombres", new ReglaEsquema(NOMBRES, "Escriba los nombres y los apellidos."),
            "ck_donante_sexo", new ReglaEsquema(SEXO, "Elija el sexo."),
            "ck_donante_grupo_abo", new ReglaEsquema(GRUPO, "Elija el grupo ABO/Rh."),
            "ck_donante_factor_rh", new ReglaEsquema(GRUPO, "Elija el grupo ABO/Rh."),
            "ck_donante_fecha_nacimiento", new ReglaEsquema(FECHA_NACIMIENTO, "La fecha debe ser posterior al 01/01/1900."),
            "ck_donante_correo", new ReglaEsquema(CORREO, "Escriba un correo válido o déjelo vacío."),
            "ck_donante_impedimento", new ReglaEsquema(IMPEDIMENTO_HASTA, "Indique hasta cuándo rige el impedimento."),
            "ck_donante_baja", new ReglaEsquema(MOTIVO_BAJA, "La baja necesita fecha y motivo."));

    private final DonanteDAO donanteDAO;
    private final DepartamentoDAO departamentoDAO;

    public DonanteService() {
        this(new DonanteDAO(), new DepartamentoDAO());
    }

    public DonanteService(DonanteDAO donanteDAO, DepartamentoDAO departamentoDAO) {
        this.donanteDAO = donanteDAO;
        this.departamentoDAO = departamentoDAO;
    }

    public List<Departamento> listarDepartamentos() {
        return conTraduccion(departamentoDAO::listar);
    }

    public List<Donante> filtrar(FiltroDonantes filtro) {
        return conTraduccion(() -> donanteDAO.filtrar(filtro));
    }

    public FichaDonante consultarFicha(Long id) {
        return conTraduccion(() -> {
            Donante donante = donanteDAO.buscarPorId(id).orElseThrow(DonanteService::donanteInexistente);
            ResumenDonaciones resumen = donanteDAO.ultimaDonacion(id).orElse(null);
            LocalDate ultimaDonacion = resumen == null ? null : resumen.getUltimaDonacion();
            int totalDonaciones = resumen == null ? 0 : resumen.getTotalDonaciones();
            return new FichaDonante(donante, ultimaDonacion, totalDonaciones,
                    evaluarAptitud(donante, ultimaDonacion, LocalDate.now()));
        });
    }

    // La cédula repetida no se consulta antes: la rechaza el UNIQUE de la base (23505) y se traduce.
    public Donante registrar(DatosDonante datos) {
        lanzarSiHayErrores(validar(datos, LocalDate.now()));
        Donante donante = new Donante();
        datos.aplicarA(donante);
        return conTraduccion(() -> donanteDAO.guardar(donante));
    }

    // «cargado» es el donante tal como lo vio el operador al abrir la ficha.
    public Donante editar(Donante cargado, DatosDonante datos) {
        lanzarSiHayErrores(validar(datos, LocalDate.now()));
        return conTraduccion(() -> donanteDAO.actualizar(cargado.getId(), actual -> {
            // Con la fila ya bloqueada: si otro operador la cambió después de abrir la ficha, no se pisan sus cambios.
            if (!DatosDonante.de(actual).equals(DatosDonante.de(cargado))) {
                throw new ConflictoException("Otro operador modificó este donante después de que usted abrió la ficha; "
                        + "sus cambios no se guardaron.");
            }
            datos.aplicarA(actual);
        }).orElseThrow(DonanteService::donanteInexistente));
    }

    // Baja lógica: el donante deja de ser candidato, pero sus donaciones no se tocan.
    public Donante darDeBaja(Long id, LocalDate fecha, String motivo) {
        String motivoLimpio = DatosDonante.limpiar(motivo);
        lanzarSiHayErrores(validarBaja(fecha, motivoLimpio, LocalDate.now()));
        return conTraduccion(() -> donanteDAO.actualizar(id, actual -> {
            // Con la fila ya bloqueada: otro operador pudo darlo de baja mientras tanto.
            if (!actual.isActivo()) {
                throw new ConflictoException("El donante ya estaba dado de baja desde el "
                        + FORMATO_FECHA.format(actual.getFechaBaja()) + ".");
            }
            if (fecha.isBefore(actual.getFechaNacimiento())) {
                throw new DonanteInvalidoException(FECHA_BAJA, "La baja no puede ser anterior al nacimiento.", null);
            }
            actual.darDeBaja(fecha, motivoLimpio);
        }).orElseThrow(DonanteService::donanteInexistente));
    }

    // Deshace una baja (hecha por error o porque la persona vuelve). El esquema exige vaciar la fecha y el motivo
    // de la baja anterior (ck_donante_baja); las donaciones del historial no cambian.
    public Donante reactivar(Long id) {
        return conTraduccion(() -> donanteDAO.actualizar(id, actual -> {
            if (actual.isActivo()) {
                throw new ConflictoException("El donante ya está activo.");
            }
            actual.reactivar();
        }).orElseThrow(DonanteService::donanteInexistente));
    }

    // Pendiente de la entrega E (Donaciones): aplicará la regla simulada para una donación en «fecha»
    // (edad de 18 a 65 años, 3 o 4 meses desde la última donación según el sexo, impedimento vigente).
    public Aptitud evaluarAptitud(Donante donante, LocalDate ultimaDonacion, LocalDate fecha) {
        return Aptitud.pendiente();
    }

    public static Map<CampoDonante, String> validar(DatosDonante datos, LocalDate hoy) {
        Map<CampoDonante, String> errores = new EnumMap<>(CampoDonante.class);
        if (datos.cedula() == null) {
            errores.put(CEDULA, "Escriba la cédula.");
        } else if (!FORMATO_CEDULA.matcher(datos.cedula()).matches()) {
            errores.put(CEDULA, "Use el formato 000-000000-0000A.");
        }
        validarTexto(errores, NOMBRES, datos.nombres(), 80, "Escriba los nombres.");
        validarTexto(errores, APELLIDOS, datos.apellidos(), 80, "Escriba los apellidos.");

        // La edad de 18 a 65 años no se exige aquí: es regla de aptitud para donar (entrega E).
        LocalDate nacimiento = datos.fechaNacimiento();
        if (nacimiento == null) {
            errores.put(FECHA_NACIMIENTO, "Elija la fecha de nacimiento.");
        } else if (nacimiento.isAfter(hoy)) {
            errores.put(FECHA_NACIMIENTO, "La fecha no puede ser posterior a hoy.");
        } else if (!nacimiento.isAfter(NACIMIENTO_MINIMO)) {
            errores.put(FECHA_NACIMIENTO, "La fecha debe ser posterior al 01/01/1900.");
        }

        if (datos.sexo() == null) {
            errores.put(SEXO, "Elija el sexo.");
        }
        if (datos.grupoAbo() == null || datos.factorRh() == null) {
            errores.put(GRUPO, "Elija el grupo ABO/Rh.");
        }
        if (datos.departamento() == null) {
            errores.put(DEPARTAMENTO, "Elija el departamento.");
        }

        String telefono = datos.telefono();
        if (telefono != null && !FORMATO_TELEFONO.matcher(telefono).matches()) {
            errores.put(TELEFONO, "Use solo números, espacios, guiones, + o paréntesis.");
        } else if (telefono != null && telefono.length() > 20) {
            errores.put(TELEFONO, "Use como máximo 20 caracteres.");
        }
        String correo = datos.correo();
        if (correo != null && correo.length() > 120) {
            errores.put(CORREO, "Use como máximo 120 caracteres.");
        } else if (correo != null && !FORMATO_CORREO.matcher(correo).matches()) {
            errores.put(CORREO, "Escriba un correo válido o déjelo vacío.");
        }

        if (datos.impedimentoMotivo() != null && datos.impedimentoHasta() == null) {
            errores.put(IMPEDIMENTO_HASTA, "Indique hasta cuándo rige el impedimento.");
        }
        if (datos.impedimentoMotivo() != null && datos.impedimentoMotivo().length() > 200) {
            errores.put(IMPEDIMENTO_MOTIVO, "Use como máximo 200 caracteres.");
        }
        return errores;
    }

    public static Map<CampoDonante, String> validarBaja(LocalDate fecha, String motivo, LocalDate hoy) {
        Map<CampoDonante, String> errores = new EnumMap<>(CampoDonante.class);
        if (fecha == null) {
            errores.put(FECHA_BAJA, "Indique la fecha de la baja.");
        } else if (fecha.isAfter(hoy)) {
            errores.put(FECHA_BAJA, "La fecha de la baja no puede ser posterior a hoy.");
        }
        validarTexto(errores, MOTIVO_BAJA, motivo, 200, "Escriba el motivo de la baja.");
        return errores;
    }

    // Convierte un error de JPA o de conexión en un mensaje para el operador. Los rechazos propios del servicio
    // pasan sin cambios.
    static RuntimeException traducir(RuntimeException error) {
        if (error instanceof DonanteInvalidoException || error instanceof ServicioException) {
            return error;
        }
        if (error instanceof ConfiguracionBDException) {
            return new ServicioException("La conexión con la base de datos no está configurada. " + error.getMessage(),
                    true, error);
        }
        String estado = ErrorBaseDatos.sqlState(error);
        String restriccion = ErrorBaseDatos.restriccion(error);
        RuntimeException traducido = switch (estado == null ? "" : estado) {
            case "23505" -> "uq_donante_cedula".equals(restriccion)
                    ? new DonanteInvalidoException(CEDULA, "Ya existe un donante con esta cédula.", error)
                    : new ServicioException("Ya existe un registro con esos datos.", false, error);
            case "23514" -> {
                ReglaEsquema regla = restriccion == null ? null : REGLAS_ESQUEMA.get(restriccion);
                yield regla != null
                        ? new DonanteInvalidoException(regla.campo(), regla.mensaje(), error)
                        : new ServicioException("La base de datos rechazó los datos porque no cumplen una regla del registro.",
                        false, error);
            }
            case "23503" -> "fk_donante_departamento".equals(restriccion)
                    ? new DonanteInvalidoException(DEPARTAMENTO, "El departamento elegido no existe en el catálogo.", error)
                    : new ServicioException("Los datos hacen referencia a un registro que no existe.", false, error);
            case "23502" -> new ServicioException("Falta un dato obligatorio.", false, error);
            case "22001" -> new ServicioException("Uno de los datos es más largo de lo permitido.", false, error);
            case "55P03" -> new ServicioException(
                    "Otro operador está modificando este donante. Espere unos segundos e intente de nuevo.", false, error);
            case "40001", "40P01" -> new ServicioException(
                    "La operación coincidió con otra al mismo tiempo. Intente de nuevo.", false, error);
            case "57014" -> new ServicioException(
                    "La base de datos tardó demasiado en responder. Intente de nuevo.", false, error);
            case "42501" -> new ServicioException(
                    "La cuenta de la aplicación no tiene permiso para esta operación. Avise al equipo.", false, error);
            default -> traducirOtro(estado, error);
        };
        if (traducido instanceof ServicioException) {
            REGISTRO.log(System.Logger.Level.WARNING, "Error de base de datos en Donantes (SQLSTATE " + estado + ")", error);
        }
        return traducido;
    }

    // Clase 28: usuario o contraseña. Clases 08 (conexión), 53 (p. ej. demasiadas conexiones) y 57P (servidor
    // detenido), o un fallo de red sin SQLSTATE: no hay conexión y la vista ofrece «Reintentar».
    private static ServicioException traducirOtro(String estado, RuntimeException error) {
        if (estado != null && estado.startsWith("28")) {
            return new ServicioException("La base de datos rechazó el usuario o la contraseña de la conexión.", true, error);
        }
        if ((estado != null && (estado.startsWith("08") || estado.startsWith("53") || estado.startsWith("57P")))
                || ErrorBaseDatos.esDeRed(error)) {
            // El pool interno de Hibernate no comprueba las conexiones que presta: tras una caída se cierra la
            // fábrica para que el siguiente intento («Reintentar») abra conexiones nuevas.
            JPAUtil.cerrar();
            return new ServicioException("No hay conexión con la base de datos. Revise la red e intente de nuevo.",
                    true, error);
        }
        return new ServicioException("No se pudo completar la operación. Intente de nuevo; si el problema sigue, "
                + "avise al equipo.", false, error);
    }

    private static <T> T conTraduccion(Supplier<T> operacion) {
        try {
            return operacion.get();
        } catch (RuntimeException e) {
            throw traducir(e);
        }
    }

    private static void validarTexto(Map<CampoDonante, String> errores, CampoDonante campo, String texto, int maximo,
                                     String siFalta) {
        if (texto == null) {
            errores.put(campo, siFalta);
        } else if (texto.length() > maximo) {
            errores.put(campo, "Use como máximo " + maximo + " caracteres.");
        }
    }

    private static void lanzarSiHayErrores(Map<CampoDonante, String> errores) {
        if (!errores.isEmpty()) {
            throw new DonanteInvalidoException(errores);
        }
    }

    private static ConflictoException donanteInexistente() {
        return new ConflictoException("El donante ya no existe.");
    }

    private record ReglaEsquema(CampoDonante campo, String mensaje) {
    }
}
