package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.Sexo;

import java.time.LocalDate;
import java.util.Locale;

// Datos de la ficha que escribe el operador. Los de baja van aparte (DonanteService.darDeBaja).
public record DatosDonante(String cedula, String nombres, String apellidos, LocalDate fechaNacimiento, Sexo sexo,
                           GrupoAbo grupoAbo, FactorRh factorRh, Departamento departamento, String telefono,
                           String correo, LocalDate impedimentoHasta, String impedimentoMotivo) {

    // Sin espacios sobrantes, cédula en mayúsculas y textos vacíos como null.
    public DatosDonante {
        cedula = limpiar(cedula);
        cedula = cedula == null ? null : cedula.toUpperCase(Locale.ROOT);
        nombres = limpiar(nombres);
        apellidos = limpiar(apellidos);
        telefono = limpiar(telefono);
        correo = limpiar(correo);
        impedimentoMotivo = limpiar(impedimentoMotivo);
    }

    public static DatosDonante de(Donante donante) {
        return new DatosDonante(donante.getCedula(), donante.getNombres(), donante.getApellidos(),
                donante.getFechaNacimiento(), donante.getSexo(), donante.getGrupoAbo(), donante.getFactorRh(),
                donante.getDepartamento(), donante.getTelefono(), donante.getCorreo(),
                donante.getImpedimentoHasta(), donante.getImpedimentoMotivo());
    }

    void aplicarA(Donante donante) {
        donante.setCedula(cedula);
        donante.setNombres(nombres);
        donante.setApellidos(apellidos);
        donante.setFechaNacimiento(fechaNacimiento);
        donante.setSexo(sexo);
        donante.setGrupoAbo(grupoAbo);
        donante.setFactorRh(factorRh);
        donante.setDepartamento(departamento);
        donante.setTelefono(telefono);
        donante.setCorreo(correo);
        donante.setImpedimentoHasta(impedimentoHasta);
        donante.setImpedimentoMotivo(impedimentoMotivo);
    }

    static String limpiar(String texto) {
        if (texto == null) {
            return null;
        }
        String limpio = texto.strip().replaceAll("\\s+", " ");
        return limpio.isEmpty() ? null : limpio;
    }
}
