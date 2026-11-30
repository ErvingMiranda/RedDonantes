package ni.edu.uam.reddonantes.service;

import jakarta.persistence.RollbackException;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.Hospital;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Reglas puras: no necesitan base de datos.
class HospitalServiceTest {

    private static final Departamento DEPARTAMENTO = new Departamento() {
    };

    @Test
    void aceptaUnHospitalSinTelefono() {
        Hospital hospital = hospitalValido();
        hospital.setTelefono("   ");
        HospitalService.normalizar(hospital);
        assertNull(hospital.getTelefono());
        assertDoesNotThrow(() -> HospitalService.validar(hospital));
    }

    @Test
    void normalizarQuitaLosEspaciosDeLosExtremos() {
        Hospital hospital = hospitalValido();
        hospital.setNombre("  Hospital de prueba  ");
        hospital.setTelefono(" 2200-0099 ");
        HospitalService.normalizar(hospital);
        assertEquals("Hospital de prueba", hospital.getNombre());
        assertEquals("2200-0099", hospital.getTelefono());
    }

    @Test
    void rechazaNombreEnBlancoOLargo() {
        Hospital sinNombre = hospitalValido();
        sinNombre.setNombre(" ");
        HospitalService.normalizar(sinNombre);
        assertEquals("Escriba el nombre del hospital.", mensajeDeError(sinNombre));

        Hospital nombreLargo = hospitalValido();
        nombreLargo.setNombre("x".repeat(121));
        assertEquals("El nombre no puede pasar de 120 caracteres.", mensajeDeError(nombreLargo));
    }

    @Test
    void exigeDepartamento() {
        Hospital hospital = hospitalValido();
        hospital.setDepartamento(null);
        assertEquals("Elija el departamento.", mensajeDeError(hospital));
    }

    @Test
    void rechazaTelefonoMasLargoQueSuColumna() {
        Hospital hospital = hospitalValido();
        hospital.setTelefono("1".repeat(21));
        assertEquals("El teléfono no puede pasar de 20 caracteres.", mensajeDeError(hospital));
    }

    @Test
    void reconoceElNombreDuplicadoAunqueLlegueEnvuelto() {
        ConstraintViolationException violacion = violacion("uq_hospital_nombre");
        assertTrue(HospitalService.esNombreDuplicado(violacion));
        assertTrue(HospitalService.esNombreDuplicado(new RollbackException("Error al confirmar", violacion)));
    }

    @Test
    void noConfundeOtrosErroresConUnDuplicado() {
        assertFalse(HospitalService.esNombreDuplicado(violacion("ck_hospital_nombre")));
        assertFalse(HospitalService.esNombreDuplicado(new IllegalStateException("Sin conexión")));
    }

    @Test
    void guardarValidaAntesDeTocarLaBase() {
        Hospital hospital = hospitalValido();
        hospital.setNombre("");
        assertThrows(ValidacionException.class, () -> new HospitalService().guardar(hospital));
    }

    private static ConstraintViolationException violacion(String restriccion) {
        return new ConstraintViolationException("Violación de " + restriccion,
                new SQLException("Violación simulada", "23505"), restriccion);
    }

    private static Hospital hospitalValido() {
        Hospital hospital = new Hospital();
        hospital.setNombre("Hospital de prueba");
        hospital.setDepartamento(DEPARTAMENTO);
        hospital.setTelefono("2200-0099");
        return hospital;
    }

    private static String mensajeDeError(Hospital hospital) {
        return assertThrows(ValidacionException.class, () -> HospitalService.validar(hospital)).getMessage();
    }
}
