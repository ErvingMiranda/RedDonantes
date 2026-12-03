package ni.edu.uam.reddonantes.controller;

import javafx.scene.control.Button;
import javafx.scene.image.ImageView;
import javafx.stage.Window;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import ni.edu.uam.reddonantes.dao.FiltroDonantes;
import ni.edu.uam.reddonantes.model.Campania;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.Donacion;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.service.Aptitud;
import ni.edu.uam.reddonantes.service.DonacionService;
import ni.edu.uam.reddonantes.service.DonanteService;
import ni.edu.uam.reddonantes.service.FichaDonante;
import ni.edu.uam.reddonantes.service.InformeService;
import ni.edu.uam.reddonantes.service.InformeService.FiltroInventario;
import ni.edu.uam.reddonantes.service.InformeService.InformePreparado;
import ni.edu.uam.reddonantes.service.InventarioService;
import ni.edu.uam.reddonantes.service.InventarioService.Unidad;
import ni.edu.uam.reddonantes.service.ServicioException;
import ni.edu.uam.reddonantes.service.ValidacionException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicReference;

import static ni.edu.uam.reddonantes.controller.PruebasFx.cargarVista;
import static ni.edu.uam.reddonantes.controller.PruebasFx.departamento;
import static ni.edu.uam.reddonantes.controller.PruebasFx.enFx;
import static ni.edu.uam.reddonantes.controller.PruebasFx.esperar;
import static ni.edu.uam.reddonantes.controller.PruebasFx.visible;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Flujo de los tres PDF en las vistas, sin base de datos ni JasperReports: el servicio de informes es falso y el
// FileChooser se reemplaza por un selector que devuelve un archivo de la carpeta temporal (o null = cancelar).
class InformesPdfControllerTest {

    private static final byte[] PDF = pdf(20);
    private final InformesFalsos informes = new InformesFalsos();
    private final AtomicReference<File> destino = new AtomicReference<>();
    private final List<String> nombresSugeridos = new CopyOnWriteArrayList<>();
    private final GeneracionPdf.SelectorArchivo selector = (ventana, nombre) -> {
        nombresSugeridos.add(nombre);
        return destino.get();
    };

    @BeforeAll
    static void iniciarJavaFx() {
        PruebasFx.iniciar();
    }

    @Test
    void inventarioProponeLosFiltrosDePantallaBloqueaElSegundoClicYGuardaElArchivoElegido(@TempDir Path carpeta)
            throws Exception {
        AtomicReference<FiltroInventario> sugerido = new AtomicReference<>();
        var vista = cargarInventario((ventana, propuesta) -> {
            sugerido.set(propuesta);
            return Optional.of(propuesta);
        });
        elegir(vista, "cmbFiltroComponente", "Plasma");
        elegir(vista, "cmbFiltroGrupo", "O−");
        destino.set(carpeta.resolve("vencimientos.pdf").toFile());
        CompletableFuture<InformePreparado> respuesta = informes.nuevaRespuesta();

        enFx(() -> boton(vista, "btnInformePdf").fire());
        LocalDate hoy = LocalDate.now();
        assertEquals(new FiltroInventario(hoy, hoy.plusDays(30), Componente.PLASMA, GrupoAbo.O, FactorRh.NEGATIVO),
                sugerido.get());
        esperar("informe pedido", () -> informes.pedidos.size() == 1);
        assertTrue(enFx(() -> boton(vista, "btnInformePdf").isDisabled()));
        enFx(() -> boton(vista, "btnInformePdf").fire());
        assertEquals(1, informes.pedidos.size());

        respuesta.complete(new InformePreparado("unidades-por-vencer.pdf", PDF, 3, "Informe de vencimientos (3 unidades)"));
        esperarPagina(1);
        assertTrue(nombresSugeridos.isEmpty());
        enFx(() -> controlPdf("#pagina-siguiente", Button.class).fire());
        esperarPagina(2);
        enFx(() -> {
            ImageView pagina = controlPdf("#imagen-pdf", ImageView.class);
            assertEquals(1224.0, pagina.getImage().getWidth());
            assertEquals(612.0, pagina.getFitWidth());
            controlPdf("#ampliar-pdf", Button.class).fire();
            assertEquals(765.0, pagina.getFitWidth());
            controlPdf("#reducir-pdf", Button.class).fire();
            assertEquals(612.0, pagina.getFitWidth());
        });
        guardarVistaPrevia();
        esperar("PDF guardado", () -> visible(vista, "lblResultado"));
        assertEquals("Informe de vencimientos (3 unidades) guardado en «vencimientos.pdf».", texto(vista, "lblResultado"));
        assertEquals(List.of("unidades-por-vencer.pdf"), nombresSugeridos);
        assertArrayEquals(PDF, Files.readAllBytes(carpeta.resolve("vencimientos.pdf")));
        assertFalse(enFx(() -> boton(vista, "btnInformePdf").isDisabled()));
    }

