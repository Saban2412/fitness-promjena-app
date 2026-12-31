package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.Exercise;
import ba.fitnesspromjena.core.model.ExerciseInput;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.ExerciseService;
import java.util.function.Consumer;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

final class ExercisePane extends VBox {
    private final PageTasks tasks;
    private boolean started;
    private final ExerciseService service;
    private final AuthenticatedUser actor;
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

    ExercisePane(ExerciseService service, AuthenticatedUser actor, PageTasks tasks) {
        super(14);
        this.service = service;
        this.actor = actor;
        this.tasks = tasks;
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
        list.setPrefWidth(245);
        list.setMinWidth(180);
        query.setMinWidth(90);
        add.getStyleClass().add("secondary");
        archive.getStyleClass().add("secondary");
        heading.getStyleClass().add("heading");
        description.setWrapText(true);
        description.setPrefRowCount(4);
        save.setOnAction(e -> save());
        archive.setOnAction(e -> archive());
        var form = new VBox(9, heading, new Label("Naziv *"), name, new Label("Opis"), description,
                new Label("YouTube link (opcionalno)"), video, new HBox(10, save, archive));
        form.getStyleClass().add("card");
        form.setMinWidth(260);
        var scroll = new ScrollPane(form);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true);
        scroll.setMinWidth(285);
        scroll.setPrefWidth(360);
        scroll.getStyleClass().add("profile-scroll");
        HBox.setHgrow(scroll, Priority.ALWAYS);
        var body = new HBox(16, list, scroll);
        VBox.setVgrow(body, Priority.ALWAYS);
        message.setWrapText(true);
        message.getStyleClass().add("muted");
        getChildren().addAll(new HBox(10, query, find, archived, add), body, message);
    }

    void start() {
        if (started) return;
        started = true;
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
        TrainerTheme.style(dialog);
        dialog.initOwner(getScene().getWindow());
        dialog.setHeaderText("Arhivirati vježbu „" + current.name() + "“?");
        if (dialog.showAndWait().orElse(ButtonType.NO) == ButtonType.YES)
            run(() -> service.archive(actor, current.id()),
                    ok -> load(ok ? "Vježba je arhivirana." : "Vježba više nije dostupna."));
    }

    private <T> void run(PageTasks.Work<T> job, Consumer<T> done) {
        setDisable(true);
        message.setText("Obrada…");
        tasks.submit(job, result -> {
            setDisable(false);
            done.accept(result);
        }, () -> {
            setDisable(false);
            list.setPlaceholder(new Label("Ponovite pretragu."));
            message.setText("Provjerite vezu s bazom i ponovite radnju.");
        });
    }
}
