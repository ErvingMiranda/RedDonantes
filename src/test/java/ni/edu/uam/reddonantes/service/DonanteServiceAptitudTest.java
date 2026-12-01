package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.DonanteDAO;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.ResumenDonaciones;
import ni.edu.uam.reddonantes.model.Sexo;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

// La tabla de Donantes y la ficha deben dar la misma aptitud, contando la última donación registrada.
// Las fechas son relativas a hoy porque la ficha evalúa siempre con LocalDate.now().
class DonanteServiceAptitudTest {

    private static final LocalDate HOY = LocalDate.now();

    private final DAOFalso dao = new DAOFalso();
    private final DonanteService servicio = new DonanteService(dao, null);

    private final Donante sinHistorial = dao.agregar(1L, Sexo.M, null);
    private final Donante hombreReciente = dao.agregar(2L, Sexo.M, HOY.minusMonths(1));
    private final Donante hombreIntervaloCumplido = dao.agregar(3L, Sexo.M, HOY.minusMonths(3));
    private final Donante mujerTresMeses = dao.agregar(4L, Sexo.F, HOY.minusMonths(3));
    private final Donante mujerIntervaloCumplido = dao.agregar(5L, Sexo.F, HOY.minusMonths(4));

    @Test
    void laTablaCuentaLaUltimaDonacionDeCadaDonante() {
        Map<Long, Aptitud> tabla = servicio.evaluarAptitudes(dao.todos(), HOY);

        assertEquals(Aptitud.Estado.APTO, tabla.get(sinHistorial.getId()).estado());
        assertEquals(Aptitud.Estado.NO_APTO, tabla.get(hombreReciente.getId()).estado());
        assertEquals(Aptitud.Estado.APTO, tabla.get(hombreIntervaloCumplido.getId()).estado());
        assertEquals(Aptitud.Estado.APTO, tabla.get(mujerIntervaloCumplido.getId()).estado());
    }

    @Test
    void conTresMesesDesdeLaUltimaDonacionElHombreEsAptoYLaMujerNo() {
        Map<Long, Aptitud> tabla = servicio.evaluarAptitudes(dao.todos(), HOY);

        assertEquals(Aptitud.Estado.APTO, tabla.get(hombreIntervaloCumplido.getId()).estado());
        assertEquals(Aptitud.Estado.NO_APTO, tabla.get(mujerTresMeses.getId()).estado());
    }

    @Test
    void laTablaYLaFichaDanLaMismaAptitud() {
        Map<Long, Aptitud> tabla = servicio.evaluarAptitudes(dao.todos(), HOY);

        for (Donante donante : dao.todos()) {
            assertEquals(servicio.consultarFicha(donante.getId()).aptitud(), tabla.get(donante.getId()),
                    "Donante " + donante.getId());
        }
    }

    @Test
    void laTablaLeeLasUltimasDonacionesEnUnaSolaConsulta() {
        servicio.evaluarAptitudes(dao.todos(), HOY);

        assertEquals(1, dao.consultasPorLote);
        assertEquals(0, dao.consultasIndividuales);
    }

    private static final class DAOFalso extends DonanteDAO {
        private final Map<Long, Donante> donantes = new HashMap<>();
        private final Map<Long, LocalDate> ultimas = new HashMap<>();
        int consultasPorLote;
        int consultasIndividuales;

        Donante agregar(long id, Sexo sexo, LocalDate ultimaDonacion) {
            Donante donante = new Donante() {
                @Override
                public Long getId() {
                    return id;
                }
            };
            donante.setSexo(sexo);
            donante.setFechaNacimiento(LocalDate.of(1990, 1, 1));
            donantes.put(id, donante);
            if (ultimaDonacion != null) {
                ultimas.put(id, ultimaDonacion);
            }
            return donante;
        }

        List<Donante> todos() {
            return List.copyOf(donantes.values());
        }

        @Override
        public Optional<Donante> buscarPorId(Long id) {
            return Optional.ofNullable(donantes.get(id));
        }

        @Override
        public Optional<ResumenDonaciones> ultimaDonacion(Long donanteId) {
            consultasIndividuales++;
            LocalDate ultima = ultimas.get(donanteId);
            return Optional.of(new ResumenDonaciones() {
                @Override
                public LocalDate getUltimaDonacion() {
                    return ultima;
                }

                @Override
                public int getTotalDonaciones() {
                    return ultima == null ? 0 : 1;
                }
            });
        }

        @Override
        public Map<Long, LocalDate> ultimasDonaciones(Collection<Long> donanteIds) {
            consultasPorLote++;
            Map<Long, LocalDate> resultado = new HashMap<>(ultimas);
            resultado.keySet().retainAll(donanteIds);
            return resultado;
        }
    }
}
