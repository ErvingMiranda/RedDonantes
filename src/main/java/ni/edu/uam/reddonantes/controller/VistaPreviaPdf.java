package ni.edu.uam.reddonantes.controller;

import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import ni.edu.uam.reddonantes.RedDonantesApplication;
import ni.edu.uam.reddonantes.informes.RenderizadorPdf;
import ni.edu.uam.reddonantes.service.InformeService;
import ni.edu.uam.reddonantes.service.InformeService.InformePreparado;
import ni.edu.uam.reddonantes.service.ServicioException;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.util.function.Consumer;

final class VistaPreviaPdf {

    private static final System.Logger REGISTRO = System.getLogger(VistaPreviaPdf.class.getName());
    private static final int ZOOM_INICIAL_CARNET = 175;
    private static final int ANCHO_RENDER_PAGINA_PEQUENA = 800;
    private static final double PORCENTAJE_TAMANO_REAL = 100.0;
    private static final int ZOOM_MINIMO = 50;
    private static final int ZOOM_MAXIMO = 200;
    private final Dialog<ButtonType> dialogo = new Dialog<>();
    private final ButtonType guardar = new ButtonType("Guardar PDF", ButtonBar.ButtonData.OK_DONE);
    private final ButtonType parametros = new ButtonType("Volver a parámetros", ButtonBar.ButtonData.BACK_PREVIOUS);
    private final Button anterior = boton("Anterior", "pagina-anterior");
    private final Button siguiente = boton("Siguiente", "pagina-siguiente");
    private final Button reducir = boton("−", "reducir-pdf");
    private final Button ampliar = boton("+", "ampliar-pdf");
    private final Label numero = new Label();
    private final Label escala = new Label();
    private final Label estado = new Label();
    private final ProgressIndicator progreso = new ProgressIndicator();
    private final ImageView imagen = new ImageView();
    private final ScrollPane visor = new ScrollPane(new StackPane(imagen));
    private final InformePreparado informe;
    private final byte[] pdf;
    private int pagina;
    private int total;
    private int zoom = 100;
    private boolean guardando;
    private boolean renderizando;

    VistaPreviaPdf(Window ventana, InformePreparado informe, InformeService servicio,
                   GeneracionPdf.SelectorArchivo selector, Runnable terminar, Consumer<String> informar,
                   Runnable volverAParametros) {
        this.informe = informe;
        pdf = informe.pdf();
        dialogo.setTitle("Vista previa del PDF · Flevia");
        dialogo.setResizable(true);
        if (ventana != null) {
            dialogo.initOwner(ventana);
        }

        var panel = dialogo.getDialogPane();
        panel.setId("vista-previa-pdf");
        panel.setHeaderText(informe.descripcion());
        panel.getStylesheets().add(RedDonantesApplication.class.getResource("css/estilos.css").toExternalForm());
        panel.getButtonTypes().addAll(guardar, ButtonType.CANCEL);
        if (volverAParametros != null) {
            panel.getButtonTypes().add(parametros);
            panel.lookupButton(parametros).setId("parametros-pdf");
        }
        panel.lookupButton(guardar).setId("guardar-pdf");
        panel.lookupButton(guardar).getStyleClass().add("boton-primario");
        panel.lookupButton(guardar).addEventFilter(ActionEvent.ACTION, evento -> {
            evento.consume();
            guardar(servicio, selector, informar);
        });
        ((Button) panel.lookupButton(guardar)).setDefaultButton(false);
        panel.lookupButton(ButtonType.CANCEL).setId("cancelar-pdf");
        ((Button) panel.lookupButton(ButtonType.CANCEL)).setText("Cancelar");
        dialogo.setOnCloseRequest(evento -> {
            if (guardando) {
                evento.consume();
            }
        });
        dialogo.setOnHidden(evento -> {
            terminar.run();
            if (dialogo.getResult() == parametros) {
                volverAParametros.run();
            }
        });

        numero.setId("numero-pagina-pdf");
        estado.setId("estado-pdf");
        imagen.setId("imagen-pdf");
        imagen.setAccessibleText("Página del PDF");
        imagen.setPreserveRatio(true);
        visor.setPrefViewportWidth(690);
        visor.setPrefViewportHeight(485);
        visor.setFitToWidth(true);
        visor.setFitToHeight(true);
        visor.setPannable(true);
        progreso.setPrefSize(20, 20);
        progreso.managedProperty().bind(progreso.visibleProperty());
        reducir.setAccessibleText("Reducir zoom");
        ampliar.setAccessibleText("Ampliar zoom");
        anterior.setOnAction(evento -> renderizar(pagina - 1));
        siguiente.setOnAction(evento -> renderizar(pagina + 1));
        reducir.setOnAction(evento -> ajustarZoom(zoom - 25));
        ampliar.setOnAction(evento -> ajustarZoom(zoom + 25));

        HBox barra = new HBox(10, anterior, numero, siguiente, reducir, escala, ampliar, progreso);
        barra.setAlignment(Pos.CENTER_LEFT);
        VBox contenido = new VBox(10, barra, visor, estado);
        contenido.setPadding(new Insets(4));
        estado.setWrapText(true);
        VBox.setVgrow(visor, Priority.ALWAYS);
        panel.setContent(contenido);
    }

