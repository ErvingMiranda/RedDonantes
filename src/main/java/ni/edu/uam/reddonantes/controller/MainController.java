package ni.edu.uam.reddonantes.controller;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import ni.edu.uam.reddonantes.RedDonantesApplication;

import java.io.IOException;
import java.net.URL;

public class MainController {
    private static final String NOMBRE_APLICACION = "RedDonantes";
    private static final System.Logger REGISTRO = System.getLogger(MainController.class.getName());

    @FXML private StackPane panelContenido;
    @FXML private VBox panelAviso;
    @FXML private Label lblTituloAviso;
    @FXML private Label lblAviso;
    @FXML private Button btnInicio;
    @FXML private Button btnDonantes;
    @FXML private Button btnDonaciones;
    @FXML private Button btnInventario;
    @FXML private Button btnSolicitudes;
    @FXML private Button btnCampanias;
    @FXML private Button btnHospitales;
    @FXML private Label lblContadorInventario;
    @FXML private Label lblContadorSolicitudes;

    private Button botonActivo;
    private Parent vistaInventario;
    private boolean vistaConError;
    private String tituloVentana = NOMBRE_APLICACION;

    @FXML
    private void initialize() {
        panelContenido.sceneProperty()
                .flatMap(Scene::windowProperty)
                .addListener((observable, anterior, ventana) -> {
                    if (ventana instanceof Stage stage) {
                        stage.setTitle(tituloVentana);
                    }
                });
        cargarMuestras();
        mostrarInicio();
    }

    private void cargarMuestras() {
        lblContadorInventario.setText("3");
        lblContadorSolicitudes.setText("2");
    }

    @FXML
    private void mostrarInicio() {
        cargarVista("inicio-view.fxml", "Inicio", btnInicio);
    }

    @FXML
    private void mostrarDonantes() {
        cargarVista("donantes-view.fxml", "Donantes", btnDonantes);
    }

    @FXML
    private void mostrarDonaciones() {
        cargarVista("donaciones-view.fxml", "Donaciones", btnDonaciones);
    }

    @FXML
    private void mostrarInventario() {
        cargarVista("inventario-view.fxml", "Inventario", btnInventario);
    }

    @FXML
    private void mostrarSolicitudes() {
        cargarVista("solicitudes-view.fxml", "Solicitudes", btnSolicitudes);
    }

    @FXML
    private void mostrarCampanias() {
        cargarVista("campanias-view.fxml", "Campañas", btnCampanias);
    }

    @FXML
    private void mostrarHospitales() {
        cargarVista("hospitales-view.fxml", "Hospitales", btnHospitales);
    }

    private void cargarVista(String archivo, String titulo, Button boton) {
        if (boton == botonActivo && !vistaConError) {
            return;
        }
        vistaConError = false;
        URL vista = RedDonantesApplication.class.getResource(archivo);
        if (vista == null) {
            vistaConError = true;
            mostrarAviso(titulo, "Este módulo todavía no está disponible.", "aviso");
        } else {
            try {
                Parent raiz = cargarContenido(archivo, vista);
                panelContenido.getChildren().setAll(raiz);
            } catch (IOException | RuntimeException e) {
                vistaConError = true;
                REGISTRO.log(System.Logger.Level.ERROR, "No se pudo cargar " + archivo, e);
                mostrarAviso(titulo, "No se pudo abrir este módulo. Intente de nuevo; si el problema sigue, avise al equipo.", "aviso-error");
            }
        }
        marcarActivo(boton);
        actualizarTitulo(titulo);
    }

    private Parent cargarContenido(String archivo, URL vista) throws IOException {
        if (!archivo.equals("inventario-view.fxml")) {
            return FXMLLoader.load(vista);
        }
        // Al volver a Inventario, la misma vista termina su descarte pendiente antes de recargar.
        if (vistaInventario == null) {
            vistaInventario = FXMLLoader.load(vista);
        }
        return vistaInventario;
    }

    private void mostrarAviso(String titulo, String mensaje, String estilo) {
        lblTituloAviso.setText(titulo);
        lblAviso.setText(mensaje);
        lblAviso.getStyleClass().removeAll("aviso", "aviso-error");
        lblAviso.getStyleClass().add(estilo);
        panelContenido.getChildren().setAll(panelAviso);
    }

    private void marcarActivo(Button boton) {
        if (botonActivo != null) {
            botonActivo.getStyleClass().remove("activo");
        }
        boton.getStyleClass().add("activo");
        botonActivo = boton;
    }

    private void actualizarTitulo(String modulo) {
        tituloVentana = NOMBRE_APLICACION + " · " + modulo;
        Scene escena = panelContenido.getScene();
        if (escena != null && escena.getWindow() instanceof Stage stage) {
            stage.setTitle(tituloVentana);
        }
    }
}