    @Test
    void cancelarElDialogoOElArchivoNoEscribeNada(@TempDir Path carpeta) throws Exception {
        AtomicReference<Optional<FiltroInventario>> respuestaDialogo = new AtomicReference<>(Optional.empty());
        var vista = cargarInventario((ventana, propuesta) -> respuestaDialogo.get());
        enFx(() -> boton(vista, "btnInformePdf").fire());
        assertEquals(0, informes.pedidos.size());
        assertFalse(visible(vista, "lblResultado"));

        LocalDate hoy = LocalDate.now();
        respuestaDialogo.set(Optional.of(new FiltroInventario(hoy, hoy, null, null, null)));
        destino.set(null);
        informes.nuevaRespuesta().complete(new InformePreparado("x.pdf", PDF, 0, "Informe"));
        enFx(() -> boton(vista, "btnInformePdf").fire());
        guardarVistaPrevia();
        esperar("se puede seguir revisando", () -> controlPdf("#estado-pdf", Label.class).getText().contains("No se eligió"));
        enFx(() -> controlPdf("#cancelar-pdf", Button.class).fire());
        try (var archivos = Files.list(carpeta)) {
            assertEquals(0, archivos.count());
        }
        assertFalse(enFx(() -> boton(vista, "btnInformePdf").isDisabled()));
    }

    @Test
    void unFalloAlPrepararElInformeSeMuestraYDevuelveElBoton() {
        var vista = cargarInventario((ventana, propuesta) -> Optional.of(propuesta));
        informes.nuevaRespuesta().completeExceptionally(
                new ServicioException("No hay conexión con la base de datos.", true, null));
        enFx(() -> boton(vista, "btnInformePdf").fire());
        esperar("error visible", () -> visible(vista, "lblError"));
        assertEquals("No hay conexión con la base de datos.", texto(vista, "lblError"));
        assertTrue(nombresSugeridos.isEmpty());
        assertFalse(enFx(() -> boton(vista, "btnInformePdf").isDisabled()));
    }

    @Test
    void laConstanciaValidaElNumeroYTomaElDeLaFilaElegida(@TempDir Path carpeta) throws Exception {
        var vista = cargarVista("donaciones-view.fxml", new DonacionesController(new DonacionesFalsas(), informes, selector));
        assertTrue(enFx(() -> boton(vista, "btnConstanciaPdf").isDisabled()));

        escribir(vista, "txtNumeroDonacion", "12a");
        enFx(() -> boton(vista, "btnConstanciaPdf").fire());
        assertTrue(visible(vista, "lblErrorNumero"));
        assertTrue(texto(vista, "lblErrorNumero").contains("entero mayor que cero"));
        assertEquals(0, informes.pedidos.size());

        escribir(vista, "txtNumeroDonacion", "99");
        assertFalse(visible(vista, "lblErrorNumero"));
        informes.nuevaRespuesta().completeExceptionally(new ValidacionException("No existe la donación N.º 99."));
        enFx(() -> boton(vista, "btnConstanciaPdf").fire());
        esperar("donación inexistente", () -> visible(vista, "lblErrorNumero"));
        assertEquals("No existe la donación N.º 99.", texto(vista, "lblErrorNumero"));
        assertEquals(List.of("constancia 99"), informes.pedidos);

        Donacion donacion = new Donacion() {
            @Override
            public Long getId() {
                return 21L;
            }
        };
        donacion.setFechaDonacion(LocalDate.of(2026, 11, 28));
        @SuppressWarnings("unchecked")
        TableView<Donacion> historial = (TableView<Donacion>) vista.get("tblHistorial");
        enFx(() -> {
            historial.getItems().setAll(donacion);
            historial.getSelectionModel().select(0);
        });
        assertEquals("21", texto(vista, "txtNumeroDonacion"));

        destino.set(carpeta.resolve("constancia.pdf").toFile());
        informes.nuevaRespuesta().complete(new InformePreparado("constancia-donacion-21.pdf",
                PDF, 1, "Constancia de la donación N.º 21"));
        enFx(() -> boton(vista, "btnConstanciaPdf").fire());
        guardarVistaPrevia();
        esperar("constancia guardada", () -> visible(vista, "lblResultadoConstancia"));
        assertEquals("Constancia de la donación N.º 21 guardado en «constancia.pdf».",
                texto(vista, "lblResultadoConstancia"));
        assertEquals("constancia 21", informes.pedidos.get(1));
        assertTrue(Files.exists(carpeta.resolve("constancia.pdf")));
    }

