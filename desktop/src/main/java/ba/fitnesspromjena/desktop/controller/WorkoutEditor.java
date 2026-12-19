package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.WorkoutTemplate;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Item;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Series;
import java.util.ArrayList;
import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

final class WorkoutEditor extends VBox {
    record Choice(long id, String name) {
        @Override public String toString() { return name + "  ·  #" + id; }
    }
    private List<Choice> active = List.of();
    private List<Choice> archived = List.of();
    private boolean dirty;
    private final VBox cards = new VBox(12);
    private final List<Card> rows = new ArrayList<>();
    private final TextField name = new TextField();
    private final TextArea description = new TextArea();

    WorkoutEditor(String prompt) {
        super(9);
        name.setPromptText(prompt);
        description.setPromptText("Opis ili napomena (opcionalno)");
        description.setWrapText(true);
        description.setPrefRowCount(2);
        name.textProperty().addListener((o, a, b) -> dirty = true);
        description.textProperty().addListener((o, a, b) -> dirty = true);
        getChildren().addAll(name, description, cards);
    }

    void choices(List<Choice> active, List<Choice> archived) {
        this.active = active;
        this.archived = archived;
        for (var row : rows) row.updateChoices();
    }

    boolean dirty() { return dirty; }

    void populate(WorkoutTemplate data) {
        name.setText(data == null ? "" : data.name());
        description.setText(data == null ? "" : data.description());
        rows.clear();
        if (data != null) data.items().forEach(item -> rows.add(new Card(item)));
        rearrange();
        dirty = false;
    }

    void addExercise() {
        rows.add(new Card(null));
        rearrange();
    }

    WorkoutTemplate read() {
        return new WorkoutTemplate(name.getText(), description.getText(),
                rows.stream().map(Card::read).toList());
    }

    private Button secondary(String text, Runnable action) {
        var button = new Button(text);
        button.getStyleClass().add("secondary");
        button.setOnAction(e -> action.run());
        return button;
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

    private final class Card extends VBox {
        final Label index = new Label();
        final Button up = secondary("↑", () -> move(-1));
        final Button down = secondary("↓", () -> move(1));
        private final ComboBox<Choice> exercise = new ComboBox<>();
        private final TextField rest = new TextField("60");
        private final Label warning = new Label();
        private final Button more;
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
            more = secondary("+ Serija", () -> {
                if (entries.size() == 255) return;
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
            exercise.getItems().setAll(active);
            var chosen = active.stream().filter(e -> e.id() == exerciseId).findFirst();
            exercise.setValue(chosen.orElse(null));
            boolean missing = exerciseId != 0 && chosen.isEmpty();
            warning.setVisible(missing);
            warning.setManaged(missing);
            if (missing) warning.setText(archived.stream().filter(e -> e.id() == exerciseId)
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
            more.setDisable(entries.size() >= 255);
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
