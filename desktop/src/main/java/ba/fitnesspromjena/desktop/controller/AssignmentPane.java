package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.Exercise;
import ba.fitnesspromjena.core.model.UserStatus;
import ba.fitnesspromjena.core.model.WorkoutAssignment;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Saved;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.ClientService;
import ba.fitnesspromjena.core.service.ExerciseService;
import ba.fitnesspromjena.core.service.TemplateService;
import ba.fitnesspromjena.core.service.WorkoutAssignmentService;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

final class AssignmentPane extends VBox {
    private record Choice(long id, String label) {
        @Override public String toString() { return label + "  ·  #" + id; }
    }
    private record Options(List<Choice> clients, List<Choice> templates, List<Exercise> exercises) {}

    private final AuthenticatedUser actor;
    private final ClientService clients;
    private final TemplateService templates;
    private final WorkoutAssignmentService service;
    private final PageTasks tasks;
    private final ComboBox<Choice> client = picker("Aktivni klijent");
    private final ComboBox<Choice> template = picker("Šablon (opcionalno)");
    private final Button load = new Button("Učitaj šablon");
    private final Button reset = new Button("Novi trening");
    private final Button save = new Button("Dodijeli trening");
    private final Label message = new Label();
    private final ZoneId zone = ZoneId.systemDefault();
    private final DatePicker day = new DatePicker();
    private final TextField time = new TextField();
    private final VBox body = new VBox(12);
    private final ScrollPane scroll = new ScrollPane(body);
    private final ExerciseService exercises;
    private final WorkoutEditor editor = new WorkoutEditor("Naziv treninga *");
    private final Button add = new Button("+ Vježba");
    private final Label heading = new Label();
    private Optional<Saved> source = Optional.empty();
    private Map<Long, Exercise> catalog = Map.of();
    private boolean initialized;

