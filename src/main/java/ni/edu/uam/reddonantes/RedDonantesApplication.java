package ni.edu.uam.reddonantes;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import ni.edu.uam.reddonantes.informes.MotorInformes;

import java.io.IOException;

public class RedDonantesApplication extends Application {
    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader fxmlLoader = new FXMLLoader(RedDonantesApplication.class.getResource("main-view.fxml"));
        Scene scene = new Scene(fxmlLoader.load());
        stage.setTitle("Flevia");
        for (int tamano : new int[]{16, 32, 48, 256}) {
            stage.getIcons().add(new Image(RedDonantesApplication.class
                    .getResource("img/flevia-icono-" + tamano + ".png").toExternalForm()));
        }
        stage.setMinWidth(1024);
        stage.setMinHeight(640);
        stage.setScene(scene);
        stage.show();
        precompilarInformes();
    }

    // Con la ventana ya visible, las plantillas PDF se compilan en segundo plano mientras el operador revisa Inicio.
    private static void precompilarInformes() {
        Thread hilo = new Thread(MotorInformes::precompilar, "reddonantes-precompilar-informes");
        hilo.setDaemon(true);
        hilo.setPriority(Thread.MIN_PRIORITY);
        hilo.start();
    }
}
