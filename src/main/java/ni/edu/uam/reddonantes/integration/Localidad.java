package ni.edu.uam.reddonantes.integration;

import java.math.BigDecimal;
import java.math.RoundingMode;

// Un resultado de Open-Meteo. municipio y departamento llegan como los nombra el servicio (admin2 y admin1) y
// pueden faltar; las coordenadas siempre vienen juntas y dentro de rango, con la escala de campania (6 decimales).
public record Localidad(String nombre, String municipio, String departamento, BigDecimal latitud,
                        BigDecimal longitud) {

    // Texto corto para la lista: nombre, municipio y departamento sin su prefijo administrativo.
    @Override
    public String toString() {
        StringBuilder texto = new StringBuilder(nombre);
        if (municipio != null) {
            texto.append(" · ").append(sinPrefijo(municipio));
        }
        if (departamento != null) {
            texto.append(municipio == null ? " · " : ", ").append(sinPrefijo(departamento));
        }
        return texto.toString();
    }

    // Con las coordenadas, para distinguir dos lugares con el mismo nombre en el mismo departamento.
    public String detalle() {
        return toString() + " (" + latitud.setScale(4, RoundingMode.HALF_UP).toPlainString() + ", "
                + longitud.setScale(4, RoundingMode.HALF_UP).toPlainString() + ")";
    }

    private static String sinPrefijo(String nombre) {
        return nombre.replaceFirst("^(Departamento|Municipio) de ", "");
    }
}