    void mostrar() {
        renderizar(0);
        dialogo.show();
    }

    private void renderizar(int indice) {
        renderizando = true;
        imagen.setImage(null);
        estado.setText("Mostrando página…");
        actualizarControles();
        TareaSegundoPlano.ejecutar(() -> {
            var paginaRenderizada = RenderizadorPdf.renderizar(pdf, indice);
            var render = new Image(new ByteArrayInputStream(paginaRenderizada.png()));
            if (render.isError()) {
                throw new IllegalStateException("No se pudo mostrar la imagen de la página.", render.getException());
            }
            return new PaginaVista(paginaRenderizada.total(), render);
        }, resultado -> {
            if (!dialogo.isShowing()) {
                return;
            }
            if (total == 0 && resultado.imagen().getWidth() < ANCHO_RENDER_PAGINA_PEQUENA) {
                zoom = ZOOM_INICIAL_CARNET;
            }
            pagina = indice;
            total = resultado.total();
            imagen.setImage(resultado.imagen());
            visor.setVvalue(0);
            visor.setHvalue(0);
            ajustarZoom(zoom);
            estado.setText(informe.registros() == 0 ? "No hay unidades para los parámetros elegidos." : "");
            renderizando = false;
            actualizarControles();
        }, error -> {
            if (!dialogo.isShowing()) {
                return;
            }
            renderizando = false;
            estado.setText("No se pudo mostrar la página del PDF.");
            actualizarControles();
            REGISTRO.log(System.Logger.Level.WARNING, "Falló el renderizado del PDF", error);
        });
    }

    private void ajustarZoom(int porcentaje) {
        zoom = porcentaje;
        escala.setText(zoom + " %");
        if (imagen.getImage() != null) {
            imagen.setFitWidth(imagen.getImage().getWidth() * zoom
                    / (RenderizadorPdf.ESCALA_RENDER * PORCENTAJE_TAMANO_REAL));
        }
        actualizarControles();
    }

    private void guardar(InformeService servicio, GeneracionPdf.SelectorArchivo selector, Consumer<String> informar) {
        if (guardando || renderizando || imagen.getImage() == null) {
            return;
        }
        guardando = true;
        actualizarControles();
        File archivo;
        try {
            archivo = selector.elegir(dialogo.getDialogPane().getScene().getWindow(), informe.nombreSugerido());
        } catch (RuntimeException error) {
            falloDeEscritura(error);
            return;
        }
        if (archivo == null) {
            guardando = false;
            estado.setText("No se eligió un archivo. Puede seguir revisando el PDF.");
            actualizarControles();
            return;
        }
        estado.setText("Guardando PDF…");
        TareaSegundoPlano.ejecutar(() -> servicio.guardar(informe, archivo.toPath()), ruta -> {
            guardando = false;
            dialogo.close();
            informar.accept(informe.descripcion() + " guardado en «" + ruta.getFileName() + "».");
        }, this::falloDeEscritura);
    }

    private void falloDeEscritura(Throwable error) {
        guardando = false;
        estado.setText(error instanceof ServicioException ? error.getMessage() : "No se pudo guardar el PDF. Intente de nuevo.");
        actualizarControles();
        REGISTRO.log(System.Logger.Level.WARNING, "Falló el guardado del PDF", error);
    }

    private void actualizarControles() {
        boolean ocupado = renderizando || guardando;
        anterior.setDisable(ocupado || pagina == 0);
        siguiente.setDisable(ocupado || pagina + 1 >= total);
        reducir.setDisable(ocupado || zoom <= ZOOM_MINIMO || imagen.getImage() == null);
        ampliar.setDisable(ocupado || zoom >= ZOOM_MAXIMO || imagen.getImage() == null);
        numero.setText(total == 0 ? "Página —" : "Página " + (pagina + 1) + " de " + total);
        escala.setText(zoom + " %");
        progreso.setVisible(ocupado);
        var panel = dialogo.getDialogPane();
        panel.lookupButton(guardar).setDisable(ocupado || imagen.getImage() == null);
        panel.lookupButton(ButtonType.CANCEL).setDisable(guardando);
        if (panel.lookupButton(parametros) != null) {
            panel.lookupButton(parametros).setDisable(guardando);
        }
    }

    private static Button boton(String texto, String id) {
        Button boton = new Button(texto);
        boton.setId(id);
        boton.getStyleClass().add("boton-secundario");
        return boton;
    }

    private record PaginaVista(int total, Image imagen) {
    }
}