    AssignmentPane(AuthenticatedUser actor, ClientService clients, TemplateService templates,
                   ExerciseService exercises, WorkoutAssignmentService service, PageTasks tasks) {
        super(12);
        this.actor = actor;
        this.exercises = exercises;
        this.clients = clients;
        this.templates = templates;
        this.service = service;
        this.tasks = tasks;
        load.setOnAction(e -> loadPlan());
        reset.getStyleClass().add("secondary");
        reset.setOnAction(e -> {
            if (!hasDraft() || confirm("Odbaciti pripremljeni trening?", "Otvorit će se prazan trening."))
                refresh();
        });
        TrainerTheme.date(day);
        day.setEditable(false);
        day.setPrefWidth(152);
        time.setPromptText("HH:mm");
        time.setPrefColumnCount(5);
        var schedule = new FlowPane(8, 8, new Label("Datum"), day, new Label("Vrijeme"), time,
                new Label(zone.getId()));
        schedule.setAlignment(Pos.CENTER_LEFT);
        heading.getStyleClass().add("caption");
        heading.setWrapText(true);
        body.getChildren().addAll(schedule, heading, editor);
        add.setOnAction(e -> {
            editor.addExercise();
            Platform.runLater(() -> { scroll.layout(); scroll.setVvalue(1); });
        });
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("profile-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);
        message.setWrapText(true);
        message.setMinWidth(0);
        message.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(message, Priority.ALWAYS);
        save.setOnAction(e -> assign());
        var footer = new HBox(10, add, message, save);
        footer.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(new HBox(8, client, reset), new HBox(8, template, load), scroll, footer);
        load.getStyleClass().add("secondary");
        save.setDisable(true);
        add.setDisable(true);
        load.setDisable(true);
    }

    private static ComboBox<Choice> picker(String prompt) {
        var box = new ComboBox<Choice>();
        box.setPromptText(prompt);
        box.setAccessibleText(prompt);
        box.setMinWidth(110);
        box.setPrefWidth(190);
        box.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private void notice(String text, boolean error) {
        message.getStyleClass().removeAll("error", "muted", "success");
        message.getStyleClass().add(error ? "error" : "muted");
        message.setText(text);
    }

    private boolean confirm(String title, String detail) {
        var dialog = new Alert(Alert.AlertType.CONFIRMATION, detail, ButtonType.YES, ButtonType.NO);
        TrainerTheme.style(dialog);
        dialog.initOwner(getScene().getWindow());
        dialog.setHeaderText(title);
        return dialog.showAndWait().orElse(ButtonType.NO) == ButtonType.YES;
    }

    private <T> void run(PageTasks.Work<T> work, Consumer<T> success, Runnable failed) {
        setDisable(true);
        notice("Obrada…", false);
        tasks.submit(work, value -> {
            setDisable(false);
            success.accept(value);
        }, () -> {
            setDisable(false);
            failed.run();
        });
    }

    private boolean hasDraft() {
        return editor.dirty() || source.isPresent() || client.getValue() != null;
    }

    void enter() {
        if (isDisabled()) return;
        if (!initialized || !hasDraft()) {
            refresh();
            return;
        }
        var selected = client.getValue();
        run(this::activeClients, choices -> {
            client.getItems().setAll(choices);
            client.setValue(choices.stream().filter(o -> selected != null && selected.id() == o.id())
                    .findFirst().orElse(null));
            boolean removed = selected != null && client.getValue() == null;
            notice(removed ? "Klijent više nije aktivan. Odaberite drugog klijenta."
                    : "Nacrt treninga je sačuvan.", removed);
        }, () -> notice("Lista nije osvježena. Pristup se ponovo provjerava pri dodjeli.", true));
    }

    private List<Choice> activeClients() throws java.sql.SQLException {
        return clients.search(actor, "").stream().filter(person -> person.status() == UserStatus.ACTIVE)
                .map(person -> new Choice(person.id(), person.fullName())).toList();
    }

    private void clearDraft() {
        source = Optional.empty();
        editor.populate(null);
        heading.setText("Novi trening");
        client.setValue(null);
        template.setValue(null);
        var start = LocalDateTime.now(zone).plusHours(1).withMinute(0);
        day.setValue(start.toLocalDate());
        time.setText(start.format(DateTimeFormatter.ofPattern("HH:mm")));
        scroll.setVvalue(0);
    }

    private void refresh() {
        run(() -> new Options(activeClients(),
                templates.list(actor).stream().map(plan -> new Choice(plan.id(), plan.name())).toList(),
                exercises.search(actor, "", false)), options -> {
                    clearDraft();
                    initialized = true;
                    client.getItems().setAll(options.clients());
                    template.getItems().setAll(options.templates());
                    catalog = options.exercises().stream().collect(Collectors.toUnmodifiableMap(Exercise::id, e -> e));
                    editor.choices(options.exercises().stream()
                            .map(e -> new WorkoutEditor.Choice(e.id(), e.name())).toList(), List.of());
                    template.setDisable(options.templates().isEmpty());
                    load.setDisable(options.templates().isEmpty() || catalog.isEmpty());
                    add.setDisable(catalog.isEmpty());
                    save.setDisable(options.clients().isEmpty() || catalog.isEmpty());
                    notice(options.clients().isEmpty() ? "Nema aktivnih klijenata."
                            : catalog.isEmpty() ? "Prvo dodajte vježbu u katalog."
                            : "Odaberite klijenta i dodajte vježbe.", false);
                }, () -> notice("Učitavanje nije uspjelo. Kliknite Novi trening.", true));
    }

    private void loadPlan() {
        if (template.getValue() == null) {
            notice("Odaberite šablon za učitavanje.", true);
            return;
        }
        if (editor.dirty() && !confirm("Zamijeniti sadržaj treninga?",
                "Naziv, opis i vježbe bit će zamijenjeni. Klijent i termin ostaju isti.")) return;
        long id = template.getValue().id();
        run(() -> service.preview(actor, id), result -> {
            if (result.isEmpty() || !catalog.entrySet().containsAll(result.get().catalog().entrySet())) {
                notice("Šablon ili katalog je promijenjen ili nedostupan. Kliknite Novi trening.", true);
                return;
            }
            var saved = result.get().source();
            source = Optional.of(saved);
            editor.populate(saved.data());
            heading.setText("Učitano iz šablona: " + saved.data().name());
            scroll.setVvalue(0);
            notice("Izmjene vrijede samo za ovu dodjelu.", false);
        }, () -> notice("Šablon nije učitan. Pokušajte ponovo.", true));
    }

    private void assign() {
        if (isDisabled()) return;
        var person = client.getValue();
        if (person == null) {
            notice("Odaberite aktivnog klijenta.", true);
            return;
        }
        if (template.getValue() != null && template.getValue().id() != source.map(Saved::id).orElse(0L)) {
            if (!confirm("Dodijeliti prikazani trening?", "Odabrani šablon nije učitan. Koristit će se prikazane vježbe.")) return;
        }
        WorkoutAssignment data;
        try {
            data = new WorkoutAssignment(person.id(), WorkoutTime.parse(day.getValue(), time.getText(), zone),
                    editor.read(), source, catalog);
        } catch (IllegalArgumentException invalid) {
            notice(invalid.getMessage(), true);
            return;
        }
        String when = DateTimeFormatter.ofPattern("dd.MM.yyyy. HH:mm").withZone(zone).format(data.scheduledAt());
        int count = data.plan().items().stream().mapToInt(item -> item.sets().size()).sum();
        String summary = person + "\n" + data.plan().name() + "  ·  " + when
                + "\nVježbi: " + data.plan().items().size() + "    Serija: " + count;
        if (!confirm("Potvrditi dodjelu treninga?", summary)) return;
        run(() -> service.assign(actor, data), result -> {
            switch (result.status()) {
                case ASSIGNED -> {
                    clearDraft();
                    notice("Dodijeljen trening #" + result.workoutId() + " · " + person.label(), false);
                    message.getStyleClass().add("success");
                }
                case CLIENT_UNAVAILABLE -> reject("Klijent više nije dostupan ili aktivan.");
                case SOURCE_CHANGED -> reject("Šablon ili vježba su promijenjeni ili više nisu dostupni.");
            }
        }, () -> reject("Upis nije potvrđen. Provjerite bazu prije ponavljanja."));
    }

    private void reject(String reason) {
        save.setDisable(true);
        notice(reason + " Kliknite Novi trening.", true);
    }
}
