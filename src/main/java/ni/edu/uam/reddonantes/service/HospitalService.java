package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.HospitalDAO;
import ni.edu.uam.reddonantes.model.Hospital;
import org.hibernate.exception.ConstraintViolationException;

import java.util.List;

public class HospitalService {

    private static final String RESTRICCION_NOMBRE_UNICO = "uq_hospital_nombre";
    private static final String MENSAJE_DUPLICADO = "Ya existe un hospital con ese nombre.";

    private final HospitalDAO hospitalDAO = new HospitalDAO();

    public List<Hospital> listar() {
        return hospitalDAO.listar();
    }

    // Guarda un hospital nuevo (sin id) o editado (con id). Desactivarlo es guardarlo con activo = false:
    // nunca se borra, así las solicitudes que ya lo referencian quedan intactas.
    public Hospital guardar(Hospital hospital) {
        normalizar(hospital);
        validar(hospital);
        if (hospitalDAO.existeNombre(hospital.getNombre(), hospital.getId())) {
            throw new NombreDuplicadoException(MENSAJE_DUPLICADO);
        }
        try {
            return hospitalDAO.guardar(hospital);
        } catch (RuntimeException e) {
            // Otro equipo pudo guardar el mismo nombre entre la consulta y el guardado; lo detiene uq_hospital_nombre.
            if (esNombreDuplicado(e)) {
                throw new NombreDuplicadoException(MENSAJE_DUPLICADO);
            }
            throw e;
        }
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
        Textos.limitar(hospital.getTelefono(), 20, "El teléfono");
    }

    // Hibernate puede envolver la violación (por ejemplo, en una RollbackException al confirmar), así que se
    // recorre la cadena de causas.
    static boolean esNombreDuplicado(Throwable error) {
        for (Throwable causa = error; causa != null; causa = causa.getCause()) {
            if (causa instanceof ConstraintViolationException violacion
                    && RESTRICCION_NOMBRE_UNICO.equals(violacion.getConstraintName())) {
                return true;
            }
        }
        return false;
    }
}
