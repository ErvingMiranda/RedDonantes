package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static ni.edu.uam.reddonantes.model.GrupoAbo.A;
import static ni.edu.uam.reddonantes.model.GrupoAbo.AB;
import static ni.edu.uam.reddonantes.model.GrupoAbo.B;
import static ni.edu.uam.reddonantes.model.GrupoAbo.O;

/**
 * Matriz ABO/Rh simulada por componente: el único lugar donde se define qué grupo de unidad (o de donante)
 * puede atender a cada grupo receptor. Es una simulación académica, no una recomendación médica.
 */
public final class Compatibilidad {

    // SUPUESTO pendiente de validar con el docente (aprobado como provisional el 1 dic 2026): el proyecto no
    // documentaba la matriz (entrega A, supuesto 7). Receptor -> grupos ABO de unidad que puede recibir.
    // Glóbulos rojos y plaquetas comparten la regla y exigen Rh: un receptor Rh− solo recibe Rh−.
    private static final Map<GrupoAbo, Set<GrupoAbo>> ABO_GLOBULOS_ROJOS = Map.of(
            O, EnumSet.of(O),
            A, EnumSet.of(A, O),
            B, EnumSet.of(B, O),
            AB, EnumSet.allOf(GrupoAbo.class));

    // Plasma: la regla ABO se invierte y el Rh no se considera.
    private static final Map<GrupoAbo, Set<GrupoAbo>> ABO_PLASMA = Map.of(
            O, EnumSet.allOf(GrupoAbo.class),
            A, EnumSet.of(A, AB),
            B, EnumSet.of(B, AB),
            AB, EnumSet.of(AB));

    private Compatibilidad() {
    }

    public static boolean esCompatible(Componente componente, GrupoAbo aboReceptor, FactorRh rhReceptor,
                                       GrupoAbo aboUnidad, FactorRh rhUnidad) {
        return switch (componente) {
            case GLOBULOS_ROJOS, PLAQUETAS -> ABO_GLOBULOS_ROJOS.get(aboReceptor).contains(aboUnidad)
                    && (rhReceptor == FactorRh.POSITIVO || rhUnidad == FactorRh.NEGATIVO);
            case PLASMA -> ABO_PLASMA.get(aboReceptor).contains(aboUnidad);
        };
    }
}
