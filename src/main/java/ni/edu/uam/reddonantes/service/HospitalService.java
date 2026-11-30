package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.DepartamentoDAO;
import ni.edu.uam.reddonantes.dao.HospitalDAO;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.Hospital;

import java.util.List;
import java.util.function.Supplier;

public class HospitalService {

    private static final System.Logger REGISTRO = System.getLogger(HospitalService.class.getName());
    private static final String MENSAJE_DUPLICADO = "Ya existe un hospital con ese nombre.";

    private final HospitalDAO hospitalDAO = new HospitalDAO();
    private final DepartamentoDAO departamentoDAO = new DepartamentoDAO();

    public List<Hospital> listar() {
        return conTraduccion(hospitalDAO::listar);
    }

    // Por el servicio y no directo del DAO, para que una caída al abrir la vista también se traduzca.
    public List<Departamento> listarDepartamentos() {
        return conTraduccion(departamentoDAO::listar);
    }

    // Guarda un hospital nuevo (sin id) o editado (con id). Desactivarlo es guardarlo con activo = false:
    // nunca se borra, así las solicitudes que ya lo referencian quedan intactas.
    public Hospital guardar(Hospital hospital) {
        normalizar(hospital);
        validar(hospital);
        if (conTraduccion(() -> hospitalDAO.existeNombre(hospital.getNombre(), hospital.getId()))) {
            throw new NombreDuplicadoException(MENSAJE_DUPLICADO);
        }
        if (hospital.getId() == null) {
            return conTraduccion(() -> hospitalDAO.guardar(hospital));
        }
        return conTraduccion(() -> hospitalDAO.actualizar(hospital.getId(), actual -> copiarDatos(hospital, actual)))
                .orElseThrow(() -> new ConflictoException("El hospital ya no existe."));
    }

    static void normalizar(Hospital hospital) {
        hospital.setNombre(Textos.recortar(hospital.getNombre()));
        hospital.setTelefono(Textos.recortar(hospital.getTelefono()));
    }

    static void validar(Hospital hospital) {
        Textos.exigir(hospital.getNombre(), "Escriba el nombre del hospital.");
        Textos.limitar(hospital.getNombre(), 120, "El nombre");
        if (hospital.getDepartamento() == null) {
            throw new ValidacionException("Elija el departamento.");
        }
        String telefono = hospital.getTelefono();
        if (telefono != null && !Textos.esTelefonoValido(telefono)) {
            throw new ValidacionException("El teléfono solo admite números, espacios, guiones, + o paréntesis.");
        }
        Textos.limitar(telefono, 20, "El teléfono");
    }

    // Otro equipo pudo guardar el mismo nombre entre la consulta previa y el guardado: lo detiene
    // uq_hospital_nombre. Un departamento que ya no existe lo rechaza fk_hospital_departamento. Lo demás
    // (conexión incluida) lo traduce ErrorBaseDatos, igual que en Donantes.
    static RuntimeException traducir(RuntimeException error) {
        if (error instanceof ValidacionException || error instanceof ServicioException) {
            return error;
        }
        String estado = ErrorBaseDatos.sqlState(error);
        String restriccion = ErrorBaseDatos.restriccion(error);
        if ("23505".equals(estado) && "uq_hospital_nombre".equals(restriccion)) {
            return new NombreDuplicadoException(MENSAJE_DUPLICADO);
        }
        if ("23503".equals(estado) && "fk_hospital_departamento".equals(restriccion)) {
            return new ValidacionException("El departamento elegido no existe en el catálogo.");
        }
        REGISTRO.log(System.Logger.Level.WARNING, "Error de base de datos en Hospitales (SQLSTATE " + estado + ")", error);
        return ErrorBaseDatos.traducir(error);
    }

    private static void copiarDatos(Hospital origen, Hospital destino) {
        destino.setNombre(origen.getNombre());
        destino.setDepartamento(origen.getDepartamento());
        destino.setTelefono(origen.getTelefono());
        destino.setActivo(origen.isActivo());
    }

    private static <T> T conTraduccion(Supplier<T> operacion) {
        try {
            return operacion.get();
        } catch (RuntimeException e) {
            throw traducir(e);
        }
    }
}
