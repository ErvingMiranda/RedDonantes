package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Matriz provisional aprobada el 1 dic 2026, pendiente de validar con el docente (docs/PRUEBAS.md, F2).
// Se comprueban las 64 combinaciones receptor-unidad de cada componente contra la tabla escrita a mano.
class CompatibilidadTest {

    private static final Map<String, Set<String>> GLOBULOS_ROJOS = Map.of(
            "O−", Set.of("O−"),
            "O+", Set.of("O−", "O+"),
            "A−", Set.of("O−", "A−"),
            "A+", Set.of("O−", "O+", "A−", "A+"),
            "B−", Set.of("O−", "B−"),
            "B+", Set.of("O−", "O+", "B−", "B+"),
            "AB−", Set.of("O−", "A−", "B−", "AB−"),
            "AB+", Set.of("O−", "O+", "A−", "A+", "B−", "B+", "AB−", "AB+"));

    private static final Map<String, Set<String>> PLASMA = Map.of(
            "O−", Set.of("O−", "O+", "A−", "A+", "B−", "B+", "AB−", "AB+"),
            "O+", Set.of("O−", "O+", "A−", "A+", "B−", "B+", "AB−", "AB+"),
            "A−", Set.of("A−", "A+", "AB−", "AB+"),
            "A+", Set.of("A−", "A+", "AB−", "AB+"),
            "B−", Set.of("B−", "B+", "AB−", "AB+"),
            "B+", Set.of("B−", "B+", "AB−", "AB+"),
            "AB−", Set.of("AB−", "AB+"),
            "AB+", Set.of("AB−", "AB+"));

    @Test
    void globulosRojosRespetanAboYRh() {
        comprobar(Componente.GLOBULOS_ROJOS, GLOBULOS_ROJOS);
    }

    @Test
    void plaquetasUsanLaMismaReglaQueGlobulosRojos() {
        comprobar(Componente.PLAQUETAS, GLOBULOS_ROJOS);
    }

    @Test
    void plasmaInvierteAboYNoConsideraElRh() {
        comprobar(Componente.PLASMA, PLASMA);
    }

    @Test
    void elCasoDeLaMaquetaReceptorAbNegativoRecibeANegativoBNegativoYONegativo() {
        assertEquals(new TreeSet<>(Set.of("A−", "AB−", "B−", "O−")),
                compatiblesCon(Componente.GLOBULOS_ROJOS, GrupoAbo.AB, FactorRh.NEGATIVO));
    }

    private static void comprobar(Componente componente, Map<String, Set<String>> esperado) {
        for (GrupoAbo abo : GrupoAbo.values()) {
            for (FactorRh rh : FactorRh.values()) {
                String receptor = SolicitudService.textoGrupo(abo, rh);
                assertEquals(new TreeSet<>(esperado.get(receptor)), compatiblesCon(componente, abo, rh),
                        componente + " para un receptor " + receptor);
            }
        }
    }

    private static TreeSet<String> compatiblesCon(Componente componente, GrupoAbo aboReceptor, FactorRh rhReceptor) {
        List<String> compatibles = new ArrayList<>();
        for (GrupoAbo abo : GrupoAbo.values()) {
            for (FactorRh rh : FactorRh.values()) {
                if (Compatibilidad.esCompatible(componente, aboReceptor, rhReceptor, abo, rh)) {
                    compatibles.add(SolicitudService.textoGrupo(abo, rh));
                }
            }
        }
        return new TreeSet<>(compatibles);
    }
}