    @Test
    void elCarnetSoloSeOfreceParaUnDonanteActivoSeleccionado(@TempDir Path carpeta) throws Exception {
        Departamento managua = departamento(10, "Managua");
        Donante activo = donante(7L, managua, true);
        Donante deBaja = donante(9L, managua, false);
        var vista = cargarVista("donantes-view.fxml",
                new DonantesController(new DonantesFalsos(managua, List.of(activo, deBaja)), informes, selector));
        TableView<?> tabla = (TableView<?>) vista.get("tblDonantes");
        esperar("dos filas", () -> tabla.getItems().size() == 2);
        assertTrue(enFx(() -> boton(vista, "btnCarnetPdf").isDisabled()));

        seleccionarFila(tabla, 1);
        assertTrue(enFx(() -> boton(vista, "btnCarnetPdf").isDisabled()));
        seleccionarFila(tabla, 0);
        assertFalse(enFx(() -> boton(vista, "btnCarnetPdf").isDisabled()));

        destino.set(carpeta.resolve("carnet.pdf").toFile());
        CompletableFuture<InformePreparado> respuesta = informes.nuevaRespuesta();
        enFx(() -> boton(vista, "btnCarnetPdf").fire());
        esperar("carnet pedido", () -> informes.pedidos.size() == 1);
        assertEquals("carnet 7", informes.pedidos.get(0));
        assertTrue(enFx(() -> boton(vista, "btnCarnetPdf").isDisabled()));
        byte[] carnet = pdf(20, new PDRectangle(240, 150));
        respuesta.complete(new InformePreparado("carnet-donante-7.pdf", carnet, 1, "Carnet de Ana Prueba"));
        esperarPagina(1);
        assertEquals(420.0, enFx(() -> controlPdf("#imagen-pdf", ImageView.class).getFitWidth()));
        guardarVistaPrevia();
        esperar("carnet guardado", () -> texto(vista, "lblResultado").contains("guardado"));
        assertEquals("Carnet de Ana Prueba guardado en «carnet.pdf».", texto(vista, "lblResultado"));
        assertArrayEquals(carnet, Files.readAllBytes(carpeta.resolve("carnet.pdf")));
        assertFalse(enFx(() -> boton(vista, "btnCarnetPdf").isDisabled()));
    }

    @Test
    void volverAParametrosPreparaUnPdfNuevoYGuardarConservaSusBytes(@TempDir Path carpeta) throws Exception {
        LocalDate hoy = LocalDate.now();
        var corregido = new FiltroInventario(hoy, hoy.plusDays(2), Componente.PLASMA, null, null);
        var propuestas = new CopyOnWriteArrayList<FiltroInventario>();
        var vista = cargarInventario((ventana, propuesta) -> {
            propuestas.add(propuesta);
            return Optional.of(propuestas.size() == 1 ? propuesta : corregido);
        });
        informes.nuevaRespuesta().complete(new InformePreparado("previo.pdf", PDF, 0, "Sin unidades"));
        enFx(() -> boton(vista, "btnInformePdf").fire());
        esperarPagina(1);
        assertTrue(enFx(() -> controlPdf("#estado-pdf", Label.class).getText().contains("No hay unidades")));
        byte[] nuevo = pdf(90);
        informes.nuevaRespuesta().complete(new InformePreparado("corregido.pdf", nuevo, 1, "Informe corregido"));
        enFx(() -> controlPdf("#parametros-pdf", Button.class).fire());
        esperar("segundo filtro aplicado", () -> informes.pedidos.size() == 2);
        assertEquals(propuestas.getFirst(), propuestas.getLast());
        assertEquals(corregido, informes.pedidos.getLast());

        destino.set(carpeta.resolve("inexistente/corregido.pdf").toFile());
        guardarVistaPrevia();
        esperar("error de escritura", () -> controlPdf("#estado-pdf", Label.class).getText().startsWith("No se pudo guardar"));
        destino.set(carpeta.resolve("corregido.pdf").toFile());
        guardarVistaPrevia();
        esperar("guardado tras reintento", () -> visible(vista, "lblResultado"));
        assertArrayEquals(nuevo, Files.readAllBytes(carpeta.resolve("corregido.pdf")));
        assertEquals(2, informes.pedidos.size());
        try (var archivos = Files.list(carpeta)) {
            assertEquals(1, archivos.count());
        }
    }

