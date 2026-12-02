package ni.edu.uam.reddonantes;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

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
    }
}
