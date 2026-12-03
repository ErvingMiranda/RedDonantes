package ni.edu.uam.reddonantes.informes;

import net.sf.jasperreports.engine.DefaultJasperReportsContext;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JRParameter;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.data.JRBeanCollectionDataSource;
import net.sf.jasperreports.engine.design.JRCompiler;
import net.sf.jasperreports.engine.fill.JREvaluator;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Compila las plantillas JRXML de reportes/ (una vez por plantilla en toda la aplicación), las llena con filas ya
 * preparadas por el servicio y devuelve el PDF en memoria. No consulta la base de datos ni escribe archivos.
 */
public class MotorInformes {

    public static final String PARAMETRO_MARCA = "P_MARCA";
    private static final String CARPETA = "/ni/edu/uam/reddonantes/reportes/";
    private static final Locale LOCALE_INFORMES = Locale.forLanguageTag("es-NI");

    static {
        // JasperReports pasa a javac el java.class.path para compilar las expresiones de los JRXML. En la aplicación
        // modular su propio JAR está en el module path, así que se agrega para que javac encuentre JREvaluator.
        DefaultJasperReportsContext contexto = DefaultJasperReportsContext.getInstance();
        String actual = contexto.getProperty(JRCompiler.COMPILER_CLASSPATH);
        String jasper = ubicacion(JREvaluator.class);
        if (!jasper.isEmpty() && (actual == null || !List.of(actual.split(File.pathSeparator)).contains(jasper))) {
            contexto.setProperty(JRCompiler.COMPILER_CLASSPATH,
                    actual == null || actual.isEmpty() ? jasper : jasper + File.pathSeparator + actual);
        }
    }

    // Compartida entre instancias: cada módulo crea su propio servicio al abrirse y compilar con javac tarda segundos.
    private static final Map<Plantilla, JasperReport> COMPILADAS = new ConcurrentHashMap<>();
    private final MarcaInformes marca;

    public MotorInformes() {
        this(new MarcaInformes());
    }

    public MotorInformes(MarcaInformes marca) {
        this.marca = marca;
    }

    /** Compila de antemano las plantillas que falten, para que el primer PDF no espere a javac. */
    public static void precompilar() {
        for (Plantilla plantilla : Plantilla.values()) {
            try {
                compilada(plantilla);
            } catch (JRException | RuntimeException e) {
                // No es grave: se intentará otra vez al generar ese PDF y ahí se avisará al operador.
                System.getLogger(MotorInformes.class.getName()).log(System.Logger.Level.WARNING,
                        "No se pudo precompilar " + plantilla.archivo, e);
            }
        }
    }

    public byte[] generarPdf(Plantilla plantilla, Map<String, Object> parametros, Collection<?> filas) {
        return exportarPdf(plantilla, llenar(plantilla, parametros, filas));
    }

    /** Llena la plantilla sin exportarla; las pruebas leen así el texto de cada página. */
    public JasperPrint llenar(Plantilla plantilla, Map<String, Object> parametros, Collection<?> filas) {
        Map<String, Object> todos = new HashMap<>(parametros);
        todos.put(PARAMETRO_MARCA, new ByteArrayInputStream(marca.obtener().datos()));
        todos.put(JRParameter.REPORT_LOCALE, LOCALE_INFORMES);
        try {
            return JasperFillManager.fillReport(compilada(plantilla), todos, new JRBeanCollectionDataSource(filas));
        } catch (JRException e) {
            throw new InformeException("No se pudo generar el PDF «" + plantilla.titulo + "».", e);
        }
    }

    public static byte[] exportarPdf(Plantilla plantilla, JasperPrint impresion) {
        try {
            return JasperExportManager.exportReportToPdf(impresion);
        } catch (JRException e) {
            throw new InformeException("No se pudo exportar el PDF «" + plantilla.titulo + "».", e);
        }
    }

    private static JasperReport compilada(Plantilla plantilla) throws JRException {
        JasperReport existente = COMPILADAS.get(plantilla);
        if (existente != null) {
            return existente;
        }
        try (InputStream jrxml = MotorInformes.class.getResourceAsStream(CARPETA + plantilla.archivo)) {
            if (jrxml == null) {
                throw new InformeException("Falta la plantilla " + plantilla.archivo + " en la aplicación.", null);
            }
            JasperReport compilado = JasperCompileManager.compileReport(jrxml);
            JasperReport anterior = COMPILADAS.putIfAbsent(plantilla, compilado);
            return anterior == null ? compilado : anterior;
        } catch (IOException e) {
            throw new InformeException("No se pudo leer la plantilla " + plantilla.archivo + ".", e);
        }
    }

    private static String ubicacion(Class<?> clase) {
        try {
            return Path.of(clase.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        } catch (URISyntaxException | RuntimeException e) {
            return "";
        }
    }

    public enum Plantilla {
        CARNET("carnet-donante.jrxml", "Carnet de donante"),
        CONSTANCIA("constancia-donacion.jrxml", "Constancia de donación"),
        INVENTARIO("inventario-vencimientos.jrxml", "Unidades próximas a vencer");

        private final String archivo;
        private final String titulo;

        Plantilla(String archivo, String titulo) {
            this.archivo = archivo;
            this.titulo = titulo;
        }

        public String archivo() {
            return archivo;
        }

        public String titulo() {
            return titulo;
        }
    }
}