    @Test
    void cambiarElNumeroMientrasSePreparaDescartaLaVistaAnteriorYElPdfIlegibleNoSeGuarda() {
        var vista = cargarVista("donaciones-view.fxml", new DonacionesController(new DonacionesFalsas(), informes, selector));
        var respuesta = informes.nuevaRespuesta();
        escribir(vista, "txtNumeroDonacion", "21");
        enFx(() -> boton(vista, "btnConstanciaPdf").fire());
        esperar("constancia 21", () -> informes.pedidos.size() == 1);
        escribir(vista, "txtNumeroDonacion", "22");
        respuesta.complete(new InformePreparado("anterior.pdf", PDF, 1, "Anterior"));
        esperar("botón disponible", () -> !boton(vista, "btnConstanciaPdf").isDisable());
        assertTrue(enFx(() -> ventanaPrevia() == null));

        informes.nuevaRespuesta().complete(new InformePreparado("nuevo.pdf", new byte[]{42}, 1, "Nuevo"));
        enFx(() -> boton(vista, "btnConstanciaPdf").fire());
        esperar("error de renderizado", () -> ventanaPrevia() != null
                && controlPdf("#estado-pdf", Label.class).getText().startsWith("No se pudo mostrar"));
        assertEquals(List.of("constancia 21", "constancia 22"), informes.pedidos);
        assertTrue(enFx(() -> controlPdf("#guardar-pdf", Button.class).isDisable()));
        assertTrue(nombresSugeridos.isEmpty());
        enFx(() -> controlPdf("#cancelar-pdf", Button.class).fire());
    }

    private static void guardarVistaPrevia() {
        esperar("documento renderizado", () -> ventanaPrevia() != null
                && !controlPdf("#guardar-pdf", Button.class).isDisable());
        enFx(() -> controlPdf("#guardar-pdf", Button.class).fire());
    }

    private static void esperarPagina(int pagina) {
        esperar("página visible", () -> ventanaPrevia() != null
                && controlPdf("#numero-pagina-pdf", Label.class).getText().equals("Página " + pagina + " de 2")
                && controlPdf("#imagen-pdf", ImageView.class).getImage() != null);
    }

    private static Window ventanaPrevia() {
        return Window.getWindows().stream()
                .filter(ventana -> "vista-previa-pdf".equals(ventana.getScene().getRoot().getId()))
                .findFirst().orElse(null);
    }

    private static <T> T controlPdf(String selector, Class<T> tipo) {
        return tipo.cast(ventanaPrevia().getScene().lookup(selector));
    }

    private static byte[] pdf(int posicion) {
        return pdf(posicion, PDRectangle.LETTER);
    }

