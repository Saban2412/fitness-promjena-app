package ba.fitnesspromjena.desktop;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;

public class FitnessPromjenaApp extends Application {

    @Override
    public void start(Stage stage) throws IOException {

        URL viewLocation = Objects.requireNonNull(
                getClass().getResource("/view/main-view.fxml"),
                "FXML file not found: /view/main-view.fxml"
        );

        FXMLLoader loader = new FXMLLoader(viewLocation);

        Parent root = loader.load();

        Scene scene = new Scene(root, 1280, 720);

        stage.setTitle("Fitness Promjena");
        stage.setMinWidth(960);
        stage.setMinHeight(600);
        stage.setScene(scene);
        stage.show();
    }
}