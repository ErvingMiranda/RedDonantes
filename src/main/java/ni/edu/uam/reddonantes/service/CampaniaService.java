package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.CampaniaDAO;
import ni.edu.uam.reddonantes.dao.DepartamentoDAO;
import ni.edu.uam.reddonantes.model.Campania;
import ni.edu.uam.reddonantes.model.Departamento;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Supplier;

// Reglas de campaña. Repite las de los CHECK de V001 y V004 para dar un mensaje claro;
// el esquema sigue siendo la última barrera si algo llegara sin validar.
public class CampaniaService {

    private static final System.Logger REGISTRO = System.getLogger(CampaniaService.class.getName());
    private static final BigDecimal LATITUD_MAXIMA = BigDecimal.valueOf(90);
    private static final BigDecimal LONGITUD_MAXIMA = BigDecimal.valueOf(180);

    private final CampaniaDAO campaniaDAO = new CampaniaDAO();
    private final DepartamentoDAO departamentoDAO = new DepartamentoDAO();

    public List<Campania> listar() {
        return conTraduccion(campaniaDAO::listar);
    }

    // Por el servicio y no directo del DAO, para que una caída al abrir la vista también se traduzca.
    public List<Departamento> listarDepartamentos() {
        return conTraduccion(departamentoDAO::listar);
    }

    // Guarda una campaña nueva (sin id) o editada (con id) y devuelve la versión guardada.
    // No depende de servicios externos: el lugar puede venir de la búsqueda de localidades o escribirse a mano.
    public Campania guardar(Campania campania) {
        normalizar(campania);
        validar(campania);
        if (campania.getId() == null) {
            return conTraduccion(() -> campaniaDAO.guardar(campania));
        }
        return conTraduccion(() -> campaniaDAO.actualizar(campania.getId(), actual -> {
            if (actual.getVersion() != campania.getVersion()) {
                throw new ConflictoException("Otro operador modificó la campaña después de abrir la ficha.");
            }
            copiarDatos(campania, actual);
        }))
                .orElseThrow(() -> new ConflictoException("La campaña ya no existe."));
    }

    static void normalizar(Campania campania) {
        campania.setNombre(Textos.recortar(campania.getNombre()));
        campania.setLugar(Textos.recortar(campania.getLugar()));
    }

    static void validar(Campania campania) {
        Textos.exigir(campania.getNombre(), "Escriba el nombre de la campaña.");
        Textos.limitar(campania.getNombre(), 120, "El nombre");
        Textos.exigir(campania.getLugar(), "Escriba el lugar de la campaña.");
        Textos.limitar(campania.getLugar(), 160, "El lugar");
        if (campania.getDepartamento() == null) {
            throw new ValidacionException("Elija el departamento.");
        }
        validarFechas(campania);
        if (campania.getMetaUnidades() == null || campania.getMetaUnidades() <= 0) {
            throw new ValidacionException("La meta debe ser un número entero mayor que cero.");
        }
        if (campania.getEstado() == null) {
            throw new ValidacionException("Elija el estado de la campaña.");
        }
        validarCoordenadas(campania.getLatitud(), campania.getLongitud());
    }

    // Un departamento que ya no existe lo rechaza fk_campania_departamento; lo demás (conexión incluida) lo
    // traduce ErrorBaseDatos, igual que en Donantes.
    static RuntimeException traducir(RuntimeException error) {
        if (error instanceof ValidacionException || error instanceof ServicioException) {
            return error;
        }
        String estado = ErrorBaseDatos.sqlState(error);
        if ("23503".equals(estado) && "fk_campania_departamento".equals(ErrorBaseDatos.restriccion(error))) {
            return new ValidacionException("El departamento elegido no existe en el catálogo.");
        }
        REGISTRO.log(System.Logger.Level.WARNING, "Error de base de datos en Campañas (SQLSTATE " + estado + ")", error);
        return ErrorBaseDatos.traducir(error);
    }

    // Una campaña de un solo día es válida: fin igual al inicio (ck_campania_fechas).
    private static void validarFechas(Campania campania) {
        if (campania.getFechaInicio() == null) {
            throw new ValidacionException("Elija la fecha de inicio.");
        }
        if (campania.getFechaFin() == null) {
            throw new ValidacionException("Elija la fecha de fin.");
        }
        if (campania.getFechaFin().isBefore(campania.getFechaInicio())) {
            throw new ValidacionException("La fecha de fin no puede ser anterior a la de inicio.");
        }
    }

    // ck_campania_coordenadas (V004): las dos dentro de rango, o ninguna. Ninguna es el caso del lugar escrito a mano.
    private static void validarCoordenadas(BigDecimal latitud, BigDecimal longitud) {
        if (latitud == null && longitud == null) {
            return;
        }
        if (latitud == null || longitud == null) {
            throw new ValidacionException("La ubicación debe tener latitud y longitud, o ninguna de las dos.");
        }
        if (latitud.abs().compareTo(LATITUD_MAXIMA) > 0 || longitud.abs().compareTo(LONGITUD_MAXIMA) > 0) {
            throw new ValidacionException("Las coordenadas de la ubicación están fuera de rango.");
        }
    }

    private static void copiarDatos(Campania origen, Campania destino) {
        destino.setNombre(origen.getNombre());
        destino.setLugar(origen.getLugar());
        destino.setDepartamento(origen.getDepartamento());
        destino.setFechaInicio(origen.getFechaInicio());
        destino.setFechaFin(origen.getFechaFin());
        destino.setMetaUnidades(origen.getMetaUnidades());
        destino.setEstado(origen.getEstado());
        destino.setLatitud(origen.getLatitud());
        destino.setLongitud(origen.getLongitud());
    }

    private static <T> T conTraduccion(Supplier<T> operacion) {
        try {
            return operacion.get();
        } catch (RuntimeException e) {
            throw traducir(e);
        }
    }
}
