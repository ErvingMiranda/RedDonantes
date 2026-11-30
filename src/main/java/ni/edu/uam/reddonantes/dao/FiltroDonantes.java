package ni.edu.uam.reddonantes.dao;

import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;

// Cada criterio es opcional: null (o un nombre en blanco) significa «todos».
public record FiltroDonantes(String nombre, GrupoAbo grupoAbo, FactorRh factorRh, Integer departamentoId,
                             Boolean activo) {

    public static FiltroDonantes sinFiltros() {
        return new FiltroDonantes(null, null, null, null, null);
    }
}
