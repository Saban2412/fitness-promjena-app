package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.Exercise;
import ba.fitnesspromjena.core.model.ExerciseInput;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.ExerciseService;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.sql.SQLException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

public final class ExerciseWindow {
    private final Stage window = new Stage();
    private final ExerciseService service;
    private final AuthenticatedUser actor;
    private final Executor worker;
    private final VBox root = new VBox(14);
    private final TextField query = new TextField();
    private final CheckBox archived = new CheckBox("Arhiva");
    private final ListView<Exercise> list = new ListView<>();
    private final TextField name = new TextField();
    private final TextArea description = new TextArea();
    private final TextField video = new TextField();
    private final Button save = new Button("Dodaj");
    private final Button archive = new Button("Arhiviraj");
    private final Label message = new Label();
    private final Label heading = new Label();
    private Exercise selected;

    public ExerciseWindow(Stage owner, ExerciseService service, AuthenticatedUser actor, Executor worker) {
        this.service = service;
        this.actor = actor;
        this.worker = worker;
        window.initOwner(owner);
        window.initModality(Modality.WINDOW_MODAL);
        window.setTitle("Fitness Promjena • Katalog vježbi");
        window.setOnCloseRequest(e -> { if (root.isDisabled()) e.consume(); });
        query.setPromptText("Naziv ili dio opisa");
        var find = new Button("Pretraži");
        var add = new Button("Nova vježba");
        HBox.setHgrow(query, Priority.ALWAYS);
        find.setOnAction(e -> load(""));
        query.setOnAction(e -> load(""));
        archived.setOnAction(e -> load(""));
        add.setOnAction(e -> {
            archived.setSelected(false);
            query.clear();
            load("");
            name.requestFocus();
        });
        list.setCellFactory(view -> new ListCell<>() {
            @Override protected void updateItem(Exercise item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.name());
            }
        });
        list.getSelectionModel().selectedItemProperty().addListener((obs, old, item) -> edit(item));
        list.setPrefWidth(265);
        heading.setStyle("-fx-font-size: 19px; -fx-font-weight: bold;");
        description.setWrapText(true);
        description.setPrefRowCount(5);
        save.setOnAction(e -> save());
        archive.setOnAction(e -> archive());
        var form = new VBox(9, heading, new Label("Naziv *"), name, new Label("Opis"), description,
                new Label("YouTube link (opcionalno)"), video, new HBox(10, save, archive));
        HBox.setHgrow(form, Priority.ALWAYS);
        var body = new HBox(20, list, form);
        VBox.setVgrow(body, Priority.ALWAYS);
        root.setPadding(new Insets(22));
        message.setWrapText(true);
        root.getChildren().addAll(new HBox(12, query, find, archived, add), body, message);
        window.setScene(new Scene(root, 790, 510));
        window.setMinWidth(690);
        window.setMinHeight(540);
    }

    public void show() {
        window.show();
        load("");
    }

    private void edit(Exercise item) {
        selected = item;
        boolean readOnly = archived.isSelected();
        heading.setText(readOnly ? "Arhiva" : item == null ? "Nova vježba" : "Uredi vježbu");
        name.setText(item == null ? "" : item.name());
        description.setText(item == null ? "" : item.description());
        video.setText(item == null ? "" : item.videoUrl());
        for (TextInputControl field : new TextInputControl[]{name, description, video})
            field.setEditable(!readOnly);
        save.setText(item == null ? "Dodaj" : "Sačuvaj");
        save.setDisable(readOnly);
        archive.setDisable(readOnly || item == null);
    }

    private void load(String notice) {
        String term = query.getText();
        boolean history = archived.isSelected();
        list.getItems().clear();
        edit(null);
        list.setPlaceholder(new Label("Učitavanje…"));
        run(() -> service.search(actor, term, history), rows -> {
            list.getItems().setAll(rows);
            list.setPlaceholder(new Label(history ? "Nema rezultata u arhivi."
                    : term.isBlank() ? "Dodajte prvu vježbu." : "Nema rezultata."));
            message.setText(notice + " Broj rezultata: " + rows.size());
        });
    }

    private void save() {
        try {
            var input = new ExerciseInput(name.getText(), description.getText(), video.getText());
            var current = selected;
            run(() -> current == null ? service.create(actor, input) > 0
                    : service.update(actor, current.id(), input), ok -> {
                query.clear();
                load(ok ? "Vježba je sačuvana." : "Vježba više nije dostupna.");
            });
        } catch (IllegalArgumentException invalid) {
            message.setText(invalid.getMessage());
        }
    }

    private void archive() {
        var current = selected;
        if (current == null) return;
        var dialog = new Alert(Alert.AlertType.CONFIRMATION,
                "Raniji treninzi ostaju sačuvani. Vježba više neće biti dostupna za nove treninge.",
                ButtonType.YES, ButtonType.NO);
        dialog.initOwner(window);
        dialog.setHeaderText("Arhivirati vježbu „" + current.name() + "“?");
        if (dialog.showAndWait().orElse(ButtonType.NO) == ButtonType.YES)
            run(() -> service.archive(actor, current.id()),
                    ok -> load(ok ? "Vježba je arhivirana." : "Vježba više nije dostupna."));
    }

    private interface Work<T> { T execute() throws SQLException; }

    private <T> void run(Work<T> job, Consumer<T> done) {
        root.setDisable(true);
        message.setText("Obrada…");
        worker.execute(() -> {
            try {
                T result = job.execute();
                Platform.runLater(() -> {
                    root.setDisable(false);
                    done.accept(result);
                });
            } catch (SQLException | RuntimeException failure) {
                Platform.runLater(() -> {
                    root.setDisable(false);
                    list.setPlaceholder(new Label("Ponovite pretragu."));
                    if (failure instanceof SecurityException) {
                        list.getItems().clear();
                        edit(null);
                        message.setText("Pristup odbijen. Zatvorite katalog i prijavite se ponovo.");
                    } else message.setText("Provjerite vezu s bazom i ponovite radnju.");
                });
            }
        });
    }
}
