package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.WorkoutTemplate;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Saved;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.ExerciseService;
import ba.fitnesspromjena.core.service.TemplateService;
import ba.fitnesspromjena.desktop.controller.WorkoutEditor.Choice;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

final class TemplatePane extends VBox {
    private record Options(List<Choice> templates, List<Choice> active, List<Choice> archived) {}

    private final TemplateService service;
    private final ExerciseService catalog;
    private final AuthenticatedUser actor;
    private final PageTasks tasks;
    private final ComboBox<Choice> picker = new ComboBox<>();
    private final WorkoutEditor editor = new WorkoutEditor("Naziv šablona *");
    private final Label message = new Label();
    private final Label heading = new Label();
    private final ScrollPane scroll = new ScrollPane();
    private final Button add = new Button("+ Vježba");
    private Options options = new Options(List.of(), List.of(), List.of());
    private Optional<Saved> original = Optional.empty();

    TemplatePane(TemplateService service, ExerciseService catalog, AuthenticatedUser actor, PageTasks tasks) {
        super(12);
        this.service = service;
        this.catalog = catalog;
        this.actor = actor;
        this.tasks = tasks;
        picker.setPromptText("Odaberi šablon");
        picker.setMaxWidth(Double.MAX_VALUE);
        picker.setMinWidth(110);
        HBox.setHgrow(picker, Priority.ALWAYS);
        var open = secondary("Otvori", this::openTemplate);
        var fresh = secondary("+ Novi", () -> {
            if (canDiscard()) populate(Optional.empty());
        });
        var reload = secondary("Osvježi", this::refresh);
        heading.getStyleClass().add("caption");
        var form = new VBox(9, heading, editor);
        scroll.setContent(form);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("profile-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);
        add.setDisable(true);
        add.setOnAction(e -> {
            editor.addExercise();
            Platform.runLater(() -> { scroll.layout(); scroll.setVvalue(1); });
        });
        var save = new Button("Sačuvaj");
        save.setOnAction(e -> saveTemplate());
        message.setWrapText(true);
        message.setMinWidth(0);
        message.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(message, Priority.ALWAYS);
        var actions = new HBox(10, add, message, save);
        actions.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(new HBox(8, picker, open, fresh, reload), scroll, actions);
        populate(Optional.empty());
    }

    private Button secondary(String text, Runnable action) {
        var button = new Button(text);
        button.getStyleClass().add("secondary");
        button.setOnAction(e -> action.run());
        return button;
    }

    private void notice(String text, boolean error) {
        message.getStyleClass().removeAll("error", "muted");
        message.getStyleClass().add(error ? "error" : "muted");
        message.setText(text);
    }

    private boolean canDiscard() {
        if (!editor.dirty()) return true;
        var alert = new Alert(Alert.AlertType.CONFIRMATION,
                "Nesačuvane izmjene će biti izgubljene.", ButtonType.YES, ButtonType.NO);
        TrainerTheme.style(alert);
        alert.initOwner(getScene().getWindow());
        alert.setHeaderText("Odbaciti izmjene?");
        return alert.showAndWait().orElse(ButtonType.NO) == ButtonType.YES;
    }

    private <T> void run(PageTasks.Work<T> job, Consumer<T> success, String failure) {
        setDisable(true);
        notice("Obrada…", false);
        tasks.submit(job, result -> {
            setDisable(false);
            success.accept(result);
        }, () -> {
            setDisable(false);
            notice(failure, true);
        });
    }

    void refresh() {
        if (isDisabled()) return;
        run(() -> new Options(
                service.list(actor).stream().map(s -> new Choice(s.id(), s.name())).toList(),
                catalog.search(actor, "", false).stream().map(e -> new Choice(e.id(), e.name())).toList(),
                catalog.search(actor, "", true).stream().map(e -> new Choice(e.id(), e.name())).toList()),
                result -> {
                    options = result;
                    picker.getItems().setAll(options.templates());
                    picker.setValue(original.flatMap(s -> options.templates().stream()
                            .filter(choice -> choice.id() == s.id()).findFirst()).orElse(null));
                    add.setDisable(options.active().isEmpty());
                    editor.choices(options.active(), options.archived());
                    notice(options.active().isEmpty() ? "Prvo dodajte vježbu u katalog."
                            : "Šablona: " + options.templates().size(), false);
                }, "Učitavanje nije uspjelo. Kliknite Osvježi.");
    }

    private void openTemplate() {
        var selected = picker.getValue();
        if (selected == null) {
            notice("Odaberite šablon.", true);
            return;
        }
        if (!canDiscard()) return;
        run(() -> service.find(actor, selected.id()), result -> {
            if (result.isPresent()) populate(result);
            else notice("Šablon nije dostupan. Osvježite listu.", true);
        }, "Otvaranje nije uspjelo. Pokušajte ponovo.");
    }

    private void populate(Optional<Saved> saved) {
        original = saved;
        if (saved.isEmpty()) picker.setValue(null);
        heading.setText(saved.map(s -> "Uređivanje šablona  ·  #" + s.id()).orElse("Novi šablon"));
        editor.populate(saved.map(Saved::data).orElse(null));
        scroll.setVvalue(0);
        notice(saved.isPresent() ? "Šablon je otvoren." : "Dodajte vježbe redom izvođenja.", false);
    }

    private void saveTemplate() {
        var selected = picker.getValue();
        if (selected != null && original.map(Saved::id).orElse(0L) != selected.id()) {
            notice("Prvo otvorite odabrani šablon ili kliknite Osvježi za povratak na trenutni.", true);
            return;
        }
        WorkoutTemplate data;
        try {
            data = editor.read();
        } catch (IllegalArgumentException invalid) {
            notice(invalid.getMessage(), true);
            return;
        }
        var previous = original;
        run(() -> service.save(actor, previous, data), outcome -> {
            switch (outcome.result()) {
                case CHANGED_OR_MISSING -> notice("Šablon je promijenjen ili nedostupan. Otvorite ga ponovo.", true);
                case EXERCISE_UNAVAILABLE -> notice("Vježba nije dostupna. Kliknite Osvježi i zamijenite je.", true);
                case SAVED -> {
                    var saved = outcome.saved();
                    populate(Optional.of(saved));
                    var choice = new Choice(saved.id(), data.name());
                    picker.getItems().removeIf(it -> it.id() == saved.id());
                    picker.getItems().add(choice);
                    picker.setValue(choice);
                    notice("Sačuvano · " + data.items().size() + " vježbi", false);
                }
            }
        }, "Spremanje nije potvrđeno. Provjerite listu prije ponavljanja.");
    }
}