    private static byte[] pdf(int posicion, PDRectangle tamano) {
        try (var documento = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
            for (int pagina = 0; pagina < 2; pagina++) {
                var hoja = new PDPage(tamano);
                documento.addPage(hoja);
                try (var dibujo = new PDPageContentStream(documento, hoja)) {
                    dibujo.addRect(posicion + pagina * 100, 20, 150, 220);
                    dibujo.fill();
                }
            }
            documento.save(bytes);
            return bytes.toByteArray();
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
    }

    private Map<String, Object> cargarInventario(InventarioController.PedirFiltro pedirFiltro) {
        InventarioService inventario = new InventarioService() {
            @Override
            public List<Unidad> listar() {
                return List.of();
            }
        };
        var vista = cargarVista("inventario-view.fxml",
                new InventarioController(inventario, informes, selector, pedirFiltro));
        esperar("inventario cargado", () -> visible(vista, "lblExistencias"));
        return vista;
    }

    // Sin orden elegido, la tabla conserva el orden en que el servicio entregó las filas.
    private static void seleccionarFila(TableView<?> tabla, int fila) {
        enFx(() -> tabla.getSelectionModel().select(fila));
    }

    private static Donante donante(long id, Departamento departamento, boolean activo) {
        Donante donante = new Donante() {
            @Override
            public Long getId() {
                return id;
            }
        };
        donante.setNombres("Ana");
        donante.setApellidos("Prueba " + id);
        donante.setCedula("001-150390-000" + (id % 10) + "A");
        donante.setDepartamento(departamento);
        donante.setGrupoAbo(GrupoAbo.O);
        donante.setFactorRh(FactorRh.POSITIVO);
        if (!activo) {
            donante.darDeBaja(LocalDate.now().minusDays(3), "Prueba");
        }
        return donante;
    }

    @SuppressWarnings("unchecked")
    private static void elegir(Map<String, Object> vista, String id, String opcion) {
        enFx(() -> ((ComboBox<String>) vista.get(id)).getSelectionModel().select(opcion));
    }

    private static void escribir(Map<String, Object> vista, String id, String texto) {
        enFx(() -> ((TextField) vista.get(id)).setText(texto));
    }

    private static Button boton(Map<String, Object> vista, String id) {
        return (Button) vista.get(id);
    }

    private static String texto(Map<String, Object> vista, String id) {
        return enFx(() -> vista.get(id) instanceof Label etiqueta ? etiqueta.getText()
                : ((TextField) vista.get(id)).getText());
    }

    private static final class InformesFalsos extends InformeService {
        final List<Object> pedidos = new CopyOnWriteArrayList<>();
        private volatile CompletableFuture<InformePreparado> respuesta = new CompletableFuture<>();

        InformesFalsos() {
            super(null, null, null, null, Clock.systemDefaultZone());
        }

        CompletableFuture<InformePreparado> nuevaRespuesta() {
            respuesta = new CompletableFuture<>();
            return respuesta;
        }

        @Override
        public InformePreparado prepararCarnet(Long idDonante) {
            pedidos.add("carnet " + idDonante);
            return esperarRespuesta();
        }

        @Override
        public InformePreparado prepararConstancia(Long idDonacion) {
            pedidos.add("constancia " + idDonacion);
            return esperarRespuesta();
        }

        @Override
        public InformePreparado prepararInventario(FiltroInventario filtro) {
            pedidos.add(filtro);
            return esperarRespuesta();
        }

        private InformePreparado esperarRespuesta() {
            try {
                return respuesta.get();
            } catch (ExecutionException e) {
                throw (RuntimeException) e.getCause();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
    }

    private static final class DonacionesFalsas extends DonacionService {
        @Override
        public List<Campania> listarCampaniasElegibles() {
            return List.of();
        }
    }

    private static final class DonantesFalsos extends DonanteService {
        private final Departamento departamento;
        private final List<Donante> donantes;

        DonantesFalsos(Departamento departamento, List<Donante> donantes) {
            this.departamento = departamento;
            this.donantes = donantes;
        }

        @Override
        public List<Departamento> listarDepartamentos() {
            return List.of(departamento);
        }

        @Override
        public List<Donante> filtrar(FiltroDonantes filtro) {
            return donantes;
        }

        @Override
        public FichaDonante consultarFicha(Long id) {
            Donante donante = donantes.stream().filter(candidato -> candidato.getId().equals(id)).findFirst().orElseThrow();
            return new FichaDonante(donante, null, 0, new Aptitud(Aptitud.Estado.PENDIENTE, ""));
        }

        @Override
        public Map<Long, Aptitud> evaluarAptitudes(List<Donante> lista, LocalDate fecha) {
            Map<Long, Aptitud> aptitudes = new HashMap<>();
            lista.forEach(donante -> aptitudes.put(donante.getId(), new Aptitud(Aptitud.Estado.PENDIENTE, "")));
            return aptitudes;
        }
    }
}
