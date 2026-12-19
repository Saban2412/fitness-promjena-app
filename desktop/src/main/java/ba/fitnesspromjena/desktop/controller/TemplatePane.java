package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.WorkoutTemplate;
import ba.fitnesspromjena.core.model.WorkoutTemplate.*;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.ExerciseService;
import ba.fitnesspromjena.core.service.TemplateService;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

final class TemplatePane extends VBox {
    private record Choice(long id, String name) {
        @Override public String toString() { return name + "  ·  #" + id; }
    }
    private record Options(List<Choice> templates, List<Choice> active, List<Choice> archived) {}

    private final TemplateService service;
    private final ExerciseService catalog;
    private final AuthenticatedUser actor;
    private final PageTasks tasks;
    private final ComboBox<Choice> picker = new ComboBox<>();
    private final TextField name = new TextField();
    private final TextArea description = new TextArea();
    private final Label message = new Label();
    private final Label heading = new Label();
    private final VBox cards = new VBox(12);
    private final ScrollPane scroll = new ScrollPane();
    private final Button add = new Button("+ Vježba");
    private final List<Card> rows = new ArrayList<>();
    private Options options = new Options(List.of(), List.of(), List.of());
    private Optional<Saved> original = Optional.empty();
    private boolean dirty;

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
        name.setPromptText("Naziv šablona *");
        description.setPromptText("Opis ili napomena (opcionalno)");
        description.setWrapText(true);
        description.setPrefRowCount(2);
        heading.getStyleClass().add("caption");
        name.textProperty().addListener((o, a, b) -> dirty = true);
        description.textProperty().addListener((o, a, b) -> dirty = true);
        var form = new VBox(9, heading, name, description, cards);
        scroll.setContent(form);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("profile-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);
        add.setDisable(true);
        add.setOnAction(e -> {
            rows.add(new Card(null));
            rearrange();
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
        if (!dirty) return true;
        var alert = new Alert(Alert.AlertType.CONFIRMATION,
                "Nesačuvane izmjene će biti izgubljene.", ButtonType.YES, ButtonType.NO);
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
                    for (var row : rows) row.updateChoices();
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
        name.setText(saved.map(s -> s.data().name()).orElse(""));
        description.setText(saved.map(s -> s.data().description()).orElse(""));
        rows.clear();
        saved.ifPresent(s -> s.data().items().forEach(item -> rows.add(new Card(item))));
        rearrange();
        dirty = false;
        scroll.setVvalue(0);
        notice(saved.isPresent() ? "Šablon je otvoren." : "Dodajte vježbe redom izvođenja.", false);
    }

    private void rearrange() {
        cards.getChildren().clear();
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            row.index.setText("Vježba " + (i + 1));
            row.up.setDisable(i == 0);
            row.down.setDisable(i == rows.size() - 1);
            cards.getChildren().add(row);
        }
        dirty = true;
    }

    private void saveTemplate() {
        var selected = picker.getValue();
        if (selected != null && original.map(Saved::id).orElse(0L) != selected.id()) {
            notice("Prvo otvorite odabrani šablon ili kliknite Osvježi za povratak na trenutni.", true);
            return;
        }
        WorkoutTemplate data;
        try {
            data = new WorkoutTemplate(name.getText(), description.getText(),
                    rows.stream().map(Card::read).toList());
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

    private final class Card extends VBox {
        final Label index = new Label();
        final Button up = secondary("↑", () -> move(-1));
        final Button down = secondary("↓", () -> move(1));
        private final ComboBox<Choice> exercise = new ComboBox<>();
        private final TextField rest = new TextField("60");
        private final Label warning = new Label();
        private final VBox sets = new VBox(6);
        private final List<SetRow> entries = new ArrayList<>();
        private long exerciseId;
        private boolean refreshing;

        Card(Item item) {
            super(9);
            getStyleClass().add("card");
            index.getStyleClass().add("caption");
            up.setAccessibleText("Pomjeri gore");
            down.setAccessibleText("Pomjeri dolje");
            var space = new Region();
            HBox.setHgrow(space, Priority.ALWAYS);
            var remove = secondary("Ukloni", () -> { rows.remove(this); rearrange(); });
            var header = new HBox(8, index, space, up, down, remove);
            header.setAlignment(Pos.CENTER_LEFT);
            exercise.setMinWidth(115);
            exercise.setMaxWidth(Double.MAX_VALUE);
            exercise.setPromptText("Odaberite vježbu");
            HBox.setHgrow(exercise, Priority.ALWAYS);
            rest.setPrefColumnCount(4);
            if (item != null) {
                exerciseId = item.exerciseId();
                rest.setText(String.valueOf(item.restSeconds()));
            }
            warning.setWrapText(true);
            warning.getStyleClass().add("error");
            updateChoices();
            exercise.valueProperty().addListener((o, before, after) -> {
                if (refreshing || after == null) return;
                exerciseId = after.id();
                warning.setVisible(false);
                warning.setManaged(false);
                dirty = true;
            });
            rest.textProperty().addListener((o, a, b) -> dirty = true);
            var fields = new HBox(8, exercise, new Label("Odmor (s)"), rest);
            fields.setAlignment(Pos.CENTER_LEFT);
            var more = secondary("+ Serija", () -> {
                if (entries.size() == 255) { notice("Najviše 255 serija po vježbi.", true); return; }
                var last = entries.getLast();
                append(last.reps.getText(), last.weight.getText());
                dirty = true;
            });
            getChildren().addAll(header, fields, warning, sets, more);
            if (item == null) append("", "");
            else for (var set : item.sets()) append(String.valueOf(set.reps()),
                    set.weightKg() == null ? "" : set.weightKg().toPlainString());
        }

        void updateChoices() {
            refreshing = true;
            exercise.getItems().setAll(options.active());
            var chosen = options.active().stream().filter(e -> e.id() == exerciseId).findFirst();
            exercise.setValue(chosen.orElse(null));
            boolean missing = exerciseId != 0 && chosen.isEmpty();
            warning.setVisible(missing);
            warning.setManaged(missing);
            if (missing) warning.setText(options.archived().stream().filter(e -> e.id() == exerciseId)
                    .map(e -> "Arhivirana vježba: " + e.name()).findFirst().orElse("Nedostupna vježba")
                    + ". Zamijenite ili uklonite stavku.");
            refreshing = false;
        }

        private void move(int offset) {
            int i = rows.indexOf(this);
            java.util.Collections.swap(rows, i, i + offset);
            rearrange();
        }

        private void append(String reps, String weight) {
            var row = new SetRow(reps, weight);
            entries.add(row);
            sets.getChildren().add(row);
            row.remove.setOnAction(e -> {
                if (entries.size() == 1) return;
                entries.remove(row);
                sets.getChildren().remove(row);
                renumber();
                dirty = true;
            });
            renumber();
        }

        private void renumber() {
            for (int i = 0; i < entries.size(); i++) {
                entries.get(i).number.setText("#" + (i + 1));
                entries.get(i).remove.setDisable(entries.size() == 1);
            }
        }

        Item read() {
            try {
                if (exercise.getValue() == null) throw new IllegalArgumentException("Odaberite aktivnu vježbu.");
                return new Item(exercise.getValue().id(), TemplateFields.number(rest.getText(), "Odmor"),
                        entries.stream().map(SetRow::read).toList());
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException(index.getText() + " · " + ex.getMessage());
            }
        }
    }

    private final class SetRow extends HBox {
        final Label number = new Label();
        final TextField reps;
        final TextField weight;
        final Button remove = secondary("×", () -> {});

        SetRow(String repeats, String kg) {
            super(7);
            setAlignment(Pos.CENTER_LEFT);
            number.setMinWidth(34);
            reps = new TextField(repeats);
            weight = new TextField(kg);
            reps.setPromptText("Broj");
            weight.setPromptText("Bez tereta");
            for (var field : List.of(reps, weight)) {
                field.setMinWidth(55);
                field.setPrefColumnCount(6);
                field.textProperty().addListener((o, a, b) -> dirty = true);
            }
            remove.setAccessibleText("Ukloni seriju");
            getChildren().addAll(number, new Label("Ponavljanja"), reps, new Label("kg"), weight, remove);
        }

        Series read() {
            try {
                return new Series(TemplateFields.number(reps.getText(), "Broj ponavljanja"),
                        TemplateFields.weight(weight.getText()));
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException(number.getText() + " · " + ex.getMessage());
            }
        }
    }
}
