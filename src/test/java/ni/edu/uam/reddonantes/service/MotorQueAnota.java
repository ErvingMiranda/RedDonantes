package ni.edu.uam.reddonantes.service;

import net.sf.jasperreports.engine.JasperPrint;
import ni.edu.uam.reddonantes.informes.FilaUnidadInforme;
import ni.edu.uam.reddonantes.informes.MarcaInformes;
import ni.edu.uam.reddonantes.informes.MotorInformes;
import ni.edu.uam.reddonantes.informes.TextoInforme;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Motor real que además anota los parámetros, las filas y el texto impreso del último informe generado.
final class MotorQueAnota extends MotorInformes {

    Map<String, Object> parametros;
    List<?> filas;
    String texto;

    MotorQueAnota() {
        super(new MarcaInformes(null, Duration.ofSeconds(1)));
    }

    @Override
    public byte[] generarPdf(Plantilla plantilla, Map<String, Object> parametros, Collection<?> filas) {
        this.parametros = new HashMap<>(parametros);
        this.filas = new ArrayList<>(filas);
        JasperPrint impresion = llenar(plantilla, parametros, filas);
        texto = TextoInforme.unido(impresion);
        return exportarPdf(plantilla, impresion);
    }

    List<FilaUnidadInforme> filasInventario() {
        return filas.stream().map(FilaUnidadInforme.class::cast).toList();
    }
}
