package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.dao.InicioDAO;
import ni.edu.uam.reddonantes.dao.InicioDAO.DatosInicio;

import java.time.LocalDate;

public class InicioService {

    private static final System.Logger REGISTRO = System.getLogger(InicioService.class.getName());
    private static final int LIMITE_LISTAS = 20;
    private final InicioDAO dao = new InicioDAO();

    public DatosInicio consultar(LocalDate hoy) {
        try {
            return dao.consultar(hoy, InventarioService.finesAvisoVencimiento(hoy), LIMITE_LISTAS);
        } catch (RuntimeException error) {
            REGISTRO.log(System.Logger.Level.WARNING, "No se pudo consultar Inicio", error);
            throw ErrorBaseDatos.traducir(error);
        }
    }
}
