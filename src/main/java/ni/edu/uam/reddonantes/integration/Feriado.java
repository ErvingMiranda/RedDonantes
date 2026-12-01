package ni.edu.uam.reddonantes.integration;

import java.time.LocalDate;
import java.util.List;

// Un feriado de Nager.Date. Si no es nacional, regiones trae los códigos ISO 3166-2 que da el servicio
// (por ejemplo, NI-AN) o queda vacía si no los indica.
public record Feriado(LocalDate fecha, String nombreLocal, boolean nacional, List<String> regiones) {
}
