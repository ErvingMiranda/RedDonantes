package ni.edu.uam.reddonantes.service;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

// Datos rechazados, con un mensaje por campo para mostrarlo junto a él.
public class DonanteInvalidoException extends RuntimeException {

    private final Map<CampoDonante, String> errores;

    public DonanteInvalidoException(Map<CampoDonante, String> errores) {
        this(new EnumMap<>(errores), null);
    }

    public DonanteInvalidoException(CampoDonante campo, String mensaje, Throwable causa) {
        this(new EnumMap<>(Map.of(campo, mensaje)), causa);
    }

    private DonanteInvalidoException(EnumMap<CampoDonante, String> errores, Throwable causa) {
        super(errores.values().iterator().next(), causa);
        this.errores = Collections.unmodifiableMap(errores);
    }

    public Map<CampoDonante, String> getErrores() {
        return errores;
    }
}
